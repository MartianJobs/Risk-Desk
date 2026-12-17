package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max

object ChallengeEngine {

  private val FORMATTERS = listOf(
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
    DateTimeFormatter.ISO_LOCAL_DATE_TIME,
  )

  val DISPLAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

  fun parseServerTime(raw: String): LocalDateTime? {
    val trimmed = raw.trim()
    for (fmt in FORMATTERS) {
      try {
        return LocalDateTime.parse(trimmed, fmt)
      } catch (_: Exception) {
      }
    }
    return null
  }

  fun extractServerDate(raw: String): String {
    val parsed = parseServerTime(raw)
    if (parsed != null) return parsed.toLocalDate().toString()
    return raw.trim().take(10)
  }

  fun computeStopRiskDollars(position: TradePosition, settings: DeskSettings): Double? {
    val sl = position.stopLoss ?: return null
    if (sl <= 0.0) return null
    val distance = abs(position.entryPrice - sl)
    val tickSize = settings.tickSize
    val tickValue = settings.tickValue
    val useTick = tickSize != null && tickSize > 0.0 && tickValue != null && tickValue > 0.0
    val priceLossPerLot = if (useTick) {
      (distance / tickSize!!) * tickValue!!
    } else {
      distance * settings.contractSize
    }
    val lossPerLot = priceLossPerLot + settings.commissionPerLot.coerceAtLeast(0.0)
    return position.lots * lossPerLot
  }

  fun computeRemainingStopRiskDollars(position: TradePosition, settings: DeskSettings): Double? {
    val sl = position.stopLoss ?: return null
    if (sl <= 0.0) return null
    val remLots = position.remainingLots
    if (remLots <= 0.0001) return 0.0
    val distance = abs(position.entryPrice - sl)
    val tickSize = settings.tickSize
    val tickValue = settings.tickValue
    val useTick = tickSize != null && tickSize > 0.0 && tickValue != null && tickValue > 0.0
    val priceLossPerLot = if (useTick) {
      (distance / tickSize!!) * tickValue!!
    } else {
      distance * settings.contractSize
    }
    val lossPerLot = priceLossPerLot + settings.commissionPerLot.coerceAtLeast(0.0)
    return remLots * lossPerLot
  }

  private sealed interface TimelineEvent {
    val time: LocalDateTime
    val priority: Int // 0 = close, 1 = open (closes at exact same timestamp free slot/update balance first)

    data class CloseEvent(
      override val time: LocalDateTime,
      val positionId: String,
      val partialClose: PartialClose,
      val fullyClosesPosition: Boolean,
    ) : TimelineEvent {
      override val priority: Int = 0
    }

    data class OpenEvent(
      override val time: LocalDateTime,
      val position: TradePosition,
    ) : TimelineEvent {
      override val priority: Int = 1
    }
  }

  fun evaluateDashboard(
    positions: List<TradePosition>,
    settings: DeskSettings,
    assumptions: RuleAssumptions,
    selectedServerDate: String = LocalDate.now().toString(),
  ): DashboardSummary {
    val parsedPositions = positions.mapNotNull { pos ->
      val openDt = parseServerTime(pos.openTimeServer)
      pos to openDt
    }

    val events = mutableListOf<TimelineEvent>()
    val invalidTimestampPositions = mutableSetOf<String>()

    for ((pos, openDt) in parsedPositions) {
      if (openDt == null) {
        invalidTimestampPositions.add(pos.id)
        continue
      }
      events.add(TimelineEvent.OpenEvent(openDt, pos))

      val sortedCloses = pos.partialCloses
        .mapNotNull { pc -> parseServerTime(pc.closeTimeServer)?.let { pc to it } }
        .sortedBy { it.second }

      if (sortedCloses.size != pos.partialCloses.size) {
        invalidTimestampPositions.add(pos.id)
      }

      var cumulativeClosed = 0.0
      for ((pc, closeDt) in sortedCloses) {
        cumulativeClosed += pc.lotsClosed
        val closesPos = (pos.lots - cumulativeClosed) <= 0.0001
        events.add(TimelineEvent.CloseEvent(closeDt, pos.id, pc, closesPos))
      }
    }

    events.sortWith(compareBy<TimelineEvent> { it.time }.thenBy { it.priority })

    val activeOpenPositions = linkedMapOf<String, TradePosition>()
    var realizedActualPnl = 0.0
    var currentDay: LocalDate? = null
    var dayOpeningBalance = settings.startingBalance
    var dayClosedPnl = 0.0
    var dayCapBreached = false

    val flagsById = mutableMapOf<String, MutableList<FlagReason>>()
    val balanceAtOpenById = mutableMapOf<String, Double>()
    val simultaneousCountById = mutableMapOf<String, Int>()
    val riskDollarsById = mutableMapOf<String, Double?>()
    val riskPctById = mutableMapOf<String, Double?>()

    fun rollDayIfNeeded(date: LocalDate) {
      if (currentDay == null) {
        currentDay = date
        dayOpeningBalance = settings.startingBalance + realizedActualPnl
        dayClosedPnl = 0.0
        dayCapBreached = false
      } else if (date != currentDay) {
        currentDay = date
        dayOpeningBalance = settings.startingBalance + realizedActualPnl
        dayClosedPnl = 0.0
        dayCapBreached = false
      }
    }

    for (event in events) {
      rollDayIfNeeded(event.time.toLocalDate())
      when (event) {
        is TimelineEvent.CloseEvent -> {
          realizedActualPnl += event.partialClose.netPnl
          dayClosedPnl += event.partialClose.netPnl
          if (event.fullyClosesPosition) {
            activeOpenPositions.remove(event.positionId)
          } else {
            val existing = activeOpenPositions[event.positionId]
            if (existing != null) {
              // Update remaining lots tracking implicitly via activeOpenPositions entry
            }
          }
          val dayCap = max(0.0, dayOpeningBalance * 0.30)
          val closedLoss = max(0.0, -dayClosedPnl)
          if (dayOpeningBalance <= 0.0 || closedLoss >= dayCap) {
            dayCapBreached = true
          }
        }

        is TimelineEvent.OpenEvent -> {
          val pos = event.position
          val reasons = flagsById.getOrPut(pos.id) { mutableListOf() }
          val balanceAtOpen = settings.startingBalance + realizedActualPnl
          balanceAtOpenById[pos.id] = balanceAtOpen

          val simBefore = activeOpenPositions.size
          simultaneousCountById[pos.id] = simBefore + 1
          if (simBefore >= 4) {
            reasons.add(
              FlagReason(
                FlagReasonCode.FIFTH_SIMULTANEOUS_POSITION,
                "5th+ simultaneous open trade (${simBefore + 1} concurrent, max 4)",
              )
            )
          }

          val stopRisk = computeStopRiskDollars(pos, settings)
          riskDollarsById[pos.id] = stopRisk
          val riskPct = if (stopRisk != null && balanceAtOpen > 0.0) {
            (stopRisk / balanceAtOpen) * 100.0
          } else {
            null
          }
          riskPctById[pos.id] = riskPct

          if (pos.stopLoss == null || pos.stopLoss <= 0.0) {
            if (assumptions.flagTradeWithoutStopLoss) {
              reasons.add(
                FlagReason(
                  FlagReasonCode.NO_STOP_LOSS,
                  "No stop-loss set (challenge rule assumption)",
                )
              )
            }
          } else if (stopRisk != null) {
            if (balanceAtOpen <= 0.0 || stopRisk > balanceAtOpen * 0.10 + 1e-6) {
              val pctStr = riskPct?.let { String.format(java.util.Locale.US, "%.2f%%", it) } ?: ">10%"
              reasons.add(
                FlagReason(
                  FlagReasonCode.RISK_OVER_10_PCT,
                  "Open risk $${formatMoney(stopRisk)} ($pctStr) exceeds 10% of $${formatMoney(balanceAtOpen)}",
                )
              )
            }
          }

          val dayCap = max(0.0, dayOpeningBalance * 0.30)
          val closedLossSoFar = max(0.0, -dayClosedPnl)
          val openRiskBeforeThis = if (assumptions.dailyLossIncludesOpenStopRisk) {
            activeOpenPositions.values.sumOf { computeStopRiskDollars(it, settings) ?: 0.0 }
          } else {
            0.0
          }
          if (dayCapBreached || (closedLossSoFar + openRiskBeforeThis) >= dayCap) {
            reasons.add(
              FlagReason(
                FlagReasonCode.OPENED_AFTER_DAILY_LOSS_CAP,
                "Opened after 30% daily loss cap ($${formatMoney(dayCap)}) was reached",
              )
            )
          }

          activeOpenPositions[pos.id] = pos
        }
      }
    }

    // Duration & timestamp checks per position
    val evaluatedPositions = positions.map { pos ->
      val reasons = flagsById[pos.id]?.toMutableList() ?: mutableListOf()
      val openDt = parseServerTime(pos.openTimeServer)
      val finalCloseStr = pos.finalCloseTimeServer
      val closeDt = finalCloseStr?.let { parseServerTime(it) }

      if (pos.id in invalidTimestampPositions || openDt == null) {
        reasons.add(FlagReason(FlagReasonCode.INVALID_TIMESTAMPS, "Invalid MT5 server timestamp"))
      }

      var durationSec: Long? = null
      if (pos.isFullyClosed && openDt != null && closeDt != null) {
        durationSec = ChronoUnit.SECONDS.between(openDt, closeDt)
        if (durationSec < 0) {
          reasons.add(FlagReason(FlagReasonCode.INVALID_TIMESTAMPS, "Close time precedes open time"))
        } else if (durationSec < 180) {
          reasons.add(
            FlagReason(
              FlagReasonCode.DURATION_UNDER_3M,
              "Duration ${formatDuration(durationSec)} is under 3 minutes",
            )
          )
        } else if (durationSec > 86400) {
          reasons.add(
            FlagReason(
              FlagReasonCode.DURATION_OVER_24H,
              "Duration ${formatDuration(durationSec)} exceeds 24 hours",
            )
          )
        }
      }

      val actualContrib = pos.totalNetPnl
      val isFlagged = reasons.isNotEmpty()
      val qualifiedContrib = if (isFlagged && actualContrib > 0.0) 0.0 else actualContrib

      EvaluatedPosition(
        position = pos,
        durationSeconds = durationSec,
        balanceAtOpen = balanceAtOpenById[pos.id] ?: settings.startingBalance,
        riskAtOpenDollars = riskDollarsById[pos.id] ?: computeStopRiskDollars(pos, settings),
        riskAtOpenPct = riskPctById[pos.id],
        simultaneousOpenAtEntry = simultaneousCountById[pos.id] ?: 1,
        flagReasons = reasons.distinctBy { it.code to it.message },
        actualContribution = actualContrib,
        qualifiedContribution = qualifiedContrib,
      )
    }

    val totalActualPnl = evaluatedPositions.sumOf { it.actualContribution }
    val totalQualifiedPnl = evaluatedPositions.sumOf { it.qualifiedContribution }
    val actualBalance = settings.startingBalance + totalActualPnl
    val qualifiedBalance = settings.startingBalance + totalQualifiedPnl
    val excludedFlaggedProfit = (totalActualPnl - totalQualifiedPnl).coerceAtLeast(0.0)

    // Active trading days
    val activeDatesSet = linkedSetOf<String>()
    for (pos in positions) {
      val openDate = extractServerDate(pos.openTimeServer)
      if (openDate.isNotBlank()) activeDatesSet.add(openDate)
      if (!assumptions.activeDayRequiresTradeOpened) {
        for (pc in pos.partialCloses) {
          val closeDate = extractServerDate(pc.closeTimeServer)
          if (closeDate.isNotBlank()) activeDatesSet.add(closeDate)
        }
      }
    }
    val activeDates = activeDatesSet.sorted()
    val activeDays = activeDates.size

    val allCount = evaluatedPositions.size
    val flaggedCount = evaluatedPositions.count { it.isFlagged }
    val qualifiedClosedCount = evaluatedPositions.count { it.position.isFullyClosed && !it.isFlagged }
    val flaggedPct = if (allCount == 0) 0.0 else (flaggedCount.toDouble() / allCount.toDouble()) * 100.0

    // Selected server date daily loss calculation
    val selDateParsed = try {
      LocalDate.parse(selectedServerDate)
    } catch (_: Exception) {
      LocalDate.now()
    }

    val priorClosesPnl = positions.flatMap { it.partialCloses }.sumOf { pc ->
      val d = parseServerTime(pc.closeTimeServer)?.toLocalDate()
      if (d != null && d.isBefore(selDateParsed)) pc.netPnl else 0.0
    }
    val todayOpeningBalance = settings.startingBalance + priorClosesPnl
    val todayClosedPnl = positions.flatMap { it.partialCloses }.sumOf { pc ->
      val d = parseServerTime(pc.closeTimeServer)?.toLocalDate()
      if (d != null && d == selDateParsed) pc.netPnl else 0.0
    }
    val todayClosedLoss = max(0.0, -todayClosedPnl)

    val openPositions = evaluatedPositions.filter { !it.position.isFullyClosed }
    val openPositionsCount = openPositions.size
    val hasOpenWithoutSl = openPositions.any { it.position.stopLoss == null || it.position.stopLoss <= 0.0 }
    val totalOpenRiskDollars = openPositions.sumOf {
      computeRemainingStopRiskDollars(it.position, settings) ?: 0.0
    }
    val totalOpenRiskPct = if (actualBalance > 0.0) {
      (totalOpenRiskDollars / actualBalance) * 100.0
    } else {
      0.0
    }

    val todayEffectiveDailyLoss = todayClosedLoss + if (assumptions.dailyLossIncludesOpenStopRisk) {
      totalOpenRiskDollars
    } else {
      0.0
    }
    val todayChallengeCap = max(0.0, todayOpeningBalance * 0.30)
    val todayPersonalLimit = max(0.0, todayOpeningBalance * (settings.personalDailyLossPct / 100.0))

    // Consecutive losses (trailing closed positions sorted by final close time)
    val closedChrono = evaluatedPositions
      .filter { it.position.isFullyClosed }
      .sortedBy { it.position.finalCloseTimeServer ?: "" }
    var consecutiveLosses = 0
    for (item in closedChrono.asReversed()) {
      if (item.position.totalNetPnl < 0.0) {
        consecutiveLosses++
      } else {
        break
      }
    }

    // Personal warnings (warn only, never flag)
    val personalWarnings = mutableListOf<PersonalWarning>()
    if (todayPersonalLimit > 0.0 && todayEffectiveDailyLoss >= todayPersonalLimit) {
      personalWarnings.add(
        PersonalWarning(
          PersonalWarningType.DAILY_LOSS_LIMIT,
          "Personal daily loss limit reached",
          "Daily loss $${formatMoney(todayEffectiveDailyLoss)} reached your ${formatPct(settings.personalDailyLossPct)}% personal limit ($${formatMoney(todayPersonalLimit)}).",
        )
      )
    }
    if (totalOpenRiskPct >= settings.personalTotalOpenRiskPct && openPositionsCount > 0) {
      personalWarnings.add(
        PersonalWarning(
          PersonalWarningType.TOTAL_OPEN_RISK_LIMIT,
          "Personal total open risk limit reached",
          "Open stop risk $${formatMoney(totalOpenRiskDollars)} (${formatPct(totalOpenRiskPct)}%) reached your ${formatPct(settings.personalTotalOpenRiskPct)}% limit.",
        )
      )
    }
    if (consecutiveLosses >= settings.personalPauseConsecutiveLosses) {
      personalWarnings.add(
        PersonalWarning(
          PersonalWarningType.CONSECUTIVE_LOSSES_LIMIT,
          "Pause recommended: losing streak",
          "$consecutiveLosses consecutive losses reached your pause threshold of ${settings.personalPauseConsecutiveLosses}.",
        )
      )
    }

    // Challenge status
    val statusReasons = mutableListOf<String>()
    val dailyCapExceeded = todayEffectiveDailyLoss >= todayChallengeCap && todayChallengeCap > 0.0
    val flaggedDisqualified = flaggedPct > 25.0
    val approachingFlagLimit = flaggedCount > 0 && flaggedPct >= 20.0
    val tooManySimultaneous = openPositionsCount > 4

    val status = when {
      flaggedDisqualified || dailyCapExceeded || approachingFlagLimit || tooManySimultaneous -> {
        if (flaggedDisqualified) {
          statusReasons.add("Flagged positions (${formatPct(flaggedPct)}%) exceed 25% limit")
        } else if (approachingFlagLimit) {
          statusReasons.add("Flagged positions (${formatPct(flaggedPct)}%) near 25% limit")
        }
        if (dailyCapExceeded) {
          statusReasons.add("Daily loss reached 30% challenge cap")
        }
        if (tooManySimultaneous) {
          statusReasons.add("$openPositionsCount open positions exceed max 4")
        }
        ChallengeStatus.AT_RISK_OF_DISQUALIFICATION
      }
      activeDays >= 4 && qualifiedClosedCount >= 5 -> {
        statusReasons.add("All minimum active days (4+) and qualified trades (5+) met within rules")
        ChallengeStatus.QUALIFIED
      }
      else -> {
        if (activeDays < 4) statusReasons.add("${4 - activeDays} more active trading day(s) required")
        if (qualifiedClosedCount < 5) statusReasons.add("${5 - qualifiedClosedCount} more qualified closed position(s) required")
        ChallengeStatus.IN_PROGRESS
      }
    }

    return DashboardSummary(
      actualBalance = actualBalance,
      qualifiedBalance = qualifiedBalance,
      totalActualPnl = totalActualPnl,
      totalQualifiedPnl = totalQualifiedPnl,
      excludedFlaggedProfit = excludedFlaggedProfit,
      activeDays = activeDays,
      activeDates = activeDates,
      qualifiedClosedPositions = qualifiedClosedCount,
      allPositionsCount = allCount,
      flaggedPositionsCount = flaggedCount,
      flaggedPercentage = flaggedPct,
      selectedServerDate = selDateParsed.toString(),
      todayOpeningBalance = todayOpeningBalance,
      todayClosedPnl = todayClosedPnl,
      todayClosedLoss = todayClosedLoss,
      openPositionsCount = openPositionsCount,
      totalOpenRiskDollars = totalOpenRiskDollars,
      totalOpenRiskPct = totalOpenRiskPct,
      hasOpenPositionWithoutSl = hasOpenWithoutSl,
      todayEffectiveDailyLoss = todayEffectiveDailyLoss,
      todayChallengeCapDollars = todayChallengeCap,
      todayPersonalLimitDollars = todayPersonalLimit,
      consecutiveLosses = consecutiveLosses,
      status = status,
      statusReasons = statusReasons,
      personalWarnings = personalWarnings,
      evaluatedPositions = evaluatedPositions,
    )
  }

  fun computeLosingStreaks(
    startingBalance: Double,
    riskPerTradePct: Double,
    maxLosses: Int = 20,
  ): List<StreakRow> {
    if (startingBalance <= 0.0 || riskPerTradePct <= 0.0) return emptyList()
    val rows = mutableListOf<StreakRow>()
    var balance = BigDecimal.valueOf(startingBalance).setScale(2, RoundingMode.HALF_UP)
    val initial = balance
    val riskRate = BigDecimal.valueOf(riskPerTradePct).divide(BigDecimal.valueOf(100))

    for (n in 1..maxLosses) {
      val loss = balance.multiply(riskRate).setScale(2, RoundingMode.HALF_UP)
      val nextBalance = (balance.subtract(loss)).coerceAtLeastZero()
      val ddPct = if (initial > BigDecimal.ZERO) {
        initial.subtract(nextBalance)
          .divide(initial, 6, RoundingMode.HALF_UP)
          .multiply(BigDecimal.valueOf(100))
          .toDouble()
      } else {
        0.0
      }
      rows.add(
        StreakRow(
          lossCount = n,
          startingBalance = balance.toDouble(),
          lossAmount = loss.toDouble(),
          endingBalance = nextBalance.toDouble(),
          cumulativeDrawdownPct = ddPct,
        )
      )
      balance = nextBalance
    }
    return rows
  }

  private fun BigDecimal.coerceAtLeastZero(): BigDecimal =
    if (this < BigDecimal.ZERO) BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) else this

  fun formatDuration(seconds: Long): String {
    if (seconds < 0) return "Invalid"
    val hours = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return when {
      hours > 0 -> "${hours}h ${mins}m ${secs}s"
      mins > 0 -> "${mins}m ${secs}s"
      else -> "${secs}s"
    }
  }

  fun formatMoney(value: Double): String = String.format(java.util.Locale.US, "%,.2f", value)
  private fun formatPct(value: Double): String = String.format(java.util.Locale.US, "%.1f", value)
}
