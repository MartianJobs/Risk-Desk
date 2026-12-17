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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
      defaultSettings.copy(tickSize = 0.01, tickValue = 2.0),
    )
    assertTrue(out.isValid)
    assertTrue(out.usedTickSpec)
    assertTrue(out.hasTickContractMismatch)
    assertEquals(0.12, out.lots, 0.0001)
  }

  // Unit test for Bug 1: same-timestamp open & close removes closed position; earlier close processes before new open
  @Test
  fun sameTimestampCloseRemovesPositionAndEarlierClosesProcessFirst() {
    val earlierCloseAt10 = TradePosition(
      id = "earlier",
      direction = TradeDirection.BUY,
      lots = 0.25,
      entryPrice = 2650.0,
      stopLoss = 2645.0,
      openTimeServer = "2026-12-10 09:00:00",
      partialCloses = listOf(PartialClose("pc_earlier", 0.25, "2026-12-10 10:00:00", 100.0)),
    )
    val instantOpenCloseAt10 = TradePosition(
      id = "instant",
      direction = TradeDirection.BUY,
      lots = 0.25,
      entryPrice = 2650.0,
      stopLoss = 2645.0,
      openTimeServer = "2026-12-10 10:00:00",
      partialCloses = listOf(PartialClose("pc_instant", 0.25, "2026-12-10 10:00:00", -50.0)),
    )
    val open1 = TradePosition("o1", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-10 10:00:00")
    val open2 = TradePosition("o2", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-10 10:01:00")
    val open3 = TradePosition("o3", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-10 10:02:00")
    val open4 = TradePosition("o4", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-10 10:03:00")

    val summary = ChallengeEngine.evaluateDashboard(
      listOf(earlierCloseAt10, instantOpenCloseAt10, open1, open2, open3, open4),
      defaultSettings,
      defaultAssumptions,
      "2026-12-10",
    )

    // Both earlier and instant positions closed at 10:00:00, leaving only 4 open positions
    assertEquals(4, summary.openPositionsCount)
    // Earlier close updated balance (+100) before 10:00:00 opens
    val instantEval = summary.evaluatedPositions.first { it.position.id == "instant" }
    assertEquals(50100.0, instantEval.balanceAtOpen, 0.01)
    // None of open1..open4 should be flagged as 5th simultaneous
    val open4Eval = summary.evaluatedPositions.first { it.position.id == "o4" }
    assertFalse(open4Eval.flagReasons.any { it.code == FlagReasonCode.FIFTH_SIMULTANEOUS_POSITION })
  }

  // Unit test for Bug 2: 30% daily cap reached on any date keeps status At risk even when viewing another date
  @Test
  fun dailyCapBreachedOnAnyDateKeepsStatusAtRisk() {
    val capBreachTrade = TradePosition(
      id = "cap_day_1",
      direction = TradeDirection.BUY,
      lots = 15.0,
      entryPrice = 2650.0,
      stopLoss = 2640.0,
      openTimeServer = "2026-12-01 09:00:00",
      partialCloses = listOf(PartialClose("pc_cap", 15.0, "2026-12-01 09:10:00", -15000.0)),
    )
    // View a later date with zero activity
    val summary = ChallengeEngine.evaluateDashboard(
      listOf(capBreachTrade),
      defaultSettings,
      defaultAssumptions,
      selectedServerDate = "2026-12-17",
    )
    assertTrue(summary.dailyCapBreachedDates.contains("2026-12-01"))
    assertEquals(ChallengeStatus.AT_RISK_OF_DISQUALIFICATION, summary.status)
  }

  // Unit test for Bug 5: reject BUY stop >= entry and SELL stop <= entry, and store movedStopLoss separately
  @Test
  fun journalStopValidationRejectsInvalidSidesAndStoresMovedStopSeparately() {
    assertNotNull(ChallengeEngine.validatePositionStop(TradeDirection.BUY, 2650.0, 2650.0))
    assertNotNull(ChallengeEngine.validatePositionStop(TradeDirection.BUY, 2650.0, 2652.0))
    assertNull(ChallengeEngine.validatePositionStop(TradeDirection.BUY, 2650.0, 2645.0))

    assertNotNull(ChallengeEngine.validatePositionStop(TradeDirection.SELL, 2650.0, 2650.0))
    assertNotNull(ChallengeEngine.validatePositionStop(TradeDirection.SELL, 2650.0, 2648.0))
    assertNull(ChallengeEngine.validatePositionStop(TradeDirection.SELL, 2650.0, 2655.0))

    val posWithMovedStop = TradePosition(
      id = "moved_sl",
      direction = TradeDirection.BUY,
      lots = 0.25,
      entryPrice = 2650.0,
      stopLoss = 2645.0,
      movedStopLoss = 2654.0, // moved into profit
      openTimeServer = "2026-12-10 10:00:00",
      partialCloses = listOf(PartialClose("pc_m", 0.25, "2026-12-10 10:15:00", 150.0)),
    )
    val summary = ChallengeEngine.evaluateDashboard(listOf(posWithMovedStop), defaultSettings, defaultAssumptions, "2026-12-10")
    val evaluated = summary.evaluatedPositions.first()
    // Risk at open still uses initial stopLoss (5.0 * 100 * 0.25 = $125)
    assertEquals(125.0, evaluated.riskAtOpenDollars ?: 0.0, 0.01)
    assertEquals(2654.0, evaluated.position.movedStopLoss ?: 0.0, 0.01)
    assertFalse(evaluated.isFlagged)
  }

  // Unit test for Bug 6: Calculator warns and flags exceedsTenPctCap when risk > 10% of balance
  @Test
  fun calculatorFlagsRiskExceedingTenPercentOfBalance() {
    val overRiskOut = RiskCalculator.calculate(
      direction = TradeDirection.BUY,
      currentBalance = 50000.0,
      entryPrice = 2650.0,
      stopLossPrice = 2645.0,
      settings = defaultSettings.copy(riskPerTradePct = 12.0),
    )
    assertTrue(overRiskOut.isValid)
    assertTrue(overRiskOut.exceedsTenPctCap)
    assertTrue(overRiskOut.riskPctOfBalance > 10.0)

    val normalOut = RiskCalculator.calculate(
      direction = TradeDirection.BUY,
      currentBalance = 50000.0,
      entryPrice = 2650.0,
      stopLossPrice = 2645.0,
      settings = defaultSettings,
    )
    assertFalse(normalOut.exceedsTenPctCap)
  }

  // Unit test for Bug 7: 20-25% flagged warns only and can still be Qualified; >25% is At risk
  @Test
  fun flaggedBetween20And25WarnsOnlyWhileOver25IsAtRisk() {
    // 6 qualified closed + 2 flagged closed = 8 total -> 25.0% flagged across 4 active days
    val positionsAt25Pct = listOf(
      TradePosition("q1", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-01 10:00:00", partialCloses = listOf(PartialClose("c1", 0.25, "2026-12-01 10:10:00", 100.0))),
      TradePosition("q2", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-02 10:00:00", partialCloses = listOf(PartialClose("c2", 0.25, "2026-12-02 10:10:00", 100.0))),
      TradePosition("q3", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-03 10:00:00", partialCloses = listOf(PartialClose("c3", 0.25, "2026-12-03 10:10:00", 100.0))),
      TradePosition("q4", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-04 10:00:00", partialCloses = listOf(PartialClose("c4", 0.25, "2026-12-04 10:10:00", 100.0))),
      TradePosition("q5", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-04 11:00:00", partialCloses = listOf(PartialClose("c5", 0.25, "2026-12-04 11:10:00", 100.0))),
      TradePosition("q6", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-04 12:00:00", partialCloses = listOf(PartialClose("c6", 0.25, "2026-12-04 12:10:00", 100.0))),
      TradePosition("f1", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-04 13:00:00", partialCloses = listOf(PartialClose("c7", 0.25, "2026-12-04 13:01:00", 50.0))),
      TradePosition("f2", TradeDirection.BUY, 0.25, 2650.0, 2645.0, openTimeServer = "2026-12-04 14:00:00", partialCloses = listOf(PartialClose("c8", 0.25, "2026-12-04 14:01:00", 50.0))),
    )
    val summary25 = ChallengeEngine.evaluateDashboard(positionsAt25Pct, defaultSettings, defaultAssumptions, "2026-12-04")
    assertEquals(25.0, summary25.flaggedPercentage, 0.01)
    assertEquals(ChallengeStatus.QUALIFIED, summary25.status)
    assertNotNull(summary25.approachingDisqualificationWarning)

    // Remove one qualified -> 5 qualified + 2 flagged = 7 total -> 28.57% (> 25%) -> At risk
    val positionsOver25 = positionsAt25Pct.drop(1)
    val summaryOver25 = ChallengeEngine.evaluateDashboard(positionsOver25, defaultSettings, defaultAssumptions, "2026-12-04")
    assertTrue(summaryOver25.flaggedPercentage > 25.0)
    assertEquals(ChallengeStatus.AT_RISK_OF_DISQUALIFICATION, summaryOver25.status)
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

    val hugeLoss = TradePosition(
      id = "huge",
      direction = TradeDirection.BUY,
      lots = 15.0,
      entryPrice = 2650.0,
      stopLoss = 2640.0,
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
    assertEquals(5, summary.qualifiedClosedPositions)
    assertEquals(0, summary.flaggedPositionsCount)
    assertEquals(ChallengeStatus.QUALIFIED, summary.status)
    assertEquals(4, summary.consecutiveLosses)
    assertTrue(summary.personalWarnings.any { it.type == PersonalWarningType.CONSECUTIVE_LOSSES_LIMIT })
  }
}
