package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.example.data.DeskStorage
import com.example.data.PersistedDeskState
import com.example.domain.AcceptanceTestResult
import com.example.domain.AcceptanceTestsRunner
import com.example.domain.CalculatorOutput
import com.example.domain.ChallengeEngine
import com.example.domain.DashboardSummary
import com.example.domain.DeskSettings
import com.example.domain.PartialClose
import com.example.domain.RiskCalculator
import com.example.domain.RuleAssumptions
import com.example.domain.StreakRow
import com.example.domain.TradeDirection
import com.example.domain.TradePosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class DeskTab {
  DASHBOARD,
  CALCULATOR,
  JOURNAL,
  STREAKS,
  CONFIG,
}

data class CalculatorFormState(
  val direction: TradeDirection = TradeDirection.BUY,
  val balanceInput: String = "50000",
  val entryInput: String = "2650.00",
  val stopInput: String = "2645.00",
  val useCustomBalance: Boolean = false,
)

data class DeskUiState(
  val activeTab: DeskTab = DeskTab.DASHBOARD,
  val settings: DeskSettings = DeskSettings(),
  val assumptions: RuleAssumptions = RuleAssumptions(),
  val positions: List<TradePosition> = emptyList(),
  val selectedServerDate: String = LocalDate.now().toString(),
  val dashboard: DashboardSummary = ChallengeEngine.evaluateDashboard(
    emptyList(),
    DeskSettings(),
    RuleAssumptions(),
    LocalDate.now().toString(),
  ),
  val calculatorForm: CalculatorFormState = CalculatorFormState(),
  val calculatorOutput: CalculatorOutput = RiskCalculator.calculate(
    TradeDirection.BUY,
    50000.0,
    2650.0,
    2645.0,
    DeskSettings(),
  ),
  val streakStartBalanceInput: String = "",
  val streaks: List<StreakRow> = ChallengeEngine.computeLosingStreaks(50000.0, 0.25, 20),
  val acceptanceTests: List<AcceptanceTestResult> = AcceptanceTestsRunner.runAll(),
  val prefillTradeDraft: TradePosition? = null,
  val statusBannerMessage: String? = null,
)

class RiskDeskViewModel(application: Application) : AndroidViewModel(application) {

  private val storage = DeskStorage(application)

  private val _uiState = MutableStateFlow(buildInitialState())
  val uiState: StateFlow<DeskUiState> = _uiState.asStateFlow()

  private fun buildInitialState(): DeskUiState {
    val persisted = storage.load()
    val today = LocalDate.now().toString()
    val dashboard = ChallengeEngine.evaluateDashboard(
      persisted.positions,
      persisted.settings,
      persisted.assumptions,
      today,
    )
    val initialBalance = dashboard.actualBalance
    val balStr = formatInputDecimal(initialBalance)
    val form = CalculatorFormState(balanceInput = balStr)
    val calcOutput = computeCalculator(form, persisted.settings)
    val streaks = ChallengeEngine.computeLosingStreaks(
      startingBalance = initialBalance,
      riskPerTradePct = persisted.settings.riskPerTradePct,
      maxLosses = 20,
    )
    return DeskUiState(
      settings = persisted.settings,
      assumptions = persisted.assumptions,
      positions = persisted.positions,
      selectedServerDate = today,
      dashboard = dashboard,
      calculatorForm = form,
      calculatorOutput = calcOutput,
      streakStartBalanceInput = balStr,
      streaks = streaks,
      acceptanceTests = AcceptanceTestsRunner.runAll(),
    )
  }

  private fun computeCalculator(form: CalculatorFormState, settings: DeskSettings): CalculatorOutput {
    val bal = form.balanceInput.toDoubleOrNull() ?: Double.NaN
    val entry = form.entryInput.toDoubleOrNull() ?: Double.NaN
    val stop = form.stopInput.toDoubleOrNull() ?: Double.NaN
    return RiskCalculator.calculate(
      direction = form.direction,
      currentBalance = bal,
      entryPrice = entry,
      stopLossPrice = stop,
      settings = settings,
    )
  }

  private fun recomputeState(
    settings: DeskSettings = _uiState.value.settings,
    assumptions: RuleAssumptions = _uiState.value.assumptions,
    positions: List<TradePosition> = _uiState.value.positions,
    selectedDate: String = _uiState.value.selectedServerDate,
    calcForm: CalculatorFormState = _uiState.value.calculatorForm,
    streakBalanceStr: String = _uiState.value.streakStartBalanceInput,
  ): DeskUiState {
    val dashboard = ChallengeEngine.evaluateDashboard(positions, settings, assumptions, selectedDate)
    val effectiveCalcForm = if (!calcForm.useCustomBalance) {
      calcForm.copy(balanceInput = formatInputDecimal(dashboard.actualBalance))
    } else {
      calcForm
    }
    val calcOutput = computeCalculator(effectiveCalcForm, settings)
    val streakBal = streakBalanceStr.toDoubleOrNull() ?: dashboard.actualBalance
    val streaks = ChallengeEngine.computeLosingStreaks(streakBal, settings.riskPerTradePct, 20)
    return _uiState.value.copy(
      settings = settings,
      assumptions = assumptions,
      positions = positions,
      selectedServerDate = selectedDate,
      dashboard = dashboard,
      calculatorForm = effectiveCalcForm,
      calculatorOutput = calcOutput,
      streakStartBalanceInput = streakBalanceStr,
      streaks = streaks,
    )
  }

  fun selectTab(tab: DeskTab) {
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun toggleTheme() {
    val updated = _uiState.value.settings.copy(darkTheme = !_uiState.value.settings.darkTheme)
    storage.saveSettings(updated)
    _uiState.update { recomputeState(settings = updated) }
  }

  fun updateSelectedServerDate(dateStr: String) {
    _uiState.update { recomputeState(selectedDate = dateStr) }
  }

  fun updateCalculatorDirection(direction: TradeDirection) {
    val form = _uiState.value.calculatorForm.copy(direction = direction)
    _uiState.update { recomputeState(calcForm = form) }
  }

  fun updateCalculatorBalance(value: String) {
    val form = _uiState.value.calculatorForm.copy(balanceInput = value, useCustomBalance = true)
    _uiState.update { recomputeState(calcForm = form) }
  }

  fun syncCalculatorToActualBalance() {
    val bal = formatInputDecimal(_uiState.value.dashboard.actualBalance)
    val form = _uiState.value.calculatorForm.copy(balanceInput = bal, useCustomBalance = false)
    _uiState.update { recomputeState(calcForm = form) }
  }

  fun updateCalculatorEntry(value: String) {
    val form = _uiState.value.calculatorForm.copy(entryInput = value)
    _uiState.update { recomputeState(calcForm = form) }
  }

  fun updateCalculatorStop(value: String) {
    val form = _uiState.value.calculatorForm.copy(stopInput = value)
    _uiState.update { recomputeState(calcForm = form) }
  }

  fun prefillJournalFromCalculator() {
    val state = _uiState.value
    val out = state.calculatorOutput
    if (!out.isValid || out.belowMinLot) return
    val entry = state.calculatorForm.entryInput.toDoubleOrNull() ?: return
    val stop = state.calculatorForm.stopInput.toDoubleOrNull()
    val nowServer = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
    val draft = TradePosition(
      id = UUID.randomUUID().toString(),
      direction = state.calculatorForm.direction,
      lots = out.lots,
      entryPrice = entry,
      stopLoss = stop,
      openTimeServer = nowServer,
      partialCloses = emptyList(),
    )
    _uiState.update { it.copy(activeTab = DeskTab.JOURNAL, prefillTradeDraft = draft) }
  }

  fun consumePrefillDraft() {
    _uiState.update { it.copy(prefillTradeDraft = null) }
  }

  fun upsertPosition(position: TradePosition) {
    val existing = _uiState.value.positions
    val updated = if (existing.any { it.id == position.id }) {
      existing.map { if (it.id == position.id) position else it }
    } else {
      existing + position
    }
    storage.savePositions(updated)
    _uiState.update { recomputeState(positions = updated) }
  }

  fun addPartialClose(positionId: String, partialClose: PartialClose) {
    val updated = _uiState.value.positions.map { pos ->
      if (pos.id == positionId) {
        pos.copy(partialCloses = pos.partialCloses + partialClose)
      } else {
        pos
      }
    }
    storage.savePositions(updated)
    _uiState.update { recomputeState(positions = updated) }
  }

  fun deletePosition(positionId: String) {
    val updated = _uiState.value.positions.filterNot { it.id == positionId }
    storage.savePositions(updated)
    _uiState.update { recomputeState(positions = updated) }
  }

  fun updateSettings(newSettings: DeskSettings) {
    storage.saveSettings(newSettings)
    _uiState.update {
      recomputeState(
        settings = newSettings,
        streakBalanceStr = if (!it.calculatorForm.useCustomBalance) {
          formatInputDecimal(newSettings.startingBalance + it.dashboard.totalActualPnl)
        } else {
          it.streakStartBalanceInput
        },
      )
    }
  }

  fun updateAssumptions(newAssumptions: RuleAssumptions) {
    storage.saveAssumptions(newAssumptions)
    _uiState.update { recomputeState(assumptions = newAssumptions) }
  }

  fun updateStreakStartingBalance(value: String) {
    _uiState.update { recomputeState(streakBalanceStr = value) }
  }

  fun useBalanceForStreaks(balance: Double) {
    val formatted = formatInputDecimal(balance)
    _uiState.update { recomputeState(streakBalanceStr = formatted) }
  }

  fun exportToUri(uri: Uri) {
    val ctx = getApplication<Application>()
    val state = _uiState.value
    val json = storage.exportBundleJson(
      PersistedDeskState(
        settings = state.settings,
        assumptions = state.assumptions,
        positions = state.positions,
      )
    )
    runCatching {
      ctx.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(json.toByteArray(Charsets.UTF_8))
      } ?: error("Unable to open destination file.")
    }.onSuccess {
      showBanner("Exported ${state.positions.size} position(s) and desk settings.")
    }.onFailure { err ->
      showBanner("Export failed: ${err.localizedMessage ?: "Unknown error"}")
    }
  }

  fun importFromUri(uri: Uri) {
    val ctx = getApplication<Application>()
    runCatching {
      val raw = ctx.contentResolver.openInputStream(uri)?.use { input ->
        input.bufferedReader(Charsets.UTF_8).readText()
      } ?: error("Unable to read selected file.")
      storage.parseImportedJson(raw).getOrThrow()
    }.onSuccess { imported ->
      storage.saveSettings(imported.settings)
      storage.saveAssumptions(imported.assumptions)
      storage.savePositions(imported.positions)
      val balStr = formatInputDecimal(imported.settings.startingBalance)
      _uiState.update {
        recomputeState(
          settings = imported.settings,
          assumptions = imported.assumptions,
          positions = imported.positions,
          calcForm = it.calculatorForm.copy(useCustomBalance = false),
          streakBalanceStr = balStr,
        ).copy(statusBannerMessage = "Imported ${imported.positions.size} position(s) from file.")
      }
    }.onFailure { err ->
      showBanner("Import failed: ${err.localizedMessage ?: "Invalid file"}")
    }
  }

  fun resetAll() {
    val fresh = storage.clearAll()
    val today = LocalDate.now().toString()
    val balStr = formatInputDecimal(fresh.settings.startingBalance)
    _uiState.update {
      recomputeState(
        settings = fresh.settings,
        assumptions = fresh.assumptions,
        positions = fresh.positions,
        selectedDate = today,
        calcForm = CalculatorFormState(balanceInput = balStr),
        streakBalanceStr = balStr,
      ).copy(statusBannerMessage = "Challenge Risk Desk reset to defaults.")
    }
  }

  fun dismissBanner() {
    _uiState.update { it.copy(statusBannerMessage = null) }
  }

  private fun showBanner(message: String) {
    _uiState.update { it.copy(statusBannerMessage = message) }
  }

  private fun formatInputDecimal(value: Double): String {
    return if (value % 1.0 == 0.0) {
      String.format(java.util.Locale.US, "%.0f", value)
    } else {
      String.format(java.util.Locale.US, "%.2f", value)
    }
  }
}
