package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.CalculatorOutput
import com.example.domain.DeskSettings
import com.example.domain.TradeDirection
import com.example.ui.CalculatorFormState
import com.example.ui.theme.LocalDeskColors
import com.example.ui.theme.MonoNumericStyle

@Composable
fun CalculatorScreen(
  form: CalculatorFormState,
  output: CalculatorOutput,
  settings: DeskSettings,
  actualBalance: Double,
  onDirectionChange: (TradeDirection) -> Unit,
  onBalanceChange: (String) -> Unit,
  onSyncBalance: () -> Unit,
  onEntryChange: (String) -> Unit,
  onStopChange: (String) -> Unit,
  onPrefillJournal: () -> Unit,
  modifier: Modifier = Modifier,
) {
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
      item {
        if (isWide) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
          ) {
            CalculatorInputsCard(
              form = form,
              settings = settings,
              actualBalance = actualBalance,
              onDirectionChange = onDirectionChange,
              onBalanceChange = onBalanceChange,
              onSyncBalance = onSyncBalance,
              onEntryChange = onEntryChange,
              onStopChange = onStopChange,
              modifier = Modifier.weight(1f),
            )
            CalculatorOutputCard(
              form = form,
              output = output,
              settings = settings,
              onPrefillJournal = onPrefillJournal,
              modifier = Modifier.weight(1f),
            )
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CalculatorInputsCard(
              form = form,
              settings = settings,
              actualBalance = actualBalance,
              onDirectionChange = onDirectionChange,
              onBalanceChange = onBalanceChange,
              onSyncBalance = onSyncBalance,
              onEntryChange = onEntryChange,
              onStopChange = onStopChange,
            )
            CalculatorOutputCard(
              form = form,
              output = output,
              settings = settings,
              onPrefillJournal = onPrefillJournal,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CalculatorInputsCard(
  form: CalculatorFormState,
  settings: DeskSettings,
  actualBalance: Double,
  onDirectionChange: (TradeDirection) -> Unit,
  onBalanceChange: (String) -> Unit,
  onSyncBalance: () -> Unit,
  onEntryChange: (String) -> Unit,
  onStopChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current

  DeskCard(modifier = modifier) {
    Text("XAUUSD Position Sizer", style = MaterialTheme.typography.titleLarge)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = "Risk ${formatPercent(settings.riskPerTradePct)} • Target 1:${trimDecimal(settings.rewardRatio)} • Contract ${trimDecimal(settings.contractSize)}/lot • Step ${settings.volumeStep}",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(14.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val isBuy = form.direction == TradeDirection.BUY
      val isSell = form.direction == TradeDirection.SELL
      OutlinedButton(
        onClick = { onDirectionChange(TradeDirection.BUY) },
        modifier = Modifier
          .weight(1f)
          .height(48.dp)
          .testTag("calc_direction_buy"),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = if (isBuy) desk.profitContainer else MaterialTheme.colorScheme.surface,
          contentColor = if (isBuy) desk.profit else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = BorderStroke(
          width = if (isBuy) 1.5.dp else 1.dp,
          color = if (isBuy) desk.profit else MaterialTheme.colorScheme.outline,
        ),
      ) {
        Icon(Icons.Rounded.NorthEast, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("BUY", fontWeight = FontWeight.Bold)
      }

      OutlinedButton(
        onClick = { onDirectionChange(TradeDirection.SELL) },
        modifier = Modifier
          .weight(1f)
          .height(48.dp)
          .testTag("calc_direction_sell"),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = if (isSell) desk.lossContainer else MaterialTheme.colorScheme.surface,
          contentColor = if (isSell) desk.loss else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = BorderStroke(
          width = if (isSell) 1.5.dp else 1.dp,
          color = if (isSell) desk.loss else MaterialTheme.colorScheme.outline,
        ),
      ) {
        Icon(Icons.Rounded.SouthEast, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("SELL", fontWeight = FontWeight.Bold)
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text("Current Balance (USD)", style = MaterialTheme.typography.labelMedium)
      TextButton(
        onClick = onSyncBalance,
        modifier = Modifier.testTag("calc_sync_balance_button"),
      ) {
        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Use Journal (${formatUsd(actualBalance)})", style = MaterialTheme.typography.labelSmall)
      }
    }
    OutlinedTextField(
      value = form.balanceInput,
      onValueChange = onBalanceChange,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("calc_balance_input"),
      singleLine = true,
      prefix = { Text("$") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      textStyle = MaterialTheme.typography.titleMedium.merge(MonoNumericStyle),
    )

    Spacer(modifier = Modifier.height(12.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedTextField(
        value = form.entryInput,
        onValueChange = onEntryChange,
        label = { Text("Entry Price") },
        modifier = Modifier
          .weight(1f)
          .testTag("calc_entry_input"),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.titleMedium.merge(MonoNumericStyle),
      )
      OutlinedTextField(
        value = form.stopInput,
        onValueChange = onStopChange,
        label = { Text("Stop-Loss") },
        modifier = Modifier
          .weight(1f)
          .testTag("calc_stop_input"),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.titleMedium.merge(MonoNumericStyle),
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "Check MT5 > XAUUSD > Specification to verify contract size (${trimDecimal(settings.contractSize)}) and volume step (${settings.volumeStep}).",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun CalculatorOutputCard(
  form: CalculatorFormState,
  output: CalculatorOutput,
  settings: DeskSettings,
  onPrefillJournal: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (!output.isValid) {
      AlertBanner(
        title = "Invalid Setup",
        body = output.errorMessage ?: "Check inputs.",
        isError = true,
      )
      return
    }

    if (output.belowMinLot) {
      AlertBanner(
        title = output.minLotMessage ?: "Do not trade: minimum lot exceeds risk budget",
        body = "Raw size (${String.format(java.util.Locale.US, "%.4f", output.rawLots)} lots) rounds down below minimum lot (${settings.minLot}).",
        isError = true,
      )
    }

    if (output.exceedsTenPctCap) {
      AlertBanner(
        title = "Risk Exceeds 10% Challenge Limit",
        body = "Actual risk ${formatUsd(output.actualCashRisk)} (${formatPercent(output.riskPctOfBalance)}) exceeds the 10% max risk per trade rule. Adding to journal is blocked.",
        isError = true,
      )
    }

    if (output.hasTickContractMismatch && output.tickContractWarning != null) {
      AlertBanner(
        title = "Tick vs Contract Specification Mismatch",
        body = output.tickContractWarning,
        isError = false,
      )
    }

    DeskCard(
      borderColor = if (output.belowMinLot || output.exceedsTenPctCap) {
        desk.loss.copy(alpha = 0.5f)
      } else {
        desk.goldAccent.copy(alpha = 0.45f)
      },
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "RECOMMENDED SIZE",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StatusPill(
          label = if (output.usedTickSpec) "Tick Spec Active" else "Contract Spec",
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = desk.goldAccent,
        )
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "${formatLots(output.lots)} LOTS",
        style = MaterialTheme.typography.displaySmall.merge(MonoNumericStyle),
        color = if (output.belowMinLot || output.exceedsTenPctCap) desk.loss else desk.goldAccent,
      )
      Text(
        text = "Rounded down to ${settings.volumeStep} step (raw ${String.format(java.util.Locale.US, "%.4f", output.rawLots)})",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(14.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Spacer(modifier = Modifier.height(14.dp))

      ResultRow("Risk Budget (${formatPercent(settings.riskPerTradePct)})", formatUsd(output.riskBudget))
      Spacer(modifier = Modifier.height(8.dp))
      ResultRow(
        "Actual Cash Risk (${formatPercent(output.riskPctOfBalance)})",
        formatUsd(output.actualCashRisk),
        valueColor = if (output.belowMinLot || output.exceedsTenPctCap) desk.loss else MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(8.dp))
      ResultRow("Take-Profit (1:${trimDecimal(settings.rewardRatio)})", formatPrice(output.takeProfitPrice))
      Spacer(modifier = Modifier.height(8.dp))
      ResultRow(
        "Potential Profit",
        formatUsd(output.potentialProfit, includeSign = true),
        valueColor = desk.profit,
      )
      Spacer(modifier = Modifier.height(8.dp))
      ResultRow(
        "Stop Distance",
        "${formatPrice(output.distancePrice)} pts  •  ${String.format(java.util.Locale.US, "%.1f", output.distancePips)} pips",
      )

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "Display pip size = ${settings.pipSize} (display only; never alters lot size).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (!output.belowMinLot) {
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = onPrefillJournal,
          enabled = !output.exceedsTenPctCap,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("calc_log_to_journal_button"),
        ) {
          Icon(
            imageVector = if (output.exceedsTenPctCap) Icons.Rounded.Block else Icons.Rounded.PostAdd,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            if (output.exceedsTenPctCap) {
              "Blocked: Risk Exceeds 10% Limit"
            } else {
              "Log Setup to Journal (${form.direction.name} ${formatLots(output.lots)})"
            }
          )
        }
      }
    }
  }
}

@Composable
private fun ResultRow(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium.merge(MonoNumericStyle),
      color = valueColor,
    )
  }
}

private fun trimDecimal(v: Double): String {
  return if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
}
