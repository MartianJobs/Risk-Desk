package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.DeskSettings
import com.example.domain.JournalBundle
import com.example.domain.RuleAssumptions
import com.example.domain.TradePosition
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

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
      exportedAtServer = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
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
      return Result.success(
        PersistedDeskState(
          settings = bundle.settings,
          assumptions = bundle.assumptions,
          positions = bundle.positions,
        )
      )
    }
    val positionsOnly = runCatching { positionsAdapter.fromJson(trimmed) }.getOrNull()
    if (positionsOnly != null) {
      val current = load()
      return Result.success(current.copy(positions = positionsOnly))
    }
    return Result.failure(IllegalArgumentException("Unrecognized Challenge Risk Desk JSON format."))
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
