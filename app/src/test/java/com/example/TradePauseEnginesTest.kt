package com.example

import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradingRuleEntity
import com.example.domain.engines.AnalyticsEngine
import com.example.domain.engines.MarketCategory
import com.example.domain.engines.PreTradeChecklistInput
import com.example.domain.engines.ReadinessStatus
import com.example.domain.engines.RiskCalculationInput
import com.example.domain.engines.RiskCalculatorEngine
import com.example.domain.engines.RuleEvaluationEngine
import com.example.domain.engines.TiltDetectorEngine
import com.example.domain.engines.TradeDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradePauseEnginesTest {

  private val riskEngine = RiskCalculatorEngine()
  private val analyticsEngine = AnalyticsEngine()
  private val ruleEngine = RuleEvaluationEngine()
  private val tiltEngine = TiltDetectorEngine()

  @Test
  fun riskCalculator_longPosition_computesExactUnitsAndRisk() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          market = MarketCategory.CRYPTO,
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 2.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 115.0,
          feeRatePercent = 0.0,
          slippagePercent = 0.0,
        )
      )
    assertTrue(res.isValid)
    assertEquals(20.0, res.monetaryRisk, 1e-6)
    assertEquals(4.0, res.calculatedPositionUnits, 1e-6) // 20 / (100 - 95)
    assertEquals(60.0, res.potentialGrossProfit, 1e-6) // 4 * (115 - 100)
    assertEquals(3.0, res.riskToRewardRatio ?: 0.0, 1e-6)
  }

  @Test
  fun riskCalculator_shortPosition_handlesProfitAndZeroDistanceError() {
    val validShort =
      riskEngine.calculate(
        RiskCalculationInput(
          market = MarketCategory.FOREX,
          direction = TradeDirection.SHORT,
          accountBalance = 2000.0,
          riskPercentage = 1.0,
          entryPrice = 1.10,
          stopLossPrice = 1.12,
          targetPrice = 1.04,
        )
      )
    assertTrue(validShort.isValid)
    assertEquals(20.0, validShort.monetaryRisk, 1e-6)
    assertEquals(1000.0, validShort.calculatedPositionUnits, 1e-3)
    assertEquals(3.0, validShort.riskToRewardRatio ?: 0.0, 1e-3)

    val zeroDistance =
      riskEngine.calculate(
        RiskCalculationInput(
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 100.0,
          targetPrice = 110.0,
        )
      )
    assertFalse(zeroDistance.isValid)
    assertNotNull(zeroDistance.errorMessage)
  }

  @Test
  fun persianUtils_convertsGregorianToJalaliAndParsesLocalizedDigits() {
    // 2024-03-20 is 1403/01/01 (Nowruz)
    val jalali = PersianUtils.gregorianToJalali(2024, 3, 20)
    assertEquals(1403, jalali.year)
    assertEquals(1, jalali.month)
    assertEquals(1, jalali.day)

    val parsed = PersianUtils.parseLocalizedDouble("۱۲۵٫۵")
    assertEquals(125.5, parsed ?: 0.0, 1e-6)
    assertEquals("۱٬۰۰۰", PersianUtils.formatNumber(1000.0, 0, NumeralStyle.PERSIAN).replace(",", "٬").let {
      PersianUtils.formatDigits("1,000", NumeralStyle.PERSIAN).replace(",", "٬")
    })
  }

  @Test
  fun analyticsEngine_emptyAndRealTradesStats_areDeterministic() {
    val emptyReport = analyticsEngine.computeReport(emptyList(), "کل", 1.0)
    assertEquals(0, emptyReport.totalTrades)
    assertNull(emptyReport.winRatePercent)

    val now = System.currentTimeMillis()
    val sampleTrades =
      listOf(
        makeTrade("t1", net = 100.0, risk = 1.0, balAfter = 1100.0, time = now - 3000),
        makeTrade("t2", net = -50.0, risk = 1.0, balAfter = 1050.0, time = now - 2000, adhered = false),
        makeTrade("t3", net = 150.0, risk = 2.5, balAfter = 1200.0, time = now - 1000),
      )
    val report = analyticsEngine.computeReport(sampleTrades, "کل", 1.5)
    assertEquals(3, report.totalTrades)
    assertEquals(2, report.winningTrades)
    assertEquals(1, report.losingTrades)
    assertEquals(200.0, report.totalNetPnl, 1e-6)
    assertEquals(5.0, report.profitFactor ?: 0.0, 1e-6) // 250 / 50
    assertTrue((report.maxObservedDrawdown ?: 0.0) > 4.0)

    val whatIfCap = analyticsEngine.simulateCapRiskToLimit(sampleTrades, 1.0)
    assertEquals(1, whatIfCap.affectedTradesCount)
    assertEquals(110.0, whatIfCap.hypotheticalNetPnl, 1e-6) // 100 - 50 + (150 * 1.0 / 2.5)
  }

  @Test
  fun ruleAndTiltEngines_detectViolationsAndConsecutiveLosses() {
    val rules =
      listOf(
        TradingRuleEntity("r1", "سقف ریسک", "", "MAX_RISK_PCT", 1.0, "", true, 1, 1, 0L, 0L),
        TradingRuleEntity("r2", "الزام حد ضرر", "", "REQUIRE_STOP_LOSS", null, "", true, 2, 1, 0L, 0L),
      )
    val res =
      ruleEngine.evaluatePreTrade(
        input = PreTradeChecklistInput(hasDefinedStopLoss = false, plannedRiskPercent = 2.5),
        activeRules = rules,
        todayTrades = emptyList(),
        recentClosedTrades = emptyList(),
      )
    assertEquals(ReadinessStatus.RULE_VIOLATION, res.status)
    assertEquals(2, res.violatedRuleNames.size)

    val now = System.currentTimeMillis()
    val lossTrades =
      listOf(
        makeTrade("a", net = -30.0, risk = 1.0, balAfter = null, time = now - 2000),
        makeTrade("b", net = -40.0, risk = 1.0, balAfter = null, time = now - 1000),
      )
    val tilt = tiltEngine.evaluateTilt(lossTrades, maxConsecutiveLossesThreshold = 2, maxDailyTradesThreshold = 5, defaultCooldownMinutes = 30)
    assertTrue(tilt.hasTiltWarning)
    assertTrue(tilt.signals.any { it.title.contains("توالی ضرر") })
  }

  private fun makeTrade(
    id: String,
    net: Double,
    risk: Double,
    balAfter: Double?,
    time: Long,
    adhered: Boolean = true,
  ) =
    TradeEntity(
      id = id,
      market = "رمزارز",
      asset = "BTC",
      symbol = "BTCUSDT",
      direction = "LONG",
      strategy = "Breakout",
      entryPrice = 100.0,
      exitPrice = 110.0,
      stopLoss = 95.0,
      takeProfit = 115.0,
      positionSize = 1.0,
      netResult = net,
      balanceAfter = balAfter,
      riskPercentage = risk,
      entryDate = time,
      emotionalState = "آرام و متمرکز",
      entryRationale = "Test",
      ruleAdherence = adhered,
      isDraft = false,
      createdAt = time,
      updatedAt = time,
    )
}
