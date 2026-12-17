package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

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

  fun parseServerDate(raw: String?): LocalDate? {
    if (raw.isNullOrBlank()) return null
    return runCatching { LocalDate.parse(raw.trim()) }.getOrNull()
  }

  fun currentMt5ServerNow(settings: DeskSettings, nowInstant: Instant = Instant.now()): LocalDateTime {
    val offsetSeconds = (settings.serverUtcOffsetHours.coerceIn(-12.0, 14.0) * 3600.0).roundToInt()
    val zoneOffset = ZoneOffset.ofTotalSeconds(offsetSeconds)
    val zonedNow = LocalDateTime.ofInstant(nowInstant, zoneOffset)
    val customDate = parseServerDate(settings.customServerDateOverride)
    return if (customDate != null) {
      LocalDateTime.of(customDate, zonedNow.toLocalTime())
    } else {
      zonedNow
    }
  }

  fun currentMt5ServerDate(settings: DeskSettings, nowInstant: Instant = Instant.now()): LocalDate {
    return currentMt5ServerNow(settings, nowInstant).toLocalDate()
  }

  fun formatUtcOffset(offsetHours: Double): String {
    val sign = if (offsetHours >= 0.0) "+" else "-"
    val absHours = abs(offsetHours)
    val whole = absHours.toInt()
    val mins = ((absHours - whole) * 60.0).roundToInt()
    return if (mins == 0) {
      "UTC$sign$whole"
    } else {
      String.format(java.util.Locale.US, "UTC%s%d:%02d", sign, whole, mins)
    }
  }

  fun validatePositionStop(
    direction: TradeDirection,
    entryPrice: Double,
    initialStopLoss: Double?,
  ): String? {
    if (initialStopLoss == null) return null
    if (!initialStopLoss.isFinite() || initialStopLoss <= 0.0) {
      return "Initial stop-loss must be positive."
    }
    return when (direction) {
      TradeDirection.BUY -> if (initialStopLoss >= entryPrice) {
        "BUY initial stop-loss must be strictly below entry price. Store a stop moved into profit in 'Moved SL'."
      } else null
      TradeDirection.SELL -> if (initialStopLoss <= entryPrice) {
        "SELL initial stop-loss must be strictly above entry price. Store a stop moved into profit in 'Moved SL'."
      } else null
    }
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

    data class CloseEvent(
      override val time: LocalDateTime,
      val positionId: String,
      val partialClose: PartialClose,
      val fullyClosesPosition: Boolean,
    ) : TimelineEvent

    data class OpenEvent(
      override val time: LocalDateTime,
      val position: TradePosition,
    ) : TimelineEvent
  }

  fun evaluateDashboard(
    positions: List<TradePosition>,
    settings: DeskSettings,
    assumptions: RuleAssumptions,
    selectedServerDate: String = currentMt5ServerDate(settings).toString(),
  ): DashboardSummary {
    val currentServerDateStr = currentMt5ServerDate(settings).toString()
    val parsedPositions = positions.map { pos ->
      pos to parseServerTime(pos.openTimeServer)
    }

    val openEventsByTime = sortedMapOf<LocalDateTime, MutableList<TimelineEvent.OpenEvent>>()
    val closeEventsByTime = sortedMapOf<LocalDateTime, MutableList<TimelineEvent.CloseEvent>>()
    val invalidTimestampPositions = mutableSetOf<String>()

    for ((pos, openDt) in parsedPositions) {
      if (openDt == null) {
        invalidTimestampPositions.add(pos.id)
        continue
      }
      openEventsByTime.getOrPut(openDt) { mutableListOf() }
        .add(TimelineEvent.OpenEvent(openDt, pos))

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
        closeEventsByTime.getOrPut(closeDt) { mutableListOf() }
          .add(TimelineEvent.CloseEvent(closeDt, pos.id, pc, closesPos))
      }
    }

    val allTimestamps = (openEventsByTime.keys + closeEventsByTime.keys).toSortedSet()

    val activeOpenPositions = linkedMapOf<String, TradePosition>()
    var realizedActualPnl = 0.0
    var currentDay: LocalDate? = null
    var dayOpeningBalance = settings.startingBalance
    var dayClosedPnl = 0.0
    var dayCapBreached = false
    val dailyCapBreachedDates = linkedSetOf<String>()

    val flagsById = mutableMapOf<String, MutableList<FlagReason>>()
    val balanceAtOpenById = mutableMapOf<String, Double>()
    val simultaneousCountById = mutableMapOf<String, Int>()
    val riskDollarsById = mutableMapOf<String, Double?>()
    val riskPctById = mutableMapOf<String, Double?>()

    fun rollDayIfNeeded(date: LocalDate) {
      if (currentDay == null || date != currentDay) {
        currentDay = date
        dayOpeningBalance = settings.startingBalance + realizedActualPnl
        dayClosedPnl = 0.0
        dayCapBreached = false
      }
    }

    fun applyCloseEvent(closeEvent: TimelineEvent.CloseEvent) {
      realizedActualPnl += closeEvent.partialClose.netPnl
      dayClosedPnl += closeEvent.partialClose.netPnl
      if (closeEvent.fullyClosesPosition) {
        activeOpenPositions.remove(closeEvent.positionId)
      }
      val dayCap = max(0.0, dayOpeningBalance * 0.30)
      val closedLoss = max(0.0, -dayClosedPnl)
      if (dayOpeningBalance <= 0.0 || (dayCap > 0.0 && closedLoss >= dayCap)) {
        dayCapBreached = true
        currentDay?.let { dailyCapBreachedDates.add(it.toString()) }
      }
    }

    fun applyOpenEvent(openEvent: TimelineEvent.OpenEvent) {
      val pos = openEvent.position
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
      if (dayCapBreached || (dayCap > 0.0 && (closedLossSoFar + openRiskBeforeThis) >= dayCap)) {
        dayCapBreached = true
        currentDay?.let { dailyCapBreachedDates.add(it.toString()) }
        reasons.add(
          FlagReason(
            FlagReasonCode.OPENED_AFTER_DAILY_LOSS_CAP,
            "Opened after 30% daily loss cap ($${formatMoney(dayCap)}) was reached",
          )
        )
      }

      activeOpenPositions[pos.id] = pos
    }

    for (timestamp in allTimestamps) {
      rollDayIfNeeded(timestamp.toLocalDate())

      val closesAtT = closeEventsByTime[timestamp].orEmpty()
      val opensAtT = openEventsByTime[timestamp].orEmpty()
      val openedAtTIds = opensAtT.map { it.position.id }.toSet()

      // 1. Process closes of earlier positions (already in activeOpenPositions, not opening at T)
      for (closeEvent in closesAtT) {
        if (closeEvent.positionId !in openedAtTIds) {
          applyCloseEvent(closeEvent)
        }
      }

      // 2. Process opens at T, immediately followed by any same-timestamp closes for that position
      for (openEvent in opensAtT) {
        applyOpenEvent(openEvent)
        for (sameTimeClose in closesAtT) {
          if (sameTimeClose.positionId == openEvent.position.id) {
            applyCloseEvent(sameTimeClose)
          }
        }
      }

      // If dailyLossIncludesOpenStopRisk is enabled, check whether remaining active open risk pushed today over 30%
      if (assumptions.dailyLossIncludesOpenStopRisk) {
        val dayCap = max(0.0, dayOpeningBalance * 0.30)
        val closedLoss = max(0.0, -dayClosedPnl)
        val openRiskNow = activeOpenPositions.values.sumOf { computeRemainingStopRiskDollars(it, settings) ?: 0.0 }
        if (dayCap > 0.0 && (closedLoss + openRiskNow) >= dayCap) {
          currentDay?.let { dailyCapBreachedDates.add(it.toString()) }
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
    val selDateParsed = parseServerDate(selectedServerDate) ?: currentMt5ServerDate(settings)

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

    val openPositions = evaluatedPositions.filter { it.position.id in activeOpenPositions }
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

    if (todayChallengeCap > 0.0 && todayEffectiveDailyLoss >= todayChallengeCap) {
      dailyCapBreachedDates.add(selDateParsed.toString())
    }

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
    val anyDailyCapBreached = dailyCapBreachedDates.isNotEmpty()
    val flaggedDisqualified = flaggedPct > 25.0 + 1e-9
    val approachingFlagRange = flaggedCount > 0 && flaggedPct >= 20.0 - 1e-9 && flaggedPct <= 25.0 + 1e-9
    val tooManySimultaneous = openPositionsCount > 4

    val approachingWarning = if (approachingFlagRange) {
      "Flagged share is ${formatPct(flaggedPct)}% (20–25% warning range). Exceeding 25% will put the challenge at risk of disqualification."
    } else {
      null
    }

    val status = when {
      flaggedDisqualified || anyDailyCapBreached || tooManySimultaneous -> {
        if (flaggedDisqualified) {
          statusReasons.add("Flagged positions (${formatPct(flaggedPct)}%) exceed 25% limit")
        }
        if (anyDailyCapBreached) {
          statusReasons.add("30% daily loss cap reached on: ${dailyCapBreachedDates.joinToString(", ")}")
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
      currentMt5ServerDate = currentServerDateStr,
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
      dailyCapBreachedDates = dailyCapBreachedDates.toList(),
      consecutiveLosses = consecutiveLosses,
      status = status,
      statusReasons = statusReasons,
      approachingDisqualificationWarning = approachingWarning,
      personalWarnings = personalWarnings,
      evaluatedPositions = evaluatedPositions,
    )
  }

  fun computeLosingStreaks(
    startingBalance: Double,
    riskPerTradePct: Double,
    maxLosses: Int = 20,
  ): List<StreakRow> {
    if (!startingBalance.isFinite() || startingBalance <= 0.0 ||
      !riskPerTradePct.isFinite() || riskPerTradePct <= 0.0
    ) {
      return emptyList()
    }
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
