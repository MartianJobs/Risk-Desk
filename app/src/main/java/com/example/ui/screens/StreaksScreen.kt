package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.DeskSettings
import com.example.domain.StreakRow
import com.example.ui.theme.LocalDeskColors
import com.example.ui.theme.MonoNumericStyle

@Composable
fun StreaksScreen(
  startBalanceInput: String,
  useCustomStreakBalance: Boolean,
  streaks: List<StreakRow>,
  settings: DeskSettings,
  actualBalance: Double,
  qualifiedBalance: Double,
  onStartBalanceChange: (String) -> Unit,
  onSyncActualBalance: () -> Unit,
  onUsePresetBalance: (Double) -> Unit,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 960.dp)
        .align(Alignment.TopCenter),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        DeskCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Losing Streak Simulator (1–20)", style = MaterialTheme.typography.titleLarge)
            StatusPill(
              label = if (useCustomStreakBalance) "Custom" else "Following Actual",
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor = if (useCustomStreakBalance) MaterialTheme.colorScheme.onSurfaceVariant else desk.goldAccent,
            )
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Compounding at ${formatPercent(settings.riskPerTradePct)} risk per trade (cent-rounded per trade).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = startBalanceInput,
            onValueChange = onStartBalanceChange,
            label = { Text("Starting Balance (USD)") },
            prefix = { Text("$") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.titleMedium.merge(MonoNumericStyle),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("streaks_start_balance_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = !useCustomStreakBalance,
              onClick = onSyncActualBalance,
              label = { Text("Follow Actual (${formatUsd(actualBalance)})") },
            )
            FilterChip(
              selected = false,
              onClick = { onUsePresetBalance(settings.startingBalance) },
              label = { Text("Start (${formatUsd(settings.startingBalance)})") },
            )
            FilterChip(
              selected = false,
              onClick = { onUsePresetBalance(qualifiedBalance) },
              label = { Text("Qualified (${formatUsd(qualifiedBalance)})") },
            )
          }

          if (streaks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            StreakCurveChart(
              rows = streaks,
              modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
            )
          }
        }
      }

      if (streaks.isNotEmpty()) {
        item {
          DeskCard {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            ) {
              Text("#", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.5f))
              Text("Start Bal", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1.3f), textAlign = TextAlign.End)
              Text("Loss", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
              Text("End Bal", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1.4f), textAlign = TextAlign.End)
              Text("DD %", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          }
        }

        items(streaks, key = { it.lossCount }) { row ->
          val isPauseRow = row.lossCount == settings.personalPauseConsecutiveLosses
          val rowBg = if (isPauseRow) desk.warningContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(rowBg, MaterialTheme.shapes.small)
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${row.lossCount}",
              style = MaterialTheme.typography.labelLarge.merge(MonoNumericStyle),
              color = if (isPauseRow) desk.warning else desk.goldAccent,
              modifier = Modifier.weight(0.5f),
            )
            Text(
              text = formatUsd(row.startingBalance),
              style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
              textAlign = TextAlign.End,
              modifier = Modifier.weight(1.3f),
            )
            Text(
              text = "-${formatUsd(row.lossAmount)}",
              style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
              color = desk.loss,
              textAlign = TextAlign.End,
              modifier = Modifier.weight(1.1f),
            )
            Text(
              text = formatUsd(row.endingBalance),
              style = MaterialTheme.typography.bodyMedium.merge(MonoNumericStyle).copy(fontWeight = FontWeight.SemiBold),
              textAlign = TextAlign.End,
              modifier = Modifier.weight(1.4f),
            )
            Text(
              text = "-${formatPercent(row.cumulativeDrawdownPct)}",
              style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.End,
              modifier = Modifier.weight(0.9f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StreakCurveChart(
  rows: List<StreakRow>,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current
  val lineColor = desk.goldAccent
  val gridColor = MaterialTheme.colorScheme.outlineVariant

  Canvas(modifier = modifier) {
    if (rows.isEmpty()) return@Canvas
    val startVal = rows.first().startingBalance
    val endVal = rows.last().endingBalance
    val minVal = (endVal * 0.995).coerceAtMost(startVal * 0.95)
    val maxVal = startVal * 1.002
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    for (i in 0..3) {
      val y = size.height * (i / 3f)
      drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }

    val points = mutableListOf<Offset>()
    val count = rows.size
    points.add(Offset(0f, ((maxVal - startVal) / span).toFloat() * size.height))
    rows.forEachIndexed { idx, row ->
      val x = ((idx + 1).toFloat() / count.toFloat()) * size.width
      val y = ((maxVal - row.endingBalance) / span).toFloat() * size.height
      points.add(Offset(x, y.coerceIn(0f, size.height)))
    }

    val path = Path().apply {
      moveTo(points.first().x, points.first().y)
      for (i in 1 until points.size) {
        lineTo(points[i].x, points[i].y)
      }
    }
    drawPath(
      path = path,
      color = lineColor,
      style = Stroke(width = 4f, cap = StrokeCap.Round),
    )

    points.forEach { pt ->
      drawCircle(color = lineColor, radius = 5f, center = pt)
    }
  }
}
