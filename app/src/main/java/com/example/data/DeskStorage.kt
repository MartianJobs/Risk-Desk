package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.ChallengeEngine
import com.example.domain.DeskSettings
import com.example.domain.JournalBundle
import com.example.domain.RuleAssumptions
import com.example.domain.TradePosition
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

data class PersistedDeskState(
  val settings: DeskSettings = DeskSettings(),
  val assumptions: RuleAssumptions = RuleAssumptions(),
  val positions: List<TradePosition> = emptyList(),
)

class DeskStorage(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val settingsAdapter = moshi.adapter(DeskSettings::class.java)
  private val assumptionsAdapter = moshi.adapter(RuleAssumptions::class.java)
  private val positionsListType = Types.newParameterizedType(List::class.java, TradePosition::class.java)
  private val positionsAdapter = moshi.adapter<List<TradePosition>>(positionsListType)
  private val bundleAdapter = moshi.adapter(JournalBundle::class.java)

  fun load(): PersistedDeskState {
    val settings = prefs.getString(KEY_SETTINGS, null)?.let { json ->
      runCatching { settingsAdapter.fromJson(json) }.getOrNull()
    } ?: DeskSettings()

    val assumptions = prefs.getString(KEY_ASSUMPTIONS, null)?.let { json ->
      runCatching { assumptionsAdapter.fromJson(json) }.getOrNull()
    } ?: RuleAssumptions()

    val positions = prefs.getString(KEY_POSITIONS, null)?.let { json ->
      runCatching { positionsAdapter.fromJson(json) }.getOrNull()
    } ?: emptyList()

    return PersistedDeskState(
      settings = settings,
      assumptions = assumptions,
      positions = positions,
    )
  }

  fun saveSettings(settings: DeskSettings) {
    prefs.edit().putString(KEY_SETTINGS, settingsAdapter.toJson(settings)).apply()
  }

  fun saveAssumptions(assumptions: RuleAssumptions) {
    prefs.edit().putString(KEY_ASSUMPTIONS, assumptionsAdapter.toJson(assumptions)).apply()
  }

  fun savePositions(positions: List<TradePosition>) {
    prefs.edit().putString(KEY_POSITIONS, positionsAdapter.toJson(positions)).apply()
  }

  fun exportBundleJson(state: PersistedDeskState): String {
    val bundle = JournalBundle(
      version = 1,
      exportedAtServer = ChallengeEngine.currentMt5ServerNow(state.settings)
        .format(ChallengeEngine.DISPLAY_FORMATTER),
      settings = state.settings,
      assumptions = state.assumptions,
      positions = state.positions,
    )
    return moshi.adapter(JournalBundle::class.java).indent("  ").toJson(bundle)
  }

  fun parseImportedJson(rawJson: String): Result<PersistedDeskState> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Imported file is empty."))
    }

    val bundle = runCatching { bundleAdapter.fromJson(trimmed) }.getOrNull()
    if (bundle != null) {
      val validated = validateState(
        PersistedDeskState(
          settings = bundle.settings,
          assumptions = bundle.assumptions,
          positions = bundle.positions,
        )
      )
      return validated
    }

    val positionsOnly = runCatching { positionsAdapter.fromJson(trimmed) }.getOrNull()
    if (positionsOnly != null) {
      val current = load()
      return validateState(current.copy(positions = positionsOnly))
    }

    return Result.failure(IllegalArgumentException("Unrecognized Challenge Risk Desk JSON format."))
  }

  fun validateState(state: PersistedDeskState): Result<PersistedDeskState> {
    val s = state.settings
    if (!s.startingBalance.isFinite() || s.startingBalance <= 0.0 ||
      !s.riskPerTradePct.isFinite() || s.riskPerTradePct <= 0.0 ||
      !s.rewardRatio.isFinite() || s.rewardRatio <= 0.0 ||
      !s.contractSize.isFinite() || s.contractSize <= 0.0 ||
      !s.volumeStep.isFinite() || s.volumeStep <= 0.0 ||
      !s.minLot.isFinite() || s.minLot <= 0.0 ||
      !s.commissionPerLot.isFinite() || s.commissionPerLot < 0.0 ||
      !s.pipSize.isFinite() || s.pipSize <= 0.0 ||
      !s.personalDailyLossPct.isFinite() || s.personalDailyLossPct <= 0.0 ||
      !s.personalTotalOpenRiskPct.isFinite() || s.personalTotalOpenRiskPct <= 0.0 ||
      s.personalPauseConsecutiveLosses <= 0
    ) {
      return Result.failure(IllegalArgumentException("Imported settings contain invalid or non-positive values."))
    }

    if (!s.serverUtcOffsetHours.isFinite() || s.serverUtcOffsetHours < -12.0 || s.serverUtcOffsetHours > 14.0) {
      return Result.failure(IllegalArgumentException("Imported server UTC offset must be between -12 and +14 hours."))
    }

    val customDate = s.customServerDateOverride?.trim()?.takeIf { it.isNotEmpty() }
    if (customDate != null && ChallengeEngine.parseServerDate(customDate) == null) {
      return Result.failure(IllegalArgumentException("Imported custom server date '$customDate' is invalid (expected YYYY-MM-DD)."))
    }

    if ((s.tickSize != null) != (s.tickValue != null)) {
      return Result.failure(IllegalArgumentException("Imported settings must specify both tickSize and tickValue, or neither."))
    }
    if (s.tickSize != null && (!s.tickSize.isFinite() || s.tickSize <= 0.0)) {
      return Result.failure(IllegalArgumentException("Imported tickSize must be positive."))
    }
    if (s.tickValue != null && (!s.tickValue.isFinite() || s.tickValue <= 0.0)) {
      return Result.failure(IllegalArgumentException("Imported tickValue must be positive."))
    }

    val positionIds = HashSet<String>()
    val closeIds = HashSet<String>()

    for ((idx, pos) in state.positions.withIndex()) {
      val posId = pos.id.trim()
      if (posId.isEmpty()) {
        return Result.failure(IllegalArgumentException("Position #${idx + 1} has a blank ID."))
      }
      if (!positionIds.add(posId)) {
        return Result.failure(IllegalArgumentException("Duplicate position ID '$posId' in imported file."))
      }
      if (!pos.lots.isFinite() || pos.lots <= 0.0) {
        return Result.failure(IllegalArgumentException("Position '$posId' has invalid lots (${pos.lots})."))
      }
      if (!pos.entryPrice.isFinite() || pos.entryPrice <= 0.0) {
        return Result.failure(IllegalArgumentException("Position '$posId' has invalid entry price (${pos.entryPrice})."))
      }
      val stopErr = ChallengeEngine.validatePositionStop(pos.direction, pos.entryPrice, pos.stopLoss)
      if (stopErr != null) {
        return Result.failure(IllegalArgumentException("Position '$posId': $stopErr"))
      }
      if (pos.movedStopLoss != null && (!pos.movedStopLoss.isFinite() || pos.movedStopLoss <= 0.0)) {
        return Result.failure(IllegalArgumentException("Position '$posId' has invalid movedStopLoss."))
      }
      if (ChallengeEngine.parseServerTime(pos.openTimeServer) == null) {
        return Result.failure(IllegalArgumentException("Position '$posId' has invalid openTimeServer '${pos.openTimeServer}'."))
      }

      var closedSum = 0.0
      for ((cIdx, pc) in pos.partialCloses.withIndex()) {
        val pcId = pc.id.trim()
        if (pcId.isEmpty()) {
          return Result.failure(IllegalArgumentException("Position '$posId' close #${cIdx + 1} has a blank ID."))
        }
        if (!closeIds.add(pcId)) {
          return Result.failure(IllegalArgumentException("Duplicate partial close ID '$pcId' in imported file."))
        }
        if (!pc.lotsClosed.isFinite() || pc.lotsClosed <= 0.0) {
          return Result.failure(IllegalArgumentException("Partial close '$pcId' has invalid lotsClosed (${pc.lotsClosed})."))
        }
        if (!pc.netPnl.isFinite()) {
          return Result.failure(IllegalArgumentException("Partial close '$pcId' has invalid netPnl."))
        }
        if (pc.closePrice != null && (!pc.closePrice.isFinite() || pc.closePrice <= 0.0)) {
          return Result.failure(IllegalArgumentException("Partial close '$pcId' has invalid closePrice."))
        }
        if (ChallengeEngine.parseServerTime(pc.closeTimeServer) == null) {
          return Result.failure(IllegalArgumentException("Partial close '$pcId' has invalid closeTimeServer '${pc.closeTimeServer}'."))
        }
        closedSum += pc.lotsClosed
      }
      if (closedSum > pos.lots + 0.0001) {
        return Result.failure(IllegalArgumentException("Position '$posId' closed lots ($closedSum) exceed total lots (${pos.lots})."))
      }
    }

    val sanitizedSettings = s.copy(customServerDateOverride = customDate)
    return Result.success(state.copy(settings = sanitizedSettings))
  }

  fun clearAll(): PersistedDeskState {
    prefs.edit().clear().apply()
    return PersistedDeskState()
  }

  companion object {
    private const val PREFS_NAME = "challenge_risk_desk_local_store"
    private const val KEY_SETTINGS = "desk_settings"
    private const val KEY_ASSUMPTIONS = "rule_assumptions"
    private const val KEY_POSITIONS = "trade_positions"
  }
}
