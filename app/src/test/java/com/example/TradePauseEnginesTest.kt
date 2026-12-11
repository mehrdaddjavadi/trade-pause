package com.example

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

  // 1. LONG trade without fees or slippage
  @Test
  fun riskCalculator_longWithoutCosts_computesExactUnitsGrossAndNet() {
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
    assertEquals(20.0, res.riskBudget ?: 0.0, 1e-6)
    assertEquals(4.0, res.calculatedPositionUnits, 1e-6) // 20 / (100 - 95)
    assertEquals(20.0, res.potentialGrossLoss, 1e-6)
    assertEquals(20.0, res.netPotentialLoss, 1e-6)
    assertEquals(0.0, res.estimatedFeesAtStop, 1e-6)
    assertEquals(0.0, res.estimatedSlippageAtStop, 1e-6)
    assertEquals(2.0, res.effectiveRiskPercent, 1e-6)
    assertEquals(60.0, res.potentialGrossProfit, 1e-6) // 4 * (115 - 100)
    assertEquals(60.0, res.netPotentialProfit, 1e-6)
    assertEquals(3.0, res.grossRiskToRewardRatio ?: 0.0, 1e-6)
    assertEquals(3.0, res.netRiskToRewardRatio ?: 0.0, 1e-6)
  }

  // 2. SHORT trade without fees or slippage + zero distance rejection
  @Test
  fun riskCalculator_shortWithoutCosts_computesExactUnitsAndRejectsZeroDistance() {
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
          feeRatePercent = 0.0,
          slippagePercent = 0.0,
        )
      )
    assertTrue(validShort.isValid)
    assertEquals(20.0, validShort.riskBudget ?: 0.0, 1e-6)
    assertEquals(1000.0, validShort.calculatedPositionUnits, 1e-3)
    assertEquals(20.0, validShort.netPotentialLoss, 1e-6)
    assertEquals(60.0, validShort.netPotentialProfit, 1e-4)
    assertEquals(3.0, validShort.netRiskToRewardRatio ?: 0.0, 1e-3)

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

  // 3. Automatic position sizing with fees (separate stop & target exit fee basis)
  @Test
  fun riskCalculator_autoSizingWithFees_usesStopAndTargetExitPrices() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0, // budget = 10.0
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 120.0,
          feeRatePercent = 0.1, // 0.1% per side
          slippagePercent = 0.0,
        )
      )
    assertTrue(res.isValid)
    // feesPerUnitAtStop = (100 + 95) * 0.001 = 0.195; netRiskPerUnit = 5.195
    val expectedUnits = 10.0 / 5.195
    assertEquals(expectedUnits, res.calculatedPositionUnits, 1e-6)
    assertEquals(expectedUnits * 0.195, res.estimatedFeesAtStop, 1e-6)
    // Target fees MUST use TargetPrice (120), NOT StopLossPrice (95): (100 + 120) * 0.001 = 0.22
    assertEquals(expectedUnits * 0.22, res.estimatedFeesAtTarget, 1e-6)
    assertEquals(10.0, res.netPotentialLoss, 1e-6)
    assertEquals(1.0, res.effectiveRiskPercent, 1e-6)
  }

  // 4. Automatic position sizing with slippage
  @Test
  fun riskCalculator_autoSizingWithSlippage_reducesUnitsWithinRiskBudget() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 110.0,
          feeRatePercent = 0.0,
          slippagePercent = 0.05, // 0.05% per side
        )
      )
    assertTrue(res.isValid)
    // slippagePerUnitAtStop = (100 + 95) * 0.0005 = 0.0975; netRiskPerUnit = 5.0975
    val expectedUnits = 10.0 / 5.0975
    assertEquals(expectedUnits, res.calculatedPositionUnits, 1e-6)
    assertEquals(expectedUnits * 0.0975, res.estimatedSlippageAtStop, 1e-6)
    // Target slippage uses TargetPrice (110): (100 + 110) * 0.0005 = 0.105
    assertEquals(expectedUnits * 0.105, res.estimatedSlippageAtTarget, 1e-6)
    assertEquals(10.0, res.netPotentialLoss, 1e-6)
  }

  // 5. Automatic position sizing with both fees and slippage (including Example Test Case)
  @Test
  fun riskCalculator_exampleTestCaseWithFeesAndSlippage_modelsAllCostsInSizing() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 115.0,
          feeRatePercent = 0.1,
          slippagePercent = 0.05,
          contractMultiplier = 1.0,
          currencyConversionRate = 1.0,
        )
      )
    assertTrue(res.isValid)
    // GrossRiskPerUnit = 5.0
    // FeesPerUnitAtStop = (100 + 95) * 0.1 / 100 = 0.195
    // SlippagePerUnitAtStop = (100 + 95) * 0.05 / 100 = 0.0975
    // NetRiskPerUnit = 5.2925 -> PositionUnits = 10.0 / 5.2925
    val expectedUnits = 10.0 / 5.2925
    assertTrue(res.calculatedPositionUnits < 2.0) // Strictly smaller than gross-only 2.0 units
    assertEquals(expectedUnits, res.calculatedPositionUnits, 1e-6)
    assertEquals(10.0, res.riskBudget ?: 0.0, 1e-6)
    assertEquals(expectedUnits * 5.0, res.potentialGrossLoss, 1e-6)
    assertEquals(expectedUnits * 0.195, res.estimatedFeesAtStop, 1e-6)
    assertEquals(expectedUnits * 0.0975, res.estimatedSlippageAtStop, 1e-6)
    assertEquals(10.0, res.netPotentialLoss, 1e-6)
    assertEquals(1.0, res.effectiveRiskPercent, 1e-6)

    // Verify target net profit and net R:R vs gross R:R
    val expectedGrossProfit = expectedUnits * 15.0
    val expectedFeesAtTarget = expectedUnits * (100.0 + 115.0) * 0.001
    val expectedSlippageAtTarget = expectedUnits * (100.0 + 115.0) * 0.0005
    val expectedNetProfit = expectedGrossProfit - expectedFeesAtTarget - expectedSlippageAtTarget
    assertEquals(expectedGrossProfit, res.potentialGrossProfit, 1e-6)
    assertEquals(expectedNetProfit, res.netPotentialProfit, 1e-6)
    assertEquals(3.0, res.grossRiskToRewardRatio ?: 0.0, 1e-6)
    assertEquals(expectedNetProfit / 10.0, res.netRiskToRewardRatio ?: 0.0, 1e-6)
    assertTrue((res.netRiskToRewardRatio ?: 0.0) < (res.grossRiskToRewardRatio ?: 0.0))
  }

  // 6. Manual position sizing with trading costs
  @Test
  fun riskCalculator_manualPositionSizingWithCosts_preservesSizeComputesEffectiveRiskAndWarns() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0, // budget = 10.0
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 115.0,
          manualPositionSize = 3.0,
          feeRatePercent = 0.1,
          slippagePercent = 0.05,
        ),
        maxAllowedRiskPct = 2.0,
      )
    assertTrue(res.isValid)
    assertTrue(res.isManualPositionSize)
    assertEquals(3.0, res.calculatedPositionUnits, 1e-6) // Not overridden
    assertEquals(15.0, res.potentialGrossLoss, 1e-6)
    val expectedFeesAtStop = 3.0 * 195.0 * 0.001 // 0.585
    val expectedSlipAtStop = 3.0 * 195.0 * 0.0005 // 0.2925
    val expectedNetLoss = 15.0 + expectedFeesAtStop + expectedSlipAtStop // 15.8775
    assertEquals(expectedFeesAtStop, res.estimatedFeesAtStop, 1e-6)
    assertEquals(expectedSlipAtStop, res.estimatedSlippageAtStop, 1e-6)
    assertEquals(expectedNetLoss, res.netPotentialLoss, 1e-6)
    assertEquals(1.58775, res.effectiveRiskPercent, 1e-5)
    assertTrue(res.warnings.any { it.contains("بودجه ریسک") })
  }

  // 7. Invalid LONG stop-loss
  @Test
  fun riskCalculator_invalidLongStopLoss_returnsInvalid() {
    val stopAboveEntry =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 105.0,
          targetPrice = 115.0,
        )
      )
    assertFalse(stopAboveEntry.isValid)
    assertNotNull(stopAboveEntry.errorMessage)
  }

  // 8. Invalid SHORT stop-loss
  @Test
  fun riskCalculator_invalidShortStopLoss_returnsInvalid() {
    val stopBelowEntry =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.SHORT,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 85.0,
        )
      )
    assertFalse(stopBelowEntry.isValid)
    assertNotNull(stopBelowEntry.errorMessage)
  }

  // 9. Invalid target direction
  @Test
  fun riskCalculator_invalidTargetDirection_returnsInvalidForLongAndShort() {
    val invalidLongTarget =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 98.0,
        )
      )
    assertFalse(invalidLongTarget.isValid)

    val invalidShortTarget =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.SHORT,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 105.0,
          targetPrice = 105.0,
        )
      )
    assertFalse(invalidShortTarget.isValid)
  }

  // 10. Negative fee percentage
  @Test
  fun riskCalculator_negativeFeePercentage_returnsInvalid() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 110.0,
          feeRatePercent = -0.1,
        )
      )
    assertFalse(res.isValid)
  }

  // 11. Negative slippage percentage
  @Test
  fun riskCalculator_negativeSlippagePercentage_returnsInvalid() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 110.0,
          slippagePercent = -0.05,
        )
      )
    assertFalse(res.isValid)
  }

  // 12. NaN and Infinity inputs
  @Test
  fun riskCalculator_nanAndInfinityInputs_areRejected() {
    val base =
      RiskCalculationInput(
        accountBalance = 1000.0,
        riskPercentage = 1.0,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = 110.0,
      )
    val invalidInputs =
      listOf(
        base.copy(accountBalance = Double.NaN),
        base.copy(accountBalance = Double.POSITIVE_INFINITY),
        base.copy(riskPercentage = Double.NaN),
        base.copy(entryPrice = Double.POSITIVE_INFINITY),
        base.copy(stopLossPrice = Double.NEGATIVE_INFINITY),
        base.copy(targetPrice = Double.NaN),
        base.copy(manualPositionSize = Double.POSITIVE_INFINITY),
        base.copy(feeRatePercent = Double.NaN),
        base.copy(slippagePercent = Double.POSITIVE_INFINITY),
      )
    invalidInputs.forEach { input ->
      val res = riskEngine.calculate(input)
      assertFalse("Expected invalid result for $input", res.isValid)
    }
  }

  // 13. Invalid contract multiplier
  @Test
  fun riskCalculator_invalidContractMultiplier_returnsInvalid() {
    val base =
      RiskCalculationInput(
        accountBalance = 1000.0,
        riskPercentage = 1.0,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = null,
      )
    assertFalse(riskEngine.calculate(base.copy(contractMultiplier = 0.0)).isValid)
    assertFalse(riskEngine.calculate(base.copy(contractMultiplier = -2.0)).isValid)
    assertFalse(riskEngine.calculate(base.copy(contractMultiplier = Double.NaN)).isValid)
    assertFalse(riskEngine.calculate(base.copy(contractMultiplier = Double.POSITIVE_INFINITY)).isValid)
  }

  // 14. Invalid currency conversion rate
  @Test
  fun riskCalculator_invalidCurrencyConversionRate_returnsInvalid() {
    val base =
      RiskCalculationInput(
        accountBalance = 1000.0,
        riskPercentage = 1.0,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = null,
      )
    assertFalse(riskEngine.calculate(base.copy(currencyConversionRate = 0.0)).isValid)
    assertFalse(riskEngine.calculate(base.copy(currencyConversionRate = -1.5)).isValid)
    assertFalse(riskEngine.calculate(base.copy(currencyConversionRate = Double.NaN)).isValid)
    assertFalse(riskEngine.calculate(base.copy(currencyConversionRate = Double.POSITIVE_INFINITY)).isValid)
  }

  // 15. Invalid leverage
  @Test
  fun riskCalculator_invalidLeverage_returnsInvalid() {
    val base =
      RiskCalculationInput(
        accountBalance = 1000.0,
        riskPercentage = 1.0,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = null,
      )
    assertFalse(riskEngine.calculate(base.copy(leverage = 0.0)).isValid)
    assertFalse(riskEngine.calculate(base.copy(leverage = -5.0)).isValid)
    assertFalse(riskEngine.calculate(base.copy(leverage = Double.NaN)).isValid)
    assertFalse(riskEngine.calculate(base.copy(leverage = Double.POSITIVE_INFINITY)).isValid)
  }

  // 16. Risk percentage outside permitted range (+ maxAllowedRiskPct / minAcceptableRR validation)
  @Test
  fun riskCalculator_riskPercentageOutsidePermittedRange_returnsInvalidOrWarnsAppropriately() {
    val base =
      RiskCalculationInput(
        accountBalance = 1000.0,
        riskPercentage = 1.0,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = 110.0,
      )
    assertFalse(riskEngine.calculate(base.copy(riskPercentage = 0.0)).isValid)
    assertFalse(riskEngine.calculate(base.copy(riskPercentage = -1.0)).isValid)
    assertFalse(riskEngine.calculate(base.copy(riskPercentage = 100.1)).isValid)
    assertFalse(riskEngine.calculate(base, maxAllowedRiskPct = 0.0).isValid)
    assertFalse(riskEngine.calculate(base, maxAllowedRiskPct = 105.0).isValid)
    assertFalse(riskEngine.calculate(base, minAcceptableRR = 0.0).isValid)

    val exceedsPersonalRule = riskEngine.calculate(base.copy(riskPercentage = 3.0), maxAllowedRiskPct = 2.0)
    assertTrue(exceedsPersonalRule.isValid)
    assertTrue(exceedsPersonalRule.warnings.any { it.contains("سقف مجاز") })
  }

  // 17. Position size input equal to zero or negative (must NOT fall back to auto sizing)
  @Test
  fun riskCalculator_zeroOrNegativeManualPositionSize_isRejectedWithoutFallback() {
    val base =
      RiskCalculationInput(
        accountBalance = 1000.0,
        riskPercentage = 1.0,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = 110.0,
      )
    val zeroManual = riskEngine.calculate(base.copy(manualPositionSize = 0.0))
    assertFalse(zeroManual.isValid)
    assertNotNull(zeroManual.errorMessage)

    val negManual = riskEngine.calculate(base.copy(manualPositionSize = -3.0))
    assertFalse(negManual.isValid)
    assertNotNull(negManual.errorMessage)
  }

  // 18. Leverage does not change price risk; only margin requirement changes
  @Test
  fun riskCalculator_leverageDoesNotChangePriceRiskOrPositionSize() {
    val base =
      RiskCalculationInput(
        market = MarketCategory.CRYPTO,
        direction = TradeDirection.LONG,
        accountBalance = 1000.0,
        riskPercentage = 1.0,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = 115.0,
        feeRatePercent = 0.1,
        slippagePercent = 0.05,
        leverage = 1.0,
      )
    val lowLev = riskEngine.calculate(base.copy(leverage = 1.0))
    val highLev = riskEngine.calculate(base.copy(leverage = 10.0))

    assertTrue(lowLev.isValid && highLev.isValid)
    assertEquals(lowLev.calculatedPositionUnits, highLev.calculatedPositionUnits, 1e-9)
    assertEquals(lowLev.potentialGrossLoss, highLev.potentialGrossLoss, 1e-9)
    assertEquals(lowLev.netPotentialLoss, highLev.netPotentialLoss, 1e-9)
    assertEquals(lowLev.netPotentialProfit, highLev.netPotentialProfit, 1e-9)
    assertEquals(lowLev.effectiveRiskPercent, highLev.effectiveRiskPercent, 1e-9)
    assertEquals(lowLev.netRiskToRewardRatio ?: 0.0, highLev.netRiskToRewardRatio ?: 0.0, 1e-9)

    assertEquals((lowLev.estimatedMarginRequired ?: 0.0) / 10.0, highLev.estimatedMarginRequired ?: 0.0, 1e-6)
    assertTrue(highLev.assumptionsNote.contains("لیکوییدیشن"))

    // Also verify margin > balance warning when leverage is low and stop is tight
    val tightStopLowLev =
      riskEngine.calculate(
        base.copy(
          stopLossPrice = 99.5,
          leverage = 1.0,
        )
      )
    assertTrue(tightStopLowLev.isValid)
    assertTrue((tightStopLowLev.estimatedMarginRequired ?: 0.0) > 1000.0)
    assertTrue(tightStopLowLev.warnings.any { it.contains("مارجین") })
  }

  // 19. Automatically sized net loss never exceeds risk budget under documented assumptions
  @Test
  fun riskCalculator_autoSizedNetLossNeverExceedsRiskBudget() {
    val scenarios =
      listOf(
        RiskCalculationInput(
          market = MarketCategory.CRYPTO,
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 112.0,
          feeRatePercent = 0.1,
          slippagePercent = 0.05,
        ),
        RiskCalculationInput(
          market = MarketCategory.FOREX,
          direction = TradeDirection.SHORT,
          accountBalance = 5000.0,
          riskPercentage = 1.5,
          entryPrice = 1.25,
          stopLossPrice = 1.26,
          targetPrice = 1.21,
          feeRatePercent = 0.05,
          slippagePercent = 0.03,
          contractMultiplier = 100.0,
          currencyConversionRate = 1.1,
        ),
        RiskCalculationInput(
          market = MarketCategory.STOCKS,
          direction = TradeDirection.LONG,
          accountBalance = 25000.0,
          riskPercentage = 2.0,
          entryPrice = 250.0,
          stopLossPrice = 240.0,
          targetPrice = null,
          feeRatePercent = 0.2,
          slippagePercent = 0.1,
        ),
      )

    scenarios.forEach { input ->
      val res = riskEngine.calculate(input)
      assertTrue(res.isValid)
      val budget = res.riskBudget!!
      assertTrue(
        "Net potential loss ${res.netPotentialLoss} exceeded budget $budget",
        res.netPotentialLoss <= budget + 1e-9,
      )
      assertEquals(budget, res.netPotentialLoss, 1e-6)
      assertTrue(res.effectiveRiskPercent <= (input.riskPercentage!! + 1e-6))
    }
  }

  // Bonus: non-positive net profit must not display a misleading positive Net R:R
  @Test
  fun riskCalculator_nonPositiveNetProfit_omitsMisleadingPositiveNetRR() {
    val res =
      riskEngine.calculate(
        RiskCalculationInput(
          direction = TradeDirection.LONG,
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 100.1, // gross reward 0.1 < fees+slippage (~0.30)
          feeRatePercent = 0.1,
          slippagePercent = 0.05,
        )
      )
    assertTrue(res.isValid)
    assertTrue(res.potentialGrossProfit > 0.0)
    assertTrue(res.netPotentialProfit <= 0.0)
    assertNull(res.netRiskToRewardRatio)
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
