package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ChallengeEngine
import com.example.domain.ChallengeStatus
import com.example.domain.DashboardSummary
import com.example.domain.DeskSettings
import com.example.domain.RuleAssumptions
import com.example.ui.theme.LocalDeskColors
import com.example.ui.theme.MonoNumericStyle

@Composable
fun DashboardScreen(
  summary: DashboardSummary,
  settings: DeskSettings,
  assumptions: RuleAssumptions,
  onSelectServerDate: (String) -> Unit,
  onOpenCalculator: () -> Unit,
  onOpenJournal: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current

  val statusColors = when (summary.status) {
    ChallengeStatus.QUALIFIED -> desk.profitContainer to desk.profit
    ChallengeStatus.AT_RISK_OF_DISQUALIFICATION -> desk.lossContainer to desk.loss
    ChallengeStatus.IN_PROGRESS -> desk.goldContainer to desk.goldAccent
  }
  val statusLabel = when (summary.status) {
    ChallengeStatus.QUALIFIED -> "Qualified"
    ChallengeStatus.AT_RISK_OF_DISQUALIFICATION -> "At risk of disqualification"
    ChallengeStatus.IN_PROGRESS -> "In progress"
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isWide = maxWidth >= 720.dp

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 960.dp)
        .align(Alignment.TopCenter),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Hero Status & Dual Balance Card
      item {
        DeskCard(
          borderColor = statusColors.second.copy(alpha = 0.45f),
          containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = "Challenge status",
                tint = statusColors.second,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = "XAUUSD CHALLENGE DESK",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            StatusPill(
              label = statusLabel,
              containerColor = statusColors.first,
              contentColor = statusColors.second,
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          if (isWide) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
              BalanceColumn(
                label = "Actual Balance",
                balance = summary.actualBalance,
                pnl = summary.totalActualPnl,
                subtitle = "Includes all closed P/L",
                modifier = Modifier.weight(1f),
              )
              BalanceColumn(
                label = "Qualified Balance",
                balance = summary.qualifiedBalance,
                pnl = summary.totalQualifiedPnl,
                subtitle = if (summary.excludedFlaggedProfit > 0.0) {
                  "Excludes ${formatUsd(summary.excludedFlaggedProfit)} flagged profit"
                } else {
                  "Excludes flagged profits; keeps losses"
                },
                accent = desk.goldAccent,
                modifier = Modifier.weight(1f),
              )
            }
          } else {
            BalanceColumn(
              label = "Actual Balance",
              balance = summary.actualBalance,
              pnl = summary.totalActualPnl,
              subtitle = "Includes all closed P/L",
            )
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              BalanceColumn(
                label = "Qualified Balance",
                balance = summary.qualifiedBalance,
                pnl = summary.totalQualifiedPnl,
                subtitle = if (summary.excludedFlaggedProfit > 0.0) {
                  "Excludes ${formatUsd(summary.excludedFlaggedProfit)} flagged profit"
                } else {
                  "Excludes flagged profits; keeps losses"
                },
                accent = desk.goldAccent,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          if (summary.statusReasons.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            summary.statusReasons.forEach { reason ->
              Text(
                text = "• $reason",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = onOpenCalculator,
              modifier = Modifier
                .weight(1f)
                .testTag("dash_open_calculator_button"),
            ) {
              Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Size Position")
            }
            OutlinedButton(
              onClick = onOpenJournal,
              modifier = Modifier
                .weight(1f)
                .testTag("dash_open_journal_button"),
            ) {
              Icon(Icons.Rounded.PostAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Trade Journal")
            }
          }
        }
      }

      // 20-25% Flagged Warning Banner (warning only; does not block Qualified status)
      if (summary.approachingDisqualificationWarning != null) {
        item {
          AlertBanner(
            title = "Approaching 25% Flagged Limit",
            body = summary.approachingDisqualificationWarning,
            isError = false,
          )
        }
      }

      // Personal Limit Warnings (Warn only, do not flag)
      if (summary.personalWarnings.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            summary.personalWarnings.forEach { warning ->
              AlertBanner(
                title = "${warning.title} (Personal Warning)",
                body = "${warning.detail} Personal limits warn only and do not flag trades.",
                isError = false,
              )
            }
          }
        }
      }

      // Key Challenge Metrics Grid
      item {
        if (isWide) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            ActiveDaysTile(summary, Modifier.weight(1f))
            QualifiedTradesTile(summary, Modifier.weight(1f))
            FlaggedRateTile(summary, Modifier.weight(1f))
            OpenPositionsTile(summary, settings, Modifier.weight(1f))
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              ActiveDaysTile(summary, Modifier.weight(1f))
              QualifiedTradesTile(summary, Modifier.weight(1f))
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              FlaggedRateTile(summary, Modifier.weight(1f))
              OpenPositionsTile(summary, settings, Modifier.weight(1f))
            }
          }
        }
      }

      // Today's Loss vs 30% Challenge Cap & Personal Limit
      item {
        val serverToday = summary.currentMt5ServerDate
        val dateOptions = (listOf(serverToday) + summary.activeDates).distinct()
        val challengeCap = summary.todayChallengeCapDollars.coerceAtLeast(1.0)
        val personalCap = summary.todayPersonalLimitDollars.coerceAtLeast(1.0)
        val challengeProgress = (summary.todayEffectiveDailyLoss / challengeCap).toFloat().coerceIn(0f, 1f)
        val personalProgress = (summary.todayEffectiveDailyLoss / personalCap).toFloat().coerceIn(0f, 1f)
        val offsetLabel = ChallengeEngine.formatUtcOffset(settings.serverUtcOffsetHours)

        DeskCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Daily Loss Monitor ($offsetLabel)",
                style = MaterialTheme.typography.titleMedium,
              )
              if (settings.customServerDateOverride != null) {
                Text(
                  text = "Pinned MT5 Server Date: $serverToday",
                  style = MaterialTheme.typography.bodySmall,
                  color = desk.goldAccent,
                )
              }
            }
            Text(
              text = if (assumptions.dailyLossIncludesOpenStopRisk) "Closed + Open SL" else "Closed Only",
              style = MaterialTheme.typography.labelSmall,
              color = desk.goldAccent,
            )
          }

          if (summary.dailyCapBreachedDates.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            AlertBanner(
              title = "30% Daily Cap Breached",
              body = "30% daily loss cap was reached on: ${summary.dailyCapBreachedDates.joinToString(", ")}. Challenge remains At risk.",
              isError = true,
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            dateOptions.forEach { d ->
              FilterChip(
                selected = summary.selectedServerDate == d,
                onClick = { onSelectServerDate(d) },
                label = {
                  Text(if (d == serverToday) "MT5 Today ($d)" else d)
                },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column {
              Text(
                text = "Effective Daily Loss",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = formatUsd(summary.todayEffectiveDailyLoss),
                style = MaterialTheme.typography.titleLarge.merge(MonoNumericStyle),
                color = if (summary.todayEffectiveDailyLoss >= summary.todayChallengeCapDollars && summary.todayChallengeCapDollars > 0.0) {
                  desk.loss
                } else if (summary.todayEffectiveDailyLoss >= summary.todayPersonalLimitDollars && summary.todayPersonalLimitDollars > 0.0) {
                  desk.warning
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = "Day Opening Bal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = formatUsd(summary.todayOpeningBalance),
                style = MaterialTheme.typography.titleMedium.merge(MonoNumericStyle),
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          // 30% Challenge Cap Bar
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("30% Challenge Cap", style = MaterialTheme.typography.labelMedium)
            Text(
              text = "${formatUsd(summary.todayEffectiveDailyLoss)} / ${formatUsd(summary.todayChallengeCapDollars)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          LinearProgressIndicator(
            progress = { challengeProgress },
            modifier = Modifier
              .fillMaxWidth()
              .height(8.dp)
              .clip(MaterialTheme.shapes.extraSmall),
            color = if (challengeProgress >= 0.85f) desk.loss else desk.profit,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          )

          Spacer(modifier = Modifier.height(12.dp))

          // Personal Daily Loss Limit Bar
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              "Personal Daily Limit (${formatPercent(settings.personalDailyLossPct)})",
              style = MaterialTheme.typography.labelMedium,
            )
            Text(
              text = "${formatUsd(summary.todayEffectiveDailyLoss)} / ${formatUsd(summary.todayPersonalLimitDollars)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          LinearProgressIndicator(
            progress = { personalProgress },
            modifier = Modifier
              .fillMaxWidth()
              .height(8.dp)
              .clip(MaterialTheme.shapes.extraSmall),
            color = if (personalProgress >= 1.0f) desk.warning else desk.goldAccent,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          )
        }
      }

      // Consecutive Losses & Active Server Dates
      item {
        DeskCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.TrendingDown,
                contentDescription = null,
                tint = if (summary.consecutiveLosses >= settings.personalPauseConsecutiveLosses) desk.warning else MaterialTheme.colorScheme.secondary,
              )
              Column {
                Text("Consecutive Losses Streak", style = MaterialTheme.typography.titleSmall)
                Text(
                  text = "Personal pause alert at ${settings.personalPauseConsecutiveLosses} losses",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Text(
              text = "${summary.consecutiveLosses} / ${settings.personalPauseConsecutiveLosses}",
              style = MaterialTheme.typography.titleLarge.merge(MonoNumericStyle),
              color = if (summary.consecutiveLosses >= settings.personalPauseConsecutiveLosses) desk.warning else MaterialTheme.colorScheme.onSurface,
            )
          }
          if (summary.hasOpenPositionWithoutSl) {
            Spacer(modifier = Modifier.height(10.dp))
            AlertBanner(
              title = "Open position has no Stop-Loss",
              body = "Total open stop risk cannot fully bound positions without a stop-loss.",
              isError = true,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BalanceColumn(
  label: String,
  balance: Double,
  pnl: Double,
  subtitle: String,
  modifier: Modifier = Modifier,
  accent: androidx.compose.ui.graphics.Color? = null,
) {
  val desk = LocalDeskColors.current
  val pnlColor = when {
    pnl > 0.001 -> desk.profit
    pnl < -0.001 -> desk.loss
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
  Column(modifier = modifier) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.AccountBalanceWallet,
        contentDescription = null,
        tint = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Row(
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = formatUsd(balance),
        style = MaterialTheme.typography.headlineMedium.merge(MonoNumericStyle).copy(fontWeight = FontWeight.Bold),
        color = accent ?: MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = formatUsd(pnl, includeSign = true),
        style = MaterialTheme.typography.labelMedium.merge(MonoNumericStyle),
        color = pnlColor,
        modifier = Modifier.padding(bottom = 3.dp),
      )
    }
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ActiveDaysTile(summary: DashboardSummary, modifier: Modifier = Modifier) {
  val desk = LocalDeskColors.current
  val met = summary.activeDays >= 4
  MetricTile(
    label = "Active Days",
    value = "${summary.activeDays} / 4+",
    subtitle = if (met) "Minimum days met" else "${4 - summary.activeDays} more day(s) needed",
    valueColor = if (met) desk.profit else MaterialTheme.colorScheme.onSurface,
    icon = Icons.Rounded.CalendarToday,
    accentColor = if (met) desk.profit else desk.goldAccent,
    modifier = modifier,
  )
}

@Composable
private fun QualifiedTradesTile(summary: DashboardSummary, modifier: Modifier = Modifier) {
  val desk = LocalDeskColors.current
  val met = summary.qualifiedClosedPositions >= 5
  MetricTile(
    label = "Qualified Closed",
    value = "${summary.qualifiedClosedPositions} / 5+",
    subtitle = "Partial closes count once",
    valueColor = if (met) desk.profit else MaterialTheme.colorScheme.onSurface,
    icon = Icons.Rounded.CheckCircleOutline,
    accentColor = if (met) desk.profit else desk.goldAccent,
    modifier = modifier,
  )
}

@Composable
private fun FlaggedRateTile(summary: DashboardSummary, modifier: Modifier = Modifier) {
  val desk = LocalDeskColors.current
  val rateColor = when {
    summary.flaggedPercentage > 25.0 + 1e-9 -> desk.loss
    summary.flaggedPercentage >= 20.0 - 1e-9 && summary.flaggedPositionsCount > 0 -> desk.warning
    else -> desk.profit
  }
  MetricTile(
    label = "Flagged Share",
    value = formatPercent(summary.flaggedPercentage),
    subtitle = "${summary.flaggedPositionsCount} / ${summary.allPositionsCount} positions (max 25%)",
    valueColor = rateColor,
    icon = Icons.Rounded.Flag,
    accentColor = rateColor,
    modifier = modifier,
  )
}

@Composable
private fun OpenPositionsTile(
  summary: DashboardSummary,
  settings: DeskSettings,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current
  val overMax = summary.openPositionsCount > 4
  val overPersonal = summary.totalOpenRiskPct >= settings.personalTotalOpenRiskPct && summary.openPositionsCount > 0
  val color = when {
    overMax -> desk.loss
    overPersonal -> desk.warning
    else -> MaterialTheme.colorScheme.onSurface
  }
  MetricTile(
    label = "Open Positions",
    value = "${summary.openPositionsCount} / 4",
    subtitle = "Risk ${formatUsd(summary.totalOpenRiskDollars)} (${formatPercent(summary.totalOpenRiskPct)})",
    valueColor = color,
    icon = Icons.Rounded.Layers,
    accentColor = if (overMax) desk.loss else desk.goldAccent,
    modifier = modifier,
  )
}
