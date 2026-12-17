package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AcceptanceTestResult
import com.example.domain.ChallengeEngine
import com.example.domain.DeskSettings
import com.example.domain.RuleAssumptions
import com.example.ui.theme.LocalDeskColors
import com.example.ui.theme.MonoNumericStyle

@Composable
fun ConfigScreen(
  settings: DeskSettings,
  configSyncToken: Int,
  assumptions: RuleAssumptions,
  acceptanceTests: List<AcceptanceTestResult>,
  onSaveSettings: (DeskSettings) -> Unit,
  onSaveAssumptions: (RuleAssumptions) -> Unit,
  onExportJson: () -> Unit,
  onImportJson: () -> Unit,
  onResetAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current

  var startingBalance by remember { mutableStateOf(trimNum(settings.startingBalance)) }
  var riskPct by remember { mutableStateOf(trimNum(settings.riskPerTradePct)) }
  var rewardRatio by remember { mutableStateOf(trimNum(settings.rewardRatio)) }
  var contractSize by remember { mutableStateOf(trimNum(settings.contractSize)) }
  var volumeStep by remember { mutableStateOf(trimNum(settings.volumeStep)) }
  var minLot by remember { mutableStateOf(trimNum(settings.minLot)) }
  var tickSize by remember { mutableStateOf(settings.tickSize?.let { trimNum(it) } ?: "") }
  var tickValue by remember { mutableStateOf(settings.tickValue?.let { trimNum(it) } ?: "") }
  var commission by remember { mutableStateOf(trimNum(settings.commissionPerLot)) }
  var pipSize by remember { mutableStateOf(trimNum(settings.pipSize)) }
  var personalDailyLoss by remember { mutableStateOf(trimNum(settings.personalDailyLossPct)) }
  var personalOpenRisk by remember { mutableStateOf(trimNum(settings.personalTotalOpenRiskPct)) }
  var personalStreakPause by remember { mutableStateOf(settings.personalPauseConsecutiveLosses.toString()) }
  var utcOffset by remember { mutableStateOf(trimNum(settings.serverUtcOffsetHours)) }
  var customServerDate by remember { mutableStateOf(settings.customServerDateOverride ?: "") }

  var settingsFeedback by remember { mutableStateOf<String?>(null) }
  var settingsError by remember { mutableStateOf<String?>(null) }
  var showResetDialog by remember { mutableStateOf(false) }

  LaunchedEffect(settings, configSyncToken) {
    startingBalance = trimNum(settings.startingBalance)
    riskPct = trimNum(settings.riskPerTradePct)
    rewardRatio = trimNum(settings.rewardRatio)
    contractSize = trimNum(settings.contractSize)
    volumeStep = trimNum(settings.volumeStep)
    minLot = trimNum(settings.minLot)
    tickSize = settings.tickSize?.let { trimNum(it) } ?: ""
    tickValue = settings.tickValue?.let { trimNum(it) } ?: ""
    commission = trimNum(settings.commissionPerLot)
    pipSize = trimNum(settings.pipSize)
    personalDailyLoss = trimNum(settings.personalDailyLossPct)
    personalOpenRisk = trimNum(settings.personalTotalOpenRiskPct)
    personalStreakPause = settings.personalPauseConsecutiveLosses.toString()
    utcOffset = trimNum(settings.serverUtcOffsetHours)
    customServerDate = settings.customServerDateOverride ?: ""
    settingsError = null
  }

  LaunchedEffect(configSyncToken) {
    if (configSyncToken > 0) {
      settingsFeedback = null
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 960.dp)
        .align(Alignment.TopCenter),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Settings Card
      item {
        DeskCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
          Text("Account & MT5 XAUUSD Settings", style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Check MT5 > XAUUSD > Specification to verify contract size, tick size, tick value, volume step, and minimum lot.",
            style = MaterialTheme.typography.bodySmall,
            color = desk.goldAccent,
          )
          Spacer(modifier = Modifier.height(12.dp))

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumericField("Starting Balance ($)", startingBalance, { startingBalance = it }, Modifier.weight(1f))
            NumericField("Risk / Trade (%)", riskPct, { riskPct = it }, Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumericField("Reward Ratio (1:R)", rewardRatio, { rewardRatio = it }, Modifier.weight(1f))
            NumericField("Contract Size / Lot", contractSize, { contractSize = it }, Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumericField("Volume Step", volumeStep, { volumeStep = it }, Modifier.weight(1f))
            NumericField("Minimum Lot", minLot, { minLot = it }, Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumericField("Tick Size (opt.)", tickSize, { tickSize = it }, Modifier.weight(1f))
            NumericField("Tick Value $ (opt.)", tickValue, { tickValue = it }, Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(10.dp))
          NumericField("Commission / Lot (Round Turn $)", commission, { commission = it }, Modifier.fillMaxWidth())

          Spacer(modifier = Modifier.height(12.dp))
          Text("Display Pip Size (display only; never alters lot size)", style = MaterialTheme.typography.labelMedium)
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilterChip(
              selected = pipSize == "0.1" || pipSize == "0.10",
              onClick = { pipSize = "0.10" },
              label = { Text("0.10") },
            )
            FilterChip(
              selected = pipSize == "0.01",
              onClick = { pipSize = "0.01" },
              label = { Text("0.01") },
            )
            OutlinedTextField(
              value = pipSize,
              onValueChange = { pipSize = it },
              label = { Text("Custom Pip") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              textStyle = MaterialTheme.typography.bodyMedium.merge(MonoNumericStyle),
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(12.dp))

          Text("MT5 Server Clock & Date", style = MaterialTheme.typography.titleSmall)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Current MT5 server time: ${ChallengeEngine.currentMt5ServerNow(settings).format(ChallengeEngine.DISPLAY_FORMATTER)} (${ChallengeEngine.formatUtcOffset(settings.serverUtcOffsetHours)})",
            style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = utcOffset == "0" || utcOffset == "0.0",
              onClick = { utcOffset = "0" },
              label = { Text("UTC+0") },
            )
            FilterChip(
              selected = utcOffset == "2" || utcOffset == "2.0",
              onClick = { utcOffset = "2" },
              label = { Text("UTC+2") },
            )
            FilterChip(
              selected = utcOffset == "3" || utcOffset == "3.0",
              onClick = { utcOffset = "3" },
              label = { Text("UTC+3") },
            )
            if (customServerDate.isNotBlank()) {
              FilterChip(
                selected = false,
                onClick = { customServerDate = "" },
                label = { Text("Use Live Date") },
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = utcOffset,
              onValueChange = { utcOffset = it },
              label = { Text("UTC Offset (hrs)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              textStyle = MaterialTheme.typography.bodyLarge.merge(MonoNumericStyle),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = customServerDate,
              onValueChange = { customServerDate = it },
              label = { Text("Server Date (opt.)") },
              placeholder = { Text("YYYY-MM-DD") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyLarge.merge(MonoNumericStyle),
              modifier = Modifier.weight(1.4f),
            )
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(12.dp))

          Text("Personal Risk Limits (Warn Only — Do Not Flag)", style = MaterialTheme.typography.titleSmall)
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumericField("Daily Loss %", personalDailyLoss, { personalDailyLoss = it }, Modifier.weight(1f))
            NumericField("Total Open Risk %", personalOpenRisk, { personalOpenRisk = it }, Modifier.weight(1f))
            NumericField("Pause Streak", personalStreakPause, { personalStreakPause = it }, Modifier.weight(1f), isInt = true)
          }

          if (settingsError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(settingsError!!, style = MaterialTheme.typography.bodySmall, color = desk.loss)
          }
          if (settingsFeedback != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(settingsFeedback!!, style = MaterialTheme.typography.bodySmall, color = desk.profit)
          }

          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = {
              val sb = startingBalance.toDoubleOrNull()
              val rp = riskPct.toDoubleOrNull()
              val rr = rewardRatio.toDoubleOrNull()
              val cs = contractSize.toDoubleOrNull()
              val vs = volumeStep.toDoubleOrNull()
              val ml = minLot.toDoubleOrNull()
              val ts = if (tickSize.isBlank()) null else tickSize.toDoubleOrNull()
              val tv = if (tickValue.isBlank()) null else tickValue.toDoubleOrNull()
              val comm = commission.toDoubleOrNull()
              val pip = pipSize.toDoubleOrNull()
              val pdl = personalDailyLoss.toDoubleOrNull()
              val por = personalOpenRisk.toDoubleOrNull()
              val psp = personalStreakPause.toIntOrNull()
              val offset = utcOffset.toDoubleOrNull()
              val cleanDate = customServerDate.trim().takeIf { it.isNotEmpty() }

              if (sb == null || sb <= 0 || rp == null || rp <= 0 || rr == null || rr <= 0 ||
                cs == null || cs <= 0 || vs == null || vs <= 0 || ml == null || ml <= 0 ||
                comm == null || comm < 0 || pip == null || pip <= 0 ||
                pdl == null || pdl <= 0 || por == null || por <= 0 || psp == null || psp <= 0
              ) {
                settingsError = "All primary settings and personal limits must be valid positive numbers (commission >= 0)."
                settingsFeedback = null
                return@Button
              }
              if ((tickSize.isNotBlank() && (ts == null || ts <= 0)) ||
                (tickValue.isNotBlank() && (tv == null || tv <= 0)) ||
                ((ts != null) != (tv != null))
              ) {
                settingsError = "Provide both positive Tick Size and Tick Value, or leave both blank."
                settingsFeedback = null
                return@Button
              }
              if (offset == null || !offset.isFinite() || offset < -12.0 || offset > 14.0) {
                settingsError = "UTC offset must be between -12 and +14 hours."
                settingsFeedback = null
                return@Button
              }
              if (cleanDate != null && ChallengeEngine.parseServerDate(cleanDate) == null) {
                settingsError = "Server date override must be blank or YYYY-MM-DD (e.g. 2026-12-17)."
                settingsFeedback = null
                return@Button
              }

              settingsError = null
              settingsFeedback = "Settings saved locally."
              onSaveSettings(
                settings.copy(
                  startingBalance = sb,
                  riskPerTradePct = rp,
                  rewardRatio = rr,
                  contractSize = cs,
                  volumeStep = vs,
                  minLot = ml,
                  tickSize = ts,
                  tickValue = tv,
                  commissionPerLot = comm,
                  pipSize = pip,
                  personalDailyLossPct = pdl,
                  personalTotalOpenRiskPct = por,
                  personalPauseConsecutiveLosses = psp,
                  serverUtcOffsetHours = offset,
                  customServerDateOverride = cleanDate,
                )
              )
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("config_apply_settings_button"),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save Settings")
          }
        }
      }

      // Rule Interpretation Panel
      item {
        DeskCard {
          Text("Rule Interpretation", style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Configure how ambiguous challenge rules are evaluated across your journal.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))

          RuleToggleRow(
            title = "Active day requires >= 1 trade opened",
            subtitle = "An active day is a server date with at least one trade opened.",
            checked = assumptions.activeDayRequiresTradeOpened,
            onCheckedChange = {
              onSaveAssumptions(assumptions.copy(activeDayRequiresTradeOpened = it))
            },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          RuleToggleRow(
            title = "Daily loss includes open stop risk",
            subtitle = "Closed losses always count; toggle ON to add active open stop-loss risk.",
            checked = assumptions.dailyLossIncludesOpenStopRisk,
            onCheckedChange = {
              onSaveAssumptions(assumptions.copy(dailyLossIncludesOpenStopRisk = it))
            },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          RuleToggleRow(
            title = "Flag trades with no stop-loss",
            subtitle = "Automatically flag any position logged without a stop-loss price.",
            checked = assumptions.flagTradeWithoutStopLoss,
            onCheckedChange = {
              onSaveAssumptions(assumptions.copy(flagTradeWithoutStopLoss = it))
            },
          )

          Spacer(modifier = Modifier.height(12.dp))
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text("Fixed Challenge Rules", style = MaterialTheme.typography.labelLarge)
              Text("• Max 4 trades open simultaneously", style = MaterialTheme.typography.bodySmall)
              Text("• Max 10% risk per trade of account balance at open", style = MaterialTheme.typography.bodySmall)
              Text("• Daily loss cap: 30% of that server day's opening balance", style = MaterialTheme.typography.bodySmall)
              Text("• Duration: minimum 3 minutes, maximum 24 hours", style = MaterialTheme.typography.bodySmall)
              Text("• Minimum 4 active trading days & 5 qualified closed positions", style = MaterialTheme.typography.bodySmall)
              Text("• Disqualified if > 25% of positions breach rules (20–25% warns only)", style = MaterialTheme.typography.bodySmall)
              Text("• Flagged trade profits excluded from qualified balance; losses still count", style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }

      // Acceptance Tests Panel
      item {
        val passedCount = acceptanceTests.count { it.passed }
        val allPassed = passedCount == acceptanceTests.size
        DeskCard(
          borderColor = if (allPassed) desk.profit.copy(alpha = 0.5f) else desk.loss.copy(alpha = 0.5f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Acceptance Tests (Contract 100, Comm 0)", style = MaterialTheme.typography.titleLarge)
              Text(
                text = "Verified live against the calculation and rule engines.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            StatusPill(
              label = "$passedCount / ${acceptanceTests.size} PASS",
              containerColor = if (allPassed) desk.profitContainer else desk.lossContainer,
              contentColor = if (allPassed) desk.profit else desk.loss,
            )
          }

          Spacer(modifier = Modifier.height(12.dp))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            acceptanceTests.forEach { test ->
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                  1.dp,
                  if (test.passed) desk.profit.copy(alpha = 0.35f) else desk.loss.copy(alpha = 0.5f),
                ),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Icon(
                    imageVector = if (test.passed) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                    contentDescription = if (test.passed) "Passed" else "Failed",
                    tint = if (test.passed) desk.profit else desk.loss,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${test.id}. ${test.title}",
                      style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                      text = "Expected: ${test.expected}",
                      style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = "Actual: ${test.actual}",
                      style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
                      color = if (test.passed) desk.profit else desk.loss,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Export / Import / Reset Card
      item {
        DeskCard {
          Text("Journal Data & Backup", style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "All data stays strictly on-device. Export a JSON file backup or import an existing journal.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onExportJson,
              modifier = Modifier
                .weight(1f)
                .testTag("config_export_button"),
            ) {
              Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Export File")
            }
            OutlinedButton(
              onClick = onImportJson,
              modifier = Modifier
                .weight(1f)
                .testTag("config_import_button"),
            ) {
              Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Import File")
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = { showResetDialog = true },
            colors = ButtonDefaults.buttonColors(
              containerColor = desk.lossContainer,
              contentColor = desk.loss,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("config_reset_button"),
          ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reset Desk & Journal", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }
  }

  if (showResetDialog) {
    AlertDialog(
      onDismissRequest = { showResetDialog = false },
      title = { Text("Reset Challenge Risk Desk?") },
      text = {
        Text("This will clear all logged trades and restore all settings and rule assumptions to their defaults ($50,000 balance, 0.25% risk, 1:3 R:R). Export a backup first if needed.")
      },
      confirmButton = {
        Button(
          onClick = {
            onResetAll()
            showResetDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = desk.loss),
          modifier = Modifier.testTag("config_confirm_reset_button"),
        ) {
          Text("Confirm Reset")
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun NumericField(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  isInt: Boolean = false,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(
      keyboardType = if (isInt) KeyboardType.Number else KeyboardType.Decimal,
    ),
    textStyle = MaterialTheme.typography.bodyLarge.merge(MonoNumericStyle),
    modifier = modifier,
  )
}

@Composable
private fun RuleToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

private fun trimNum(value: Double): String {
  return if (value % 1.0 == 0.0) {
    value.toLong().toString()
  } else {
    value.toBigDecimal().stripTrailingZeros().toPlainString()
  }
}
