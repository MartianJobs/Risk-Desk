package com.example

import com.example.domain.AcceptanceTestsRunner
import com.example.domain.ChallengeEngine
import com.example.domain.ChallengeStatus
import com.example.domain.DeskSettings
import com.example.domain.FlagReasonCode
import com.example.domain.PartialClose
import com.example.domain.PersonalWarningType
import com.example.domain.RiskCalculator
import com.example.domain.RuleAssumptions
import com.example.domain.TradeDirection
import com.example.domain.TradePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskDeskEngineTest {

  private val defaultSettings = DeskSettings()
  private val defaultAssumptions = RuleAssumptions()

  @Test
  fun allSixAcceptanceTestsPass() {
    val results = AcceptanceTestsRunner.runAll()
    assertEquals(6, results.size)
    results.forEach { result ->
      assertTrue("Acceptance test ${result.id} failed: ${result.actual}", result.passed)
    }
  }

  @Test
  fun calculatorRejectsInvalidStopLossSides() {
    val buyBad = RiskCalculator.calculate(TradeDirection.BUY, 50000.0, 2650.0, 2650.0, defaultSettings)
    assertFalse(buyBad.isValid)

    val sellBad = RiskCalculator.calculate(TradeDirection.SELL, 50000.0, 2650.0, 2649.0, defaultSettings)
    assertFalse(sellBad.isValid)
  }

  @Test
  fun calculatorBelowMinimumLotShowsDoNotTrade() {
    val out = RiskCalculator.calculate(TradeDirection.BUY, 500.0, 2650.0, 2645.0, defaultSettings)
    assertTrue(out.isValid)
    assertTrue(out.belowMinLot)
    assertEquals("Do not trade: minimum lot exceeds risk budget", out.minLotMessage)
  }

  @Test
  fun pipSizeNeverChangesLotSize() {
    val out010 = RiskCalculator.calculate(
      TradeDirection.BUY,
      50000.0,
      2650.0,
      2645.0,
      defaultSettings.copy(pipSize = 0.10),
    )
    val out001 = RiskCalculator.calculate(
      TradeDirection.BUY,
      50000.0,
      2650.0,
      2645.0,
      defaultSettings.copy(pipSize = 0.01),
    )
    assertEquals(out010.lots, out001.lots, 0.0001)
    assertEquals(50.0, out010.distancePips, 0.01)
    assertEquals(500.0, out001.distancePips, 0.01)
  }

  @Test
  fun tickMismatchTriggersWarning() {
    val out = RiskCalculator.calculate(
      TradeDirection.BUY,
      50000.0,
      2650.0,
      2645.0,
      defaultSettings.copy(tickSize = 0.01, tickValue = 2.0), // $200/pt instead of $100/pt
    )
    assertTrue(out.isValid)
    assertTrue(out.usedTickSpec)
    assertTrue(out.hasTickContractMismatch)
    assertEquals(0.12, out.lots, 0.0001)
  }

  @Test
  fun fifthSimultaneousTradeAndOver10PctRiskAndDailyCapAreFlagged() {
    val positions = (1..5).map { idx ->
      TradePosition(
        id = "p$idx",
        direction = TradeDirection.BUY,
        lots = 0.25,
        entryPrice = 2650.0,
        stopLoss = 2645.0,
        openTimeServer = "2026-12-10 10:0$idx:00",
        partialCloses = emptyList(),
      )
    }
    val summary = ChallengeEngine.evaluateDashboard(positions, defaultSettings, defaultAssumptions, "2026-12-10")
    assertFalse(summary.evaluatedPositions[3].isFlagged)
    assertTrue(summary.evaluatedPositions[4].isFlagged)
    assertTrue(summary.evaluatedPositions[4].flagReasons.any { it.code == FlagReasonCode.FIFTH_SIMULTANEOUS_POSITION })

    // Over 10% risk at open & daily cap breach
    val hugeLoss = TradePosition(
      id = "huge",
      direction = TradeDirection.BUY,
      lots = 15.0,
      entryPrice = 2650.0,
      stopLoss = 2640.0, // 15 * 10 * 100 = $15,000 (> 10% of 50k)
      openTimeServer = "2026-12-11 09:00:00",
      partialCloses = listOf(PartialClose("c1", 15.0, "2026-12-11 09:10:00", -16000.0)),
    )
    val afterCap = TradePosition(
      id = "after",
      direction = TradeDirection.BUY,
      lots = 0.10,
      entryPrice = 2650.0,
      stopLoss = 2645.0,
      openTimeServer = "2026-12-11 10:00:00",
      partialCloses = listOf(PartialClose("c2", 0.10, "2026-12-11 10:10:00", 150.0)),
    )
    val capSummary = ChallengeEngine.evaluateDashboard(
      listOf(hugeLoss, afterCap),
      defaultSettings,
      defaultAssumptions,
      "2026-12-11",
    )
    assertTrue(capSummary.evaluatedPositions[0].flagReasons.any { it.code == FlagReasonCode.RISK_OVER_10_PCT })
    assertTrue(capSummary.evaluatedPositions[1].flagReasons.any { it.code == FlagReasonCode.OPENED_AFTER_DAILY_LOSS_CAP })
  }

  @Test
  fun partialClosesCountOnceAndPersonalWarningsDoNotFlag() {
    // 5 qualified closed trades across 4 active days, including one with 2 partial closes,
    // plus 4 consecutive small losses (personal warning, NOT flagged!)
    val trades = listOf(
      TradePosition(
        id = "t1",
        direction = TradeDirection.BUY,
        lots = 0.40,
        entryPrice = 2650.0,
        stopLoss = 2645.0,
        openTimeServer = "2026-12-01 10:00:00",
        partialCloses = listOf(
          PartialClose("pc1", 0.20, "2026-12-01 10:10:00", 150.0),
          PartialClose("pc2", 0.20, "2026-12-01 10:20:00", 200.0),
        ),
      ),
      TradePosition(
        id = "t2",
        direction = TradeDirection.SELL,
        lots = 0.25,
        entryPrice = 2650.0,
        stopLoss = 2655.0,
        openTimeServer = "2026-12-02 10:00:00",
        partialCloses = listOf(PartialClose("pc3", 0.25, "2026-12-02 10:15:00", -125.0)),
      ),
      TradePosition(
        id = "t3",
        direction = TradeDirection.SELL,
        lots = 0.25,
        entryPrice = 2650.0,
        stopLoss = 2655.0,
        openTimeServer = "2026-12-03 10:00:00",
        partialCloses = listOf(PartialClose("pc4", 0.25, "2026-12-03 10:15:00", -125.0)),
      ),
      TradePosition(
        id = "t4",
        direction = TradeDirection.SELL,
        lots = 0.25,
        entryPrice = 2650.0,
        stopLoss = 2655.0,
        openTimeServer = "2026-12-04 10:00:00",
        partialCloses = listOf(PartialClose("pc5", 0.25, "2026-12-04 10:15:00", -125.0)),
      ),
      TradePosition(
        id = "t5",
        direction = TradeDirection.SELL,
        lots = 0.25,
        entryPrice = 2650.0,
        stopLoss = 2655.0,
        openTimeServer = "2026-12-04 11:00:00",
        partialCloses = listOf(PartialClose("pc6", 0.25, "2026-12-04 11:15:00", -125.0)),
      ),
    )

    val summary = ChallengeEngine.evaluateDashboard(trades, defaultSettings, defaultAssumptions, "2026-12-04")
    assertEquals(4, summary.activeDays)
    assertEquals(5, summary.qualifiedClosedPositions) // partial closes counted once!
    assertEquals(0, summary.flaggedPositionsCount) // personal limits do NOT flag
    assertEquals(ChallengeStatus.QUALIFIED, summary.status)
    assertEquals(4, summary.consecutiveLosses)
    assertTrue(summary.personalWarnings.any { it.type == PersonalWarningType.CONSECUTIVE_LOSSES_LIMIT })
  }
}
