package com.example.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

object RiskCalculator {

  private val MC = MathContext(16, RoundingMode.HALF_UP)

  fun calculate(
    direction: TradeDirection,
    currentBalance: Double,
    entryPrice: Double,
    stopLossPrice: Double,
    settings: DeskSettings,
  ): CalculatorOutput {
    if (!currentBalance.isFinite() || currentBalance <= 0.0) {
      return CalculatorOutput(isValid = false, errorMessage = "Balance must be greater than 0.")
    }
    if (!entryPrice.isFinite() || entryPrice <= 0.0) {
      return CalculatorOutput(isValid = false, errorMessage = "Entry price must be greater than 0.")
    }
    if (!stopLossPrice.isFinite() || stopLossPrice <= 0.0) {
      return CalculatorOutput(isValid = false, errorMessage = "Stop-loss price must be greater than 0.")
    }
    if (settings.riskPerTradePct <= 0.0 || settings.contractSize <= 0.0 ||
      settings.volumeStep <= 0.0 || settings.minLot <= 0.0 || settings.rewardRatio <= 0.0
    ) {
      return CalculatorOutput(isValid = false, errorMessage = "Settings values (risk %, contract, step, min lot, R) must be positive.")
    }

    if (direction == TradeDirection.BUY && stopLossPrice >= entryPrice) {
      return CalculatorOutput(
        isValid = false,
        errorMessage = "Invalid BUY setup: stop-loss must be strictly below entry price.",
      )
    }
    if (direction == TradeDirection.SELL && stopLossPrice <= entryPrice) {
      return CalculatorOutput(
        isValid = false,
        errorMessage = "Invalid SELL setup: stop-loss must be strictly above entry price.",
      )
    }

    val bdBalance = BigDecimal.valueOf(currentBalance)
    val bdEntry = BigDecimal.valueOf(entryPrice)
    val bdStop = BigDecimal.valueOf(stopLossPrice)
    val bdRiskPct = BigDecimal.valueOf(settings.riskPerTradePct)
      .divide(BigDecimal.valueOf(100), MC)
    val bdR = BigDecimal.valueOf(settings.rewardRatio)
    val bdContractSize = BigDecimal.valueOf(settings.contractSize)
    val bdCommission = BigDecimal.valueOf(settings.commissionPerLot.coerceAtLeast(0.0))
    val bdStep = BigDecimal.valueOf(settings.volumeStep)
    val bdMinLot = BigDecimal.valueOf(settings.minLot)

    val bdDistance = bdEntry.subtract(bdStop).abs()
    val bdRiskBudget = bdBalance.multiply(bdRiskPct, MC)

    val contractLossPerLot = bdDistance.multiply(bdContractSize, MC).add(bdCommission)

    val tickSize = settings.tickSize
    val tickValue = settings.tickValue
    val useTick = tickSize != null && tickSize > 0.0 && tickValue != null && tickValue > 0.0

    val tickUnitValuePerPrice = if (useTick) {
      BigDecimal.valueOf(tickValue!!).divide(BigDecimal.valueOf(tickSize!!), MC)
    } else {
      bdContractSize
    }

    val tickLossPerLot = if (useTick) {
      bdDistance
        .divide(BigDecimal.valueOf(tickSize!!), MC)
        .multiply(BigDecimal.valueOf(tickValue!!), MC)
        .add(bdCommission)
    } else {
      contractLossPerLot
    }

    val activeLossPerLot = if (useTick) tickLossPerLot else contractLossPerLot
    if (activeLossPerLot <= BigDecimal.ZERO) {
      return CalculatorOutput(isValid = false, errorMessage = "Loss per lot must be greater than zero.")
    }

    val rawLots = bdRiskBudget.divide(activeLossPerLot, MC)
    val stepCount = rawLots.divide(bdStep, 10, RoundingMode.HALF_UP)
      .setScale(0, RoundingMode.FLOOR)
    val roundedLots = stepCount.multiply(bdStep)

    val belowMinLot = roundedLots < bdMinLot
    val minLotMsg = if (belowMinLot) {
      "Do not trade: minimum lot exceeds risk budget"
    } else {
      null
    }

    val actualCashRisk = roundedLots.multiply(activeLossPerLot, MC)
    val actualCashRiskDouble = actualCashRisk.setScale(2, RoundingMode.HALF_UP).toDouble()
    val riskPctOfBalance = (actualCashRisk.toDouble() / currentBalance) * 100.0
    val exceedsTenPctCap = actualCashRisk.toDouble() > currentBalance * 0.10 + 1e-6

    val tpDelta = bdDistance.multiply(bdR, MC)
    val tpPrice = if (direction == TradeDirection.BUY) {
      bdEntry.add(tpDelta)
    } else {
      bdEntry.subtract(tpDelta)
    }

    val rewardPerLot = tpDelta.multiply(tickUnitValuePerPrice, MC).subtract(bdCommission)
    val potentialProfit = roundedLots.multiply(rewardPerLot, MC)

    val pipSizeSafe = if (settings.pipSize > 0.0) settings.pipSize else 0.10
    val distancePips = bdDistance.divide(BigDecimal.valueOf(pipSizeSafe), MC)

    var hasMismatch = false
    var mismatchMsg: String? = null
    if (useTick) {
      val diffLossPerLot = tickLossPerLot.subtract(contractLossPerLot).abs().toDouble()
      val contractRawLots = bdRiskBudget.divide(contractLossPerLot, MC)
      val contractRoundedLots = contractRawLots
        .divide(bdStep, 10, RoundingMode.HALF_UP)
        .setScale(0, RoundingMode.FLOOR)
        .multiply(bdStep)
      if (diffLossPerLot > 0.0001 || abs(roundedLots.toDouble() - contractRoundedLots.toDouble()) > 0.00001) {
        hasMismatch = true
        mismatchMsg = "Tick-based spec ($${formatTwo(tickLossPerLot.toDouble())}/lot, ${formatTwo(roundedLots.toDouble())} lots) differs from contract-size calc ($${formatTwo(contractLossPerLot.toDouble())}/lot, ${formatTwo(contractRoundedLots.toDouble())} lots). Check MT5 > XAUUSD > Specification."
      }
    }

    return CalculatorOutput(
      isValid = true,
      belowMinLot = belowMinLot,
      minLotMessage = minLotMsg,
      exceedsTenPctCap = exceedsTenPctCap,
      riskPctOfBalance = riskPctOfBalance,
      lots = roundedLots.setScale(4, RoundingMode.HALF_UP).toDouble(),
      rawLots = rawLots.toDouble(),
      riskBudget = bdRiskBudget.setScale(2, RoundingMode.HALF_UP).toDouble(),
      lossPerLot = activeLossPerLot.setScale(2, RoundingMode.HALF_UP).toDouble(),
      actualCashRisk = actualCashRiskDouble,
      takeProfitPrice = tpPrice.setScale(2, RoundingMode.HALF_UP).toDouble(),
      potentialProfit = potentialProfit.setScale(2, RoundingMode.HALF_UP).toDouble(),
      distancePrice = bdDistance.setScale(2, RoundingMode.HALF_UP).toDouble(),
      distancePips = distancePips.setScale(2, RoundingMode.HALF_UP).toDouble(),
      usedTickSpec = useTick,
      hasTickContractMismatch = hasMismatch,
      tickContractWarning = mismatchMsg,
    )
  }

  private fun formatTwo(value: Double): String = String.format(java.util.Locale.US, "%.2f", value)
}
