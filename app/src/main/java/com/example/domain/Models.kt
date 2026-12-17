package com.example.domain

import com.squareup.moshi.JsonClass

enum class TradeDirection {
  BUY,
  SELL,
}

@JsonClass(generateAdapter = true)
data class DeskSettings(
  val startingBalance: Double = 50000.0,
  val riskPerTradePct: Double = 0.25,
  val rewardRatio: Double = 3.0,
  val contractSize: Double = 100.0,
  val volumeStep: Double = 0.01,
  val minLot: Double = 0.01,
  val tickSize: Double? = null,
  val tickValue: Double? = null,
  val commissionPerLot: Double = 0.0,
  val pipSize: Double = 0.10,
  val personalDailyLossPct: Double = 1.0,
  val personalTotalOpenRiskPct: Double = 1.0,
  val personalPauseConsecutiveLosses: Int = 4,
  val serverUtcOffsetHours: Double = 2.0,
  val customServerDateOverride: String? = null,
  val darkTheme: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class RuleAssumptions(
  val activeDayRequiresTradeOpened: Boolean = true,
  val dailyLossIncludesOpenStopRisk: Boolean = false,
  val flagTradeWithoutStopLoss: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class PartialClose(
  val id: String,
  val lotsClosed: Double,
  val closeTimeServer: String,
  val netPnl: Double,
  val closePrice: Double? = null,
)

@JsonClass(generateAdapter = true)
data class TradePosition(
  val id: String,
  val direction: TradeDirection,
  val lots: Double,
  val entryPrice: Double,
  val stopLoss: Double?,
  val movedStopLoss: Double? = null,
  val openTimeServer: String,
  val partialCloses: List<PartialClose> = emptyList(),
  val notes: String = "",
) {
  val closedLots: Double
    get() = partialCloses.sumOf { it.lotsClosed }

  val remainingLots: Double
    get() = (lots - closedLots).coerceAtLeast(0.0)

  val isFullyClosed: Boolean
    get() = lots > 0.0 && partialCloses.isNotEmpty() && remainingLots <= 0.0001

  val totalNetPnl: Double
    get() = partialCloses.sumOf { it.netPnl }

  val finalCloseTimeServer: String?
    get() = if (isFullyClosed) partialCloses.maxByOrNull { it.closeTimeServer }?.closeTimeServer else null
}

@JsonClass(generateAdapter = true)
data class JournalBundle(
  val version: Int = 1,
  val exportedAtServer: String,
  val settings: DeskSettings,
  val assumptions: RuleAssumptions,
  val positions: List<TradePosition>,
)

data class CalculatorOutput(
  val isValid: Boolean,
  val errorMessage: String? = null,
  val belowMinLot: Boolean = false,
  val minLotMessage: String? = null,
  val exceedsTenPctCap: Boolean = false,
  val riskPctOfBalance: Double = 0.0,
  val lots: Double = 0.0,
  val rawLots: Double = 0.0,
  val riskBudget: Double = 0.0,
  val lossPerLot: Double = 0.0,
  val actualCashRisk: Double = 0.0,
  val takeProfitPrice: Double = 0.0,
  val potentialProfit: Double = 0.0,
  val distancePrice: Double = 0.0,
  val distancePips: Double = 0.0,
  val usedTickSpec: Boolean = false,
  val hasTickContractMismatch: Boolean = false,
  val tickContractWarning: String? = null,
)

enum class FlagReasonCode {
  NO_STOP_LOSS,
  RISK_OVER_10_PCT,
  DURATION_UNDER_3M,
  DURATION_OVER_24H,
  INVALID_TIMESTAMPS,
  FIFTH_SIMULTANEOUS_POSITION,
  OPENED_AFTER_DAILY_LOSS_CAP,
}

data class FlagReason(
  val code: FlagReasonCode,
  val message: String,
)

data class EvaluatedPosition(
  val position: TradePosition,
  val durationSeconds: Long?,
  val balanceAtOpen: Double,
  val riskAtOpenDollars: Double?,
  val riskAtOpenPct: Double?,
  val simultaneousOpenAtEntry: Int,
  val flagReasons: List<FlagReason>,
  val actualContribution: Double,
  val qualifiedContribution: Double,
) {
  val isFlagged: Boolean
    get() = flagReasons.isNotEmpty()
}

enum class ChallengeStatus {
  IN_PROGRESS,
  QUALIFIED,
  AT_RISK_OF_DISQUALIFICATION,
}

enum class PersonalWarningType {
  DAILY_LOSS_LIMIT,
  TOTAL_OPEN_RISK_LIMIT,
  CONSECUTIVE_LOSSES_LIMIT,
}

data class PersonalWarning(
  val type: PersonalWarningType,
  val title: String,
  val detail: String,
)

data class DashboardSummary(
  val actualBalance: Double,
  val qualifiedBalance: Double,
  val totalActualPnl: Double,
  val totalQualifiedPnl: Double,
  val excludedFlaggedProfit: Double,
  val activeDays: Int,
  val activeDates: List<String>,
  val qualifiedClosedPositions: Int,
  val allPositionsCount: Int,
  val flaggedPositionsCount: Int,
  val flaggedPercentage: Double,
  val currentMt5ServerDate: String,
  val selectedServerDate: String,
  val todayOpeningBalance: Double,
  val todayClosedPnl: Double,
  val todayClosedLoss: Double,
  val openPositionsCount: Int,
  val totalOpenRiskDollars: Double,
  val totalOpenRiskPct: Double,
  val hasOpenPositionWithoutSl: Boolean,
  val todayEffectiveDailyLoss: Double,
  val todayChallengeCapDollars: Double,
  val todayPersonalLimitDollars: Double,
  val dailyCapBreachedDates: List<String>,
  val consecutiveLosses: Int,
  val status: ChallengeStatus,
  val statusReasons: List<String>,
  val approachingDisqualificationWarning: String?,
  val personalWarnings: List<PersonalWarning>,
  val evaluatedPositions: List<EvaluatedPosition>,
)

data class StreakRow(
  val lossCount: Int,
  val startingBalance: Double,
  val lossAmount: Double,
  val endingBalance: Double,
  val cumulativeDrawdownPct: Double,
)

data class AcceptanceTestResult(
  val id: Int,
  val title: String,
  val expected: String,
  val actual: String,
  val passed: Boolean,
)
