package com.example.domain

import kotlin.math.abs

object AcceptanceTestsRunner {

  fun runAll(): List<AcceptanceTestResult> {
    val baseSettings = DeskSettings(
      startingBalance = 50000.0,
      riskPerTradePct = 0.25,
      rewardRatio = 3.0,
      contractSize = 100.0,
      volumeStep = 0.01,
      minLot = 0.01,
      tickSize = null,
      tickValue = null,
      commissionPerLot = 0.0,
      pipSize = 0.10,
    )
    val baseAssumptions = RuleAssumptions()

    // Test 1: Balance 50000, buy 2650, stop 2645 -> 0.25 lots, risk $125, TP 2665, profit $375
    val t1 = RiskCalculator.calculate(
      direction = TradeDirection.BUY,
      currentBalance = 50000.0,
      entryPrice = 2650.0,
      stopLossPrice = 2645.0,
      settings = baseSettings,
    )
    val t1Pass = t1.isValid &&
      approx(t1.lots, 0.25) &&
      approx(t1.actualCashRisk, 125.0) &&
      approx(t1.takeProfitPrice, 2665.0) &&
      approx(t1.potentialProfit, 375.0)

    // Test 2: Balance 50000, stop distance 2.00 -> 0.62 lots, risk $124, profit $372
    val t2 = RiskCalculator.calculate(
      direction = TradeDirection.BUY,
      currentBalance = 50000.0,
      entryPrice = 2650.0,
      stopLossPrice = 2648.0,
      settings = baseSettings,
    )
    val t2Pass = t2.isValid &&
      approx(t2.lots, 0.62) &&
      approx(t2.actualCashRisk, 124.0) &&
      approx(t2.potentialProfit, 372.0)

    // Test 3: Balance 5000, stop distance 5.00 -> 0.02 lots, risk $10
    val t3 = RiskCalculator.calculate(
      direction = TradeDirection.BUY,
      currentBalance = 5000.0,
      entryPrice = 2650.0,
      stopLossPrice = 2645.0,
      settings = baseSettings,
    )
    val t3Pass = t3.isValid &&
      approx(t3.lots, 0.02) &&
      approx(t3.actualCashRisk, 10.0)

    // Test 4: 10 straight losses from 50000 at 0.25% -> $48,763.96
    val streaks = ChallengeEngine.computeLosingStreaks(50000.0, 0.25, 10)
    val tenth = streaks.lastOrNull()?.endingBalance ?: 0.0
    val t4Pass = approx(tenth, 48763.96)

    // Test 5: A 2-minute winning trade is flagged and its profit excluded
    val winTrade2m = TradePosition(
      id = "test_win_2m",
      direction = TradeDirection.BUY,
      lots = 0.25,
      entryPrice = 2650.0,
      stopLoss = 2645.0,
      openTimeServer = "2026-12-10 10:00:00",
      partialCloses = listOf(
        PartialClose(
          id = "pc_win",
          lotsClosed = 0.25,
          closeTimeServer = "2026-12-10 10:02:00",
          netPnl = 375.0,
        )
      ),
    )
    val dashWin = ChallengeEngine.evaluateDashboard(
      positions = listOf(winTrade2m),
      settings = baseSettings,
      assumptions = baseAssumptions,
      selectedServerDate = "2026-12-10",
    )
    val winEval = dashWin.evaluatedPositions.firstOrNull()
    val t5Pass = winEval != null &&
      winEval.isFlagged &&
      approx(dashWin.actualBalance, 50375.0) &&
      approx(dashWin.qualifiedBalance, 50000.0)

    // Test 6: A 2-minute losing trade is flagged and its loss still counted
    val lossTrade2m = TradePosition(
      id = "test_loss_2m",
      direction = TradeDirection.BUY,
      lots = 0.25,
      entryPrice = 2650.0,
      stopLoss = 2645.0,
      openTimeServer = "2026-12-10 11:00:00",
      partialCloses = listOf(
        PartialClose(
          id = "pc_loss",
          lotsClosed = 0.25,
          closeTimeServer = "2026-12-10 11:02:00",
          netPnl = -125.0,
        )
      ),
    )
    val dashLoss = ChallengeEngine.evaluateDashboard(
      positions = listOf(lossTrade2m),
      settings = baseSettings,
      assumptions = baseAssumptions,
      selectedServerDate = "2026-12-10",
    )
    val lossEval = dashLoss.evaluatedPositions.firstOrNull()
    val t6Pass = lossEval != null &&
      lossEval.isFlagged &&
      approx(dashLoss.actualBalance, 49875.0) &&
      approx(dashLoss.qualifiedBalance, 49875.0)

    return listOf(
      AcceptanceTestResult(
        id = 1,
        title = "Bal 50,000, Buy 2650 / SL 2645",
        expected = "0.25 lots, risk $125.00, TP 2665.00, profit $375.00",
        actual = "${fmt(t1.lots)} lots, risk $${fmt(t1.actualCashRisk)}, TP ${fmt(t1.takeProfitPrice)}, profit $${fmt(t1.potentialProfit)}",
        passed = t1Pass,
      ),
      AcceptanceTestResult(
        id = 2,
        title = "Bal 50,000, Stop distance 2.00",
        expected = "0.62 lots, risk $124.00, profit $372.00",
        actual = "${fmt(t2.lots)} lots, risk $${fmt(t2.actualCashRisk)}, profit $${fmt(t2.potentialProfit)}",
        passed = t2Pass,
      ),
      AcceptanceTestResult(
        id = 3,
        title = "Bal 5,000, Stop distance 5.00",
        expected = "0.02 lots, risk $10.00",
        actual = "${fmt(t3.lots)} lots, risk $${fmt(t3.actualCashRisk)}",
        passed = t3Pass,
      ),
      AcceptanceTestResult(
        id = 4,
        title = "10 straight losses from 50,000 @ 0.25%",
        expected = "$48,763.96",
        actual = "$${ChallengeEngine.formatMoney(tenth)}",
        passed = t4Pass,
      ),
      AcceptanceTestResult(
        id = 5,
        title = "2-min winning trade (+$375) flagged & profit excluded",
        expected = "Flagged, Actual $50,375.00, Qualified $50,000.00",
        actual = "${if (winEval?.isFlagged == true) "Flagged" else "Unflagged"}, Actual $${ChallengeEngine.formatMoney(dashWin.actualBalance)}, Qualified $${ChallengeEngine.formatMoney(dashWin.qualifiedBalance)}",
        passed = t5Pass,
      ),
      AcceptanceTestResult(
        id = 6,
        title = "2-min losing trade (-$125) flagged & loss counted",
        expected = "Flagged, Actual $49,875.00, Qualified $49,875.00",
        actual = "${if (lossEval?.isFlagged == true) "Flagged" else "Unflagged"}, Actual $${ChallengeEngine.formatMoney(dashLoss.actualBalance)}, Qualified $${ChallengeEngine.formatMoney(dashLoss.qualifiedBalance)}",
        passed = t6Pass,
      ),
    )
  }

  private fun approx(a: Double, b: Double, eps: Double = 0.001): Boolean = abs(a - b) <= eps
  private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
}
