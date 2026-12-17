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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.ChallengeEngine
import com.example.domain.DashboardSummary
import com.example.domain.DeskSettings
import com.example.domain.EvaluatedPosition
import com.example.domain.PartialClose
import com.example.domain.TradeDirection
import com.example.domain.TradePosition
import com.example.ui.theme.LocalDeskColors
import com.example.ui.theme.MonoNumericStyle
import java.util.UUID

enum class JournalFilter { ALL, OPEN, CLOSED, FLAGGED }

@Composable
fun JournalScreen(
  summary: DashboardSummary,
  settings: DeskSettings,
  prefillDraft: TradePosition?,
  onConsumePrefill: () -> Unit,
  onUpsertPosition: (TradePosition) -> Unit,
  onAddPartialClose: (String, PartialClose) -> Unit,
  onDeletePosition: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val desk = LocalDeskColors.current
  var filter by remember { mutableStateOf(JournalFilter.ALL) }
  var editingPosition by remember { mutableStateOf<TradePosition?>(null) }
  var showAddEditDialog by remember { mutableStateOf(false) }
  var partialCloseTarget by remember { mutableStateOf<TradePosition?>(null) }
  var deleteTarget by remember { mutableStateOf<TradePosition?>(null) }

  LaunchedEffect(prefillDraft) {
    if (prefillDraft != null) {
      editingPosition = prefillDraft
      showAddEditDialog = true
      onConsumePrefill()
    }
  }

  val filtered = remember(summary.evaluatedPositions, filter) {
    val sorted = summary.evaluatedPositions.sortedByDescending { it.position.openTimeServer }
    when (filter) {
      JournalFilter.ALL -> sorted
      JournalFilter.OPEN -> sorted.filter { !it.position.isFullyClosed }
      JournalFilter.CLOSED -> sorted.filter { it.position.isFullyClosed }
      JournalFilter.FLAGGED -> sorted.filter { it.isFlagged }
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 960.dp)
        .align(Alignment.TopCenter),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        DeskCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Actual Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = formatUsd(summary.actualBalance),
                style = MaterialTheme.typography.titleLarge.merge(MonoNumericStyle),
              )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
              Text("Qualified Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = formatUsd(summary.qualifiedBalance),
                style = MaterialTheme.typography.titleLarge.merge(MonoNumericStyle),
                color = desk.goldAccent,
              )
            }
          }
          if (summary.excludedFlaggedProfit > 0.0) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Flagged trade profits excluded from Qualified Balance: ${formatUsd(summary.excludedFlaggedProfit)} (losses still count).",
              style = MaterialTheme.typography.bodySmall,
              color = desk.warning,
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "MT5 server (${ChallengeEngine.formatUtcOffset(settings.serverUtcOffsetHours)})",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = {
                editingPosition = null
                showAddEditDialog = true
              },
              modifier = Modifier.testTag("journal_add_trade_button"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Log Position")
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = filter == JournalFilter.ALL,
            onClick = { filter = JournalFilter.ALL },
            label = { Text("All (${summary.allPositionsCount})") },
          )
          FilterChip(
            selected = filter == JournalFilter.OPEN,
            onClick = { filter = JournalFilter.OPEN },
            label = { Text("Open (${summary.openPositionsCount})") },
          )
          FilterChip(
            selected = filter == JournalFilter.CLOSED,
            onClick = { filter = JournalFilter.CLOSED },
            label = { Text("Closed (${summary.evaluatedPositions.count { it.position.isFullyClosed }})") },
          )
          FilterChip(
            selected = filter == JournalFilter.FLAGGED,
            onClick = { filter = JournalFilter.FLAGGED },
            label = { Text("Flagged (${summary.flaggedPositionsCount})") },
          )
        }
      }

      if (filtered.isEmpty()) {
        item {
          DeskCard {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.Rounded.ReceiptLong,
                contentDescription = null,
                tint = desk.goldAccent,
                modifier = Modifier.size(40.dp),
              )
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = if (summary.allPositionsCount == 0) "No MT5 XAUUSD positions logged yet" else "No positions match this filter",
                style = MaterialTheme.typography.titleMedium,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Log positions with MT5 server open/close timestamps and partial closes to track rule compliance.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(filtered, key = { it.position.id }) { evaluated ->
          PositionCard(
            evaluated = evaluated,
            onEdit = {
              editingPosition = evaluated.position
              showAddEditDialog = true
            },
            onAddPartialClose = { partialCloseTarget = evaluated.position },
            onDelete = { deleteTarget = evaluated.position },
          )
        }
      }
    }
  }

  if (showAddEditDialog) {
    AddEditPositionDialog(
      initial = editingPosition,
      settings = settings,
      onDismiss = { showAddEditDialog = false },
      onSave = { saved ->
        onUpsertPosition(saved)
        showAddEditDialog = false
      },
    )
  }

  val targetForPartial = partialCloseTarget
  if (targetForPartial != null) {
    AddPartialCloseDialog(
      position = targetForPartial,
      settings = settings,
      onDismiss = { partialCloseTarget = null },
      onSave = { pc ->
        onAddPartialClose(targetForPartial.id, pc)
        partialCloseTarget = null
      },
    )
  }

  val targetForDelete = deleteTarget
  if (targetForDelete != null) {
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      title = { Text("Delete Position?") },
      text = {
        Text("Remove ${targetForDelete.direction.name} ${formatLots(targetForDelete.lots)} lots @ ${formatPrice(targetForDelete.entryPrice)} and all its partial closes?")
      },
      confirmButton = {
        Button(
          onClick = {
            onDeletePosition(targetForDelete.id)
            deleteTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = desk.loss),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun PositionCard(
  evaluated: EvaluatedPosition,
  onEdit: () -> Unit,
  onAddPartialClose: () -> Unit,
  onDelete: () -> Unit,
) {
  val desk = LocalDeskColors.current
  val pos = evaluated.position
  val isBuy = pos.direction == TradeDirection.BUY
  val netPnl = pos.totalNetPnl
  val pnlColor = when {
    netPnl > 0.001 -> desk.profit
    netPnl < -0.001 -> desk.loss
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }

  DeskCard(
    borderColor = if (evaluated.isFlagged) desk.loss.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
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
        StatusPill(
          label = "${pos.direction.name} ${formatLots(pos.lots)}",
          containerColor = if (isBuy) desk.profitContainer else desk.lossContainer,
          contentColor = if (isBuy) desk.profit else desk.loss,
        )
        StatusPill(
          label = if (pos.isFullyClosed) "Closed" else "Open (${formatLots(pos.remainingLots)} rem)",
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          dotColor = if (pos.isFullyClosed) null else desk.goldAccent,
        )
        if (evaluated.isFlagged) {
          StatusPill(
            label = "FLAGGED",
            containerColor = desk.lossContainer,
            contentColor = desk.loss,
          )
        }
      }
      Text(
        text = if (pos.partialCloses.isEmpty()) "Open" else formatUsd(netPnl, includeSign = true),
        style = MaterialTheme.typography.titleMedium.merge(MonoNumericStyle),
        color = pnlColor,
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Entry: ${formatPrice(pos.entryPrice)}",
        style = MaterialTheme.typography.bodyMedium.merge(MonoNumericStyle),
      )
      Text(
        text = "Init SL: ${pos.stopLoss?.let { formatPrice(it) } ?: "NONE"}",
        style = MaterialTheme.typography.bodyMedium.merge(MonoNumericStyle),
        color = if (pos.stopLoss == null) desk.loss else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = evaluated.riskAtOpenDollars?.let { "Risk: ${formatUsd(it)}" } ?: "Risk: N/A",
        style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (pos.movedStopLoss != null) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Moved SL (trailing / profit lock): ${formatPrice(pos.movedStopLoss)}",
        style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
        color = desk.profit,
      )
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Open: ${pos.openTimeServer}" + (pos.finalCloseTimeServer?.let { "  •  Close: $it" } ?: ""),
      style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (evaluated.durationSeconds != null) {
      Text(
        text = "Duration: ${ChallengeEngine.formatDuration(evaluated.durationSeconds)}  •  Bal at open: ${formatUsd(evaluated.balanceAtOpen)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (evaluated.isFlagged) {
      Spacer(modifier = Modifier.height(10.dp))
      Surface(
        shape = MaterialTheme.shapes.small,
        color = desk.lossContainer,
        border = BorderStroke(1.dp, desk.loss.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Flag, contentDescription = "Flagged reasons", tint = desk.loss, modifier = Modifier.size(16.dp))
            Text(
              text = if (pos.totalNetPnl > 0.0) {
                "Rule Breach — Profit excluded from Qualified Balance"
              } else {
                "Rule Breach — Loss still counts toward Qualified Balance"
              },
              style = MaterialTheme.typography.labelMedium,
              color = desk.loss,
            )
          }
          evaluated.flagReasons.forEach { reason ->
            Text("• ${reason.message}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
          }
        }
      }
    }

    if (pos.partialCloses.isNotEmpty()) {
      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "Grouped Closes (${pos.partialCloses.size})",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(4.dp))
      pos.partialCloses.forEach { pc ->
        val pcColor = if (pc.netPnl >= 0.0) desk.profit else desk.loss
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${formatLots(pc.lotsClosed)} lots @ ${pc.closeTimeServer}",
            style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = formatUsd(pc.netPnl, includeSign = true),
            style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
            color = pcColor,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (!pos.isFullyClosed) {
        OutlinedButton(
          onClick = onAddPartialClose,
          modifier = Modifier.padding(end = 6.dp),
        ) {
          Icon(Icons.Rounded.Splitscreen, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Add Close")
        }
      }
      IconButton(onClick = onEdit) {
        Icon(Icons.Rounded.Edit, contentDescription = "Edit position", modifier = Modifier.size(20.dp))
      }
      IconButton(onClick = onDelete) {
        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete position", tint = desk.loss, modifier = Modifier.size(20.dp))
      }
    }
  }
}

@Composable
private fun AddEditPositionDialog(
  initial: TradePosition?,
  settings: DeskSettings,
  onDismiss: () -> Unit,
  onSave: (TradePosition) -> Unit,
) {
  val desk = LocalDeskColors.current
  val defaultOpen = remember(initial, settings) {
    initial?.openTimeServer ?: ChallengeEngine.currentMt5ServerNow(settings).format(ChallengeEngine.DISPLAY_FORMATTER)
  }

  var direction by remember(initial) { mutableStateOf(initial?.direction ?: TradeDirection.BUY) }
  var lotsInput by remember(initial) { mutableStateOf(initial?.lots?.let { formatLots(it) } ?: "0.25") }
  var entryInput by remember(initial) { mutableStateOf(initial?.entryPrice?.let { formatPrice(it) } ?: "2650.00") }
  var stopInput by remember(initial) { mutableStateOf(initial?.stopLoss?.let { formatPrice(it) } ?: "2645.00") }
  var movedStopInput by remember(initial) { mutableStateOf(initial?.movedStopLoss?.let { formatPrice(it) } ?: "") }
  var openTimeInput by remember(initial) { mutableStateOf(defaultOpen) }
  val partialCloses = remember(initial) {
    mutableStateListOf<PartialClose>().apply {
      initial?.partialCloses?.let { addAll(it) }
    }
  }

  var closeLotsInput by remember { mutableStateOf("") }
  var closeTimeInput by remember { mutableStateOf("") }
  var closePnlInput by remember { mutableStateOf("") }
  var formError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Log MT5 Position" else "Edit Position") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = direction == TradeDirection.BUY,
            onClick = { direction = TradeDirection.BUY },
            label = { Text("BUY") },
            modifier = Modifier.weight(1f),
          )
          FilterChip(
            selected = direction == TradeDirection.SELL,
            onClick = { direction = TradeDirection.SELL },
            label = { Text("SELL") },
            modifier = Modifier.weight(1f),
          )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = lotsInput,
            onValueChange = { lotsInput = it },
            label = { Text("Total Lots") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = entryInput,
            onValueChange = { entryInput = it },
            label = { Text("Entry") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
        }

        OutlinedTextField(
          value = stopInput,
          onValueChange = { stopInput = it },
          label = { Text("Initial Stop-Loss (blank = no SL, flagged)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = movedStopInput,
          onValueChange = { movedStopInput = it },
          label = { Text("Moved SL (opt., e.g. BE or in profit)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = openTimeInput,
          onValueChange = { openTimeInput = it },
          label = { Text("Open Time (MT5 Server)") },
          placeholder = { Text("YYYY-MM-DD HH:MM:SS") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Close / Partial Closes (grouped under position)", style = MaterialTheme.typography.labelMedium)

        partialCloses.forEachIndexed { idx, pc ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${formatLots(pc.lotsClosed)} lots • ${pc.closeTimeServer} • ${formatUsd(pc.netPnl, true)}",
              style = MaterialTheme.typography.bodySmall.merge(MonoNumericStyle),
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { partialCloses.removeAt(idx) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove close", tint = desk.loss, modifier = Modifier.size(18.dp))
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = closeLotsInput,
            onValueChange = { closeLotsInput = it },
            label = { Text("Close Lots") },
            placeholder = { Text(lotsInput) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = closePnlInput,
            onValueChange = { closePnlInput = it },
            label = { Text("Net P/L ($)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
        }

        OutlinedTextField(
          value = closeTimeInput,
          onValueChange = { closeTimeInput = it },
          label = { Text("Close Time (MT5 Server)") },
          placeholder = { Text("YYYY-MM-DD HH:MM:SS") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(
            onClick = {
              val openDt = ChallengeEngine.parseServerTime(openTimeInput)
                ?: ChallengeEngine.currentMt5ServerNow(settings)
              closeTimeInput = openDt.plusMinutes(5).format(ChallengeEngine.DISPLAY_FORMATTER)
              if (closeLotsInput.isBlank()) closeLotsInput = lotsInput
            },
          ) { Text("+5m from open") }
          TextButton(
            onClick = {
              val lotsVal = closeLotsInput.ifBlank { lotsInput }.toDoubleOrNull()
              val pnlVal = closePnlInput.toDoubleOrNull()
              val closeDt = ChallengeEngine.parseServerTime(closeTimeInput)
              if (lotsVal == null || lotsVal <= 0.0 || pnlVal == null || closeDt == null) {
                formError = "Enter valid close lots, close time, and net P/L to append."
              } else {
                formError = null
                partialCloses.add(
                  PartialClose(
                    id = UUID.randomUUID().toString(),
                    lotsClosed = lotsVal,
                    closeTimeServer = closeDt.format(ChallengeEngine.DISPLAY_FORMATTER),
                    netPnl = pnlVal,
                  )
                )
                closeLotsInput = ""
                closeTimeInput = ""
                closePnlInput = ""
              }
            },
          ) { Text("+ Append Close") }
        }

        if (formError != null) {
          Text(formError!!, style = MaterialTheme.typography.bodySmall, color = desk.loss)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val lotsVal = lotsInput.toDoubleOrNull()
          val entryVal = entryInput.toDoubleOrNull()
          val stopVal = if (stopInput.isBlank()) null else stopInput.toDoubleOrNull()
          val movedStopVal = if (movedStopInput.isBlank()) null else movedStopInput.toDoubleOrNull()
          val openDt = ChallengeEngine.parseServerTime(openTimeInput)
          if (lotsVal == null || lotsVal <= 0.0 || entryVal == null || entryVal <= 0.0 || openDt == null) {
            formError = "Valid lots, entry price, and open server time are required."
            return@Button
          }
          if (stopInput.isNotBlank() && (stopVal == null || stopVal <= 0.0)) {
            formError = "Initial stop-loss must be blank or a positive price."
            return@Button
          }
          val sideError = ChallengeEngine.validatePositionStop(direction, entryVal, stopVal)
          if (sideError != null) {
            formError = sideError
            return@Button
          }
          if (movedStopInput.isNotBlank() && (movedStopVal == null || movedStopVal <= 0.0)) {
            formError = "Moved stop-loss must be blank or a positive price."
            return@Button
          }

          val finalCloses = partialCloses.toMutableList()
          if (closePnlInput.isNotBlank() || closeTimeInput.isNotBlank()) {
            val cLots = closeLotsInput.ifBlank { lotsInput }.toDoubleOrNull()
            val cPnl = closePnlInput.toDoubleOrNull()
            val cDt = ChallengeEngine.parseServerTime(closeTimeInput)
            if (cLots == null || cLots <= 0.0 || cPnl == null || cDt == null) {
              formError = "Finish or clear the close fields before saving."
              return@Button
            }
            finalCloses.add(
              PartialClose(
                id = UUID.randomUUID().toString(),
                lotsClosed = cLots,
                closeTimeServer = cDt.format(ChallengeEngine.DISPLAY_FORMATTER),
                netPnl = cPnl,
              )
            )
          }
          val totalClosed = finalCloses.sumOf { it.lotsClosed }
          if (totalClosed > lotsVal + 0.0001) {
            formError = "Closed lots (${formatLots(totalClosed)}) exceed total position lots (${formatLots(lotsVal)})."
            return@Button
          }

          onSave(
            TradePosition(
              id = initial?.id ?: UUID.randomUUID().toString(),
              direction = direction,
              lots = lotsVal,
              entryPrice = entryVal,
              stopLoss = stopVal,
              movedStopLoss = movedStopVal,
              openTimeServer = openDt.format(ChallengeEngine.DISPLAY_FORMATTER),
              partialCloses = finalCloses,
            )
          )
        },
        modifier = Modifier.testTag("dialog_save_position_button"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun AddPartialCloseDialog(
  position: TradePosition,
  settings: DeskSettings,
  onDismiss: () -> Unit,
  onSave: (PartialClose) -> Unit,
) {
  val desk = LocalDeskColors.current
  var lotsInput by remember(position) { mutableStateOf(formatLots(position.remainingLots)) }
  var closeTimeInput by remember(position, settings) {
    mutableStateOf(ChallengeEngine.currentMt5ServerNow(settings).format(ChallengeEngine.DISPLAY_FORMATTER))
  }
  var netPnlInput by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Partial / Full Close") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Remaining open: ${formatLots(position.remainingLots)} lots",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = lotsInput,
          onValueChange = { lotsInput = it },
          label = { Text("Lots Closed") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = closeTimeInput,
          onValueChange = { closeTimeInput = it },
          label = { Text("Close Time (MT5 Server)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = netPnlInput,
          onValueChange = { netPnlInput = it },
          label = { Text("Net P/L (USD)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
          Text(error!!, style = MaterialTheme.typography.bodySmall, color = desk.loss)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val lotsVal = lotsInput.toDoubleOrNull()
          val pnlVal = netPnlInput.toDoubleOrNull()
          val closeDt = ChallengeEngine.parseServerTime(closeTimeInput)
          if (lotsVal == null || lotsVal <= 0.0 || lotsVal > position.remainingLots + 0.0001) {
            error = "Lots closed must be between 0.01 and ${formatLots(position.remainingLots)}."
            return@Button
          }
          if (pnlVal == null || closeDt == null) {
            error = "Enter a valid close time and net P/L."
            return@Button
          }
          onSave(
            PartialClose(
              id = UUID.randomUUID().toString(),
              lotsClosed = lotsVal,
              closeTimeServer = closeDt.format(ChallengeEngine.DISPLAY_FORMATTER),
              netPnl = pnlVal,
            )
          )
        }
      ) {
        Text("Add Close")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
