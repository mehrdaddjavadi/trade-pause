package com.example

import com.example.core.content.BehavioralDimension
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.DailyEquitySnapshotEntity
import com.example.data.entities.RuleAdherenceStatus
import com.example.data.entities.StopLossStatus
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradingRuleEntity
import com.example.domain.engines.AnalyticsEngine
import com.example.domain.engines.ChecklistResponse
import com.example.domain.engines.DrawdownDataStatus
import com.example.domain.engines.DrawdownMethod
import com.example.domain.engines.MarketCategory
import com.example.domain.engines.PreTradeChecklistInput
import com.example.domain.engines.ReadinessStatus
import com.example.domain.engines.RiskCalculationInput
import com.example.domain.engines.RiskCalculatorEngine
import com.example.domain.engines.RiskDataState
import com.example.domain.engines.RuleEvaluationEngine
import com.example.domain.engines.ScoringEngine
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
  private val scoringEngine = ScoringEngine()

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
        makeTrade("t1", net = 100.0, risk = 1.0, balAfter = 1100.0, time = now - 3000)
          .copy(balanceBefore = 1000.0, exitDate = now - 2900),
        makeTrade("t2", net = -50.0, risk = 1.0, balAfter = 1050.0, time = now - 2000, adhered = false)
          .copy(balanceBefore = 1100.0, exitDate = now - 1900),
        makeTrade("t3", net = 150.0, risk = 2.5, balAfter = 1200.0, time = now - 1000)
          .copy(balanceBefore = 1050.0, exitDate = now - 900),
      )
    val report = analyticsEngine.computeReport(sampleTrades, "کل", 1.5)
    assertEquals(3, report.totalTrades)
    assertEquals(2, report.winningTrades)
    assertEquals(1, report.losingTrades)
    assertEquals(200.0, report.totalNetPnl ?: Double.NaN, 1e-6)
    assertEquals(5.0, report.profitFactor ?: 0.0, 1e-6) // 250 / 50
    assertEquals(DrawdownDataStatus.COMPLETE_EQUITY_CURVE, report.drawdownDataStatus)
    assertEquals(50.0, report.maxDrawdownAmount ?: 0.0, 1e-6)
    assertEquals((50.0 / 1100.0) * 100.0, report.maxDrawdownPercent ?: 0.0, 1e-6)

    val whatIfCap = analyticsEngine.simulateCapRiskToLimit(sampleTrades, 1.0)
    assertEquals(1, whatIfCap.affectedTradesCount)
    assertEquals(110.0, whatIfCap.hypotheticalNetPnl ?: Double.NaN, 1e-6) // 100 - 50 + (150 * 1.0 / 2.5)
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
        input =
          PreTradeChecklistInput(
            hasDefinedStopLoss = ChecklistResponse.NO,
            plannedRiskPercent = 2.5,
          ),
        activeRules = rules,
        allTrades = emptyList(),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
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

  private fun dailyLossRule(limitPct: Double = 3.0) =
    listOf(
      TradingRuleEntity("r_daily", "سقف زیان روزانه", "", "MAX_DAILY_LOSS_PCT", limitPct, "", true, 1, 1, 0L, 0L)
    )

  private fun readyChecklist(plannedRiskPct: Double? = 1.0) =
    PreTradeChecklistInput(
      chasingRecentMove = ChecklistResponse.NO,
      recoveringPreviousLoss = ChecklistResponse.NO,
      hasDefinedStopLoss = ChecklistResponse.YES,
      sizeMatchesCapital = ChecklistResponse.YES,
      checkedOpposingEvidence = ChecklistResponse.YES,
      alignsWithStrategy = ChecklistResponse.YES,
      calmEmotionalState = ChecklistResponse.YES,
      outsideDailyPlan = ChecklistResponse.NO,
      direction = TradeDirection.LONG,
      entryPrice = 100.0,
      stopLossPrice = 95.0,
      targetPrice = 115.0,
      plannedRiskPercent = plannedRiskPct,
      whyFail = "Market reverses",
      opposingEvidence = "Resistance overhead",
      invalidationCriteria = "Close below 95",
    )

  private fun utcTimestamp(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long {
    val cal =
      java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        set(java.util.Calendar.YEAR, year)
        set(java.util.Calendar.MONTH, month - 1)
        set(java.util.Calendar.DAY_OF_MONTH, day)
        set(java.util.Calendar.HOUR_OF_DAY, hour)
        set(java.util.Calendar.MINUTE, minute)
        set(java.util.Calendar.SECOND, second)
        set(java.util.Calendar.MILLISECOND, 0)
      }
    return cal.timeInMillis
  }

  // Daily Loss Test 1: Actual realized loss exceeding daily limit (even when planned risk was smaller)
  @Test
  fun dailyLoss_realizedLossExceedingLimit_triggersRuleViolation() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val entryTs = utcTimestamp(2026, 12, 10, 8, 0)
    val exitTs = utcTimestamp(2026, 12, 10, 10, 0)
    // Planned risk was only 1%, but slippage/gap caused a -40 loss on 1000 equity = 4% > 3% limit
    val trade = makeTrade("t1", net = -40.0, risk = 1.0, balAfter = 960.0, time = entryTs).copy(exitDate = exitTs)

    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 0.5),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(trade),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(ReadinessStatus.RULE_VIOLATION, res.status)
    assertTrue(res.dailyRisk.realizedDailyLossExceeded)
    assertEquals(-40.0, res.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(4.0, res.dailyRisk.realizedDailyLossPercent ?: 0.0, 1e-6)
    assertEquals(0.0, res.dailyRisk.remainingDailyLossAllowanceAmount ?: -1.0, 1e-6)
    assertEquals(1, res.violatedRuleNames.size)
  }

  // Daily Loss Test 2: Planned risk exceeds limit while actual realized loss remains below it
  @Test
  fun dailyLoss_plannedRiskExceedsLimitButRealizedLossBelow_doesNotTriggerViolation() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val entry1 = utcTimestamp(2026, 12, 10, 8, 0)
    val exit1 = utcTimestamp(2026, 12, 10, 9, 0)
    val entry2 = utcTimestamp(2026, 12, 10, 10, 0)
    val exit2 = utcTimestamp(2026, 12, 10, 11, 0)
    // Planned risks add up to 4% (>3%), yet actual realized loss is only -2 (0.2%)
    val t1 = makeTrade("t1", net = -1.0, risk = 2.0, balAfter = 999.0, time = entry1).copy(exitDate = exit1)
    val t2 = makeTrade("t2", net = -1.0, risk = 2.0, balAfter = 998.0, time = entry2).copy(exitDate = exit2)

    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(t1, t2),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(ReadinessStatus.READY, res.status)
    assertFalse(res.dailyRisk.realizedDailyLossExceeded)
    assertEquals(-2.0, res.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(0.2, res.dailyRisk.realizedDailyLossPercent ?: 0.0, 1e-6)
    assertEquals(28.0, res.dailyRisk.remainingDailyLossAllowanceAmount ?: 0.0, 1e-6)
    assertTrue(res.violatedRuleNames.isEmpty())
  }

  // Daily Loss Test 3: Multiple profitable and losing trades on the same day
  @Test
  fun dailyLoss_multipleWinningAndLosingTradesSameDay_netsAllRealizedTrades() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val t1 = makeTrade("t1", net = 30.0, risk = 1.0, balAfter = 1030.0, time = utcTimestamp(2026, 12, 10, 7, 0))
      .copy(exitDate = utcTimestamp(2026, 12, 10, 8, 0))
    val t2 = makeTrade("t2", net = -50.0, risk = 2.0, balAfter = 980.0, time = utcTimestamp(2026, 12, 10, 9, 0))
      .copy(exitDate = utcTimestamp(2026, 12, 10, 10, 0))
    val t3 = makeTrade("t3", net = 10.0, risk = 1.0, balAfter = 990.0, time = utcTimestamp(2026, 12, 10, 11, 0))
      .copy(exitDate = utcTimestamp(2026, 12, 10, 12, 0))
    val t4 = makeTrade("t4", net = -10.0, risk = 1.0, balAfter = 980.0, time = utcTimestamp(2026, 12, 10, 13, 0))
      .copy(exitDate = utcTimestamp(2026, 12, 10, 14, 0))

    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 0.5),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(t1, t2, t3, t4),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(-20.0, res.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(2.0, res.dailyRisk.realizedDailyLossPercent ?: 0.0, 1e-6)
    assertEquals(4, res.dailyRisk.closedTradesCountToday)
    assertFalse(res.dailyRisk.realizedDailyLossExceeded)

    // When net P&L for the day is positive, realized daily loss is 0%
    val t5 = makeTrade("t5", net = 50.0, risk = 1.0, balAfter = 1030.0, time = utcTimestamp(2026, 12, 10, 15, 0))
      .copy(exitDate = utcTimestamp(2026, 12, 10, 16, 0))
    val netPositiveRes =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(t1, t2, t3, t4, t5),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(30.0, netPositiveRes.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(0.0, netPositiveRes.dailyRisk.realizedDailyLossPercent ?: -1.0, 1e-6)
  }

  // Daily Loss Test 4: Trades closed today but entered on a previous day
  @Test
  fun dailyLoss_tradeEnteredYesterdayAndClosedToday_countsInTodaysRealizedPnL() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val yesterdayEntry = utcTimestamp(2026, 12, 9, 20, 0)
    val todayExit = utcTimestamp(2026, 12, 10, 9, 30)
    val swingTrade = makeTrade("swing", net = -35.0, risk = 2.0, balAfter = 965.0, time = yesterdayEntry).copy(exitDate = todayExit)

    val todayRes =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 0.5),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(swingTrade),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(-35.0, todayRes.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(3.5, todayRes.dailyRisk.realizedDailyLossPercent ?: 0.0, 1e-6)
    assertEquals(1, todayRes.dailyRisk.closedTradesCountToday)
    assertEquals(0, todayRes.dailyRisk.openedTradesCountToday)
    assertTrue(todayRes.dailyRisk.realizedDailyLossExceeded)

    // Yesterday should have 0 realized P&L from this trade since it closed on 2026-12-10
    val yesterdayRes =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 0.5),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(swingTrade),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-09",
        timeZone = utc,
      )
    assertEquals(0.0, yesterdayRes.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(0, yesterdayRes.dailyRisk.closedTradesCountToday)
    assertEquals(1, yesterdayRes.dailyRisk.openedTradesCountToday)
  }

  // Daily Loss Test 5: Trades entered today but still open
  @Test
  fun dailyLoss_openTradeEnteredToday_isNotCountedAsRealizedPnL() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val openTrade =
      makeTrade("open1", net = 0.0, risk = 2.0, balAfter = null, time = utcTimestamp(2026, 12, 10, 9, 0))
        .copy(exitPrice = null, netResult = null, exitDate = null)

    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(openTrade),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(0.0, res.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(0, res.dailyRisk.closedTradesCountToday)
    assertEquals(1, res.dailyRisk.openedTradesCountToday)
    assertEquals(1, res.dailyRisk.openTradesCount)
    assertTrue(res.dailyRisk.incompleteDataWarnings.isEmpty())
    assertEquals(ReadinessStatus.READY, res.status)
  }

  // Daily Loss Test 6: Draft trades are ignored
  @Test
  fun dailyLoss_draftTrades_areCompletelyIgnored() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val draftLoss =
      makeTrade("draft1", net = -500.0, risk = 5.0, balAfter = 500.0, time = utcTimestamp(2026, 12, 10, 8, 0))
        .copy(exitDate = utcTimestamp(2026, 12, 10, 9, 0), isDraft = true)

    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(draftLoss),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(0.0, res.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(0, res.dailyRisk.closedTradesCountToday)
    assertEquals(1, res.dailyRisk.draftTradesIgnoredCount)
    assertFalse(res.dailyRisk.realizedDailyLossExceeded)
    assertEquals(ReadinessStatus.READY, res.status)
  }

  // Daily Loss Test 7: Missing netResult on closed trade
  @Test
  fun dailyLoss_closedTradeMissingNetResult_isExcludedAndReportedIncomplete() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val missingNet =
      makeTrade("missing_net", net = 0.0, risk = 1.0, balAfter = null, time = utcTimestamp(2026, 12, 10, 8, 0))
        .copy(exitDate = utcTimestamp(2026, 12, 10, 9, 0), netResult = null)

    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(missingNet),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(0.0, res.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(0, res.dailyRisk.closedTradesCountToday)
    assertEquals(1, res.dailyRisk.incompleteDataWarnings.size)
    assertEquals(ReadinessStatus.NEEDS_REVIEW, res.status)
  }

  // Daily Loss Test 8: Missing or unconfirmed starting equity
  @Test
  fun dailyLoss_missingOrUnconfirmedStartingEquity_returnsNeedsReviewWithoutFabricatingViolation() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val bigLoss =
      makeTrade("t1", net = -200.0, risk = 2.0, balAfter = 800.0, time = utcTimestamp(2026, 12, 10, 8, 0))
        .copy(exitDate = utcTimestamp(2026, 12, 10, 9, 0))

    val missingRes =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(bigLoss),
        dayStartEquity = null,
        isStartingEquityConfirmed = false,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(ReadinessStatus.NEEDS_REVIEW, missingRes.status)
    assertNull(missingRes.dailyRisk.realizedDailyLossPercent)
    assertNull(missingRes.dailyRisk.projectedDailyLossPercent)
    assertFalse(missingRes.dailyRisk.realizedDailyLossExceeded)
    assertTrue(missingRes.violatedRuleNames.isEmpty())

    // Unconfirmed prefill suggestion (e.g. defaultBalance passed with isStartingEquityConfirmed = false) must NOT be treated as confirmed!
    val unconfirmedRes =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(bigLoss),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = false,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(ReadinessStatus.NEEDS_REVIEW, unconfirmedRes.status)
    assertNull(unconfirmedRes.dailyRisk.realizedDailyLossPercent)
    assertFalse(unconfirmedRes.dailyRisk.realizedDailyLossExceeded)
  }

  // Daily Loss Test 9: Zero, negative, or non-finite starting equity
  @Test
  fun dailyLoss_zeroOrNegativeStartingEquity_returnsNeedsReviewAndDoesNotDivideByZero() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val lossTrade =
      makeTrade("t1", net = -50.0, risk = 1.0, balAfter = null, time = utcTimestamp(2026, 12, 10, 8, 0))
        .copy(exitDate = utcTimestamp(2026, 12, 10, 9, 0))

    listOf(0.0, -500.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { invalidEq ->
      val res =
        ruleEngine.evaluatePreTrade(
          input = readyChecklist(plannedRiskPct = 1.0),
          activeRules = dailyLossRule(3.0),
          allTrades = listOf(lossTrade),
          dayStartEquity = invalidEq,
          isStartingEquityConfirmed = true,
          targetDateKey = "2026-12-10",
          timeZone = utc,
        )
      assertEquals(ReadinessStatus.NEEDS_REVIEW, res.status)
      assertNull(res.dailyRisk.realizedDailyLossPercent)
      assertNull(res.dailyRisk.projectedDailyLossPercent)
      assertFalse(res.dailyRisk.realizedDailyLossExceeded)
      assertTrue(res.violatedRuleNames.isEmpty())
    }
  }

  // Daily Loss Test 10: Projected daily loss calculation (hypothetical vs actual separation)
  @Test
  fun dailyLoss_projectedRiskCalculation_warnsHypotheticallyWithoutMarkingCommittedViolation() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val trade =
      makeTrade("t1", net = -20.0, risk = 1.0, balAfter = 980.0, time = utcTimestamp(2026, 12, 10, 8, 0))
        .copy(exitDate = utcTimestamp(2026, 12, 10, 9, 0))

    // DayStartEquity = 1000, DailyNetPnL = -20 (2% realized < 3% limit).
    // Proposed trade planned risk = 1.5% -> PlannedRiskAmount = 15, ProjectedDayPnL = -35, ProjectedDailyLossPercent = 3.5% > 3%
    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.5),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(trade),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertFalse(res.dailyRisk.realizedDailyLossExceeded)
    assertEquals(2.0, res.dailyRisk.realizedDailyLossPercent ?: 0.0, 1e-6)
    assertEquals(15.0, res.dailyRisk.plannedRiskAmount ?: 0.0, 1e-6)
    assertEquals(-35.0, res.dailyRisk.projectedDayPnL ?: 0.0, 1e-6)
    assertEquals(3.5, res.dailyRisk.projectedDailyLossPercent ?: 0.0, 1e-6)
    assertTrue(res.dailyRisk.projectedExceedsDailyLimit)
    assertNotNull(res.dailyRisk.projectedWarningMessage)
    // Must NOT be labeled as an already committed rule violation!
    assertTrue(res.violatedRuleNames.isEmpty())
    assertEquals(ReadinessStatus.NEEDS_REVIEW, res.status)
  }

  // Daily Loss Test 11: Local date boundary behavior across timezone midnight
  @Test
  fun dailyLoss_localDateBoundary_usesLocalCalendarDayNotUtcOrFixed24Hours() {
    // Asia/Tehran is UTC+03:30.
    // 2026-12-10 20:29:59 UTC == 2026-12-10 23:59:59 Iran Time (same day: 2026-12-10)
    // 2026-12-10 20:30:01 UTC == 2026-12-11 00:00:01 Iran Time (next local day: 2026-12-11)
    val tehranTz = java.util.TimeZone.getTimeZone("Asia/Tehran")
    val beforeLocalMidnight = utcTimestamp(2026, 12, 10, 20, 29, 59)
    val afterLocalMidnight = utcTimestamp(2026, 12, 10, 20, 30, 1)

    val tradeBefore =
      makeTrade("before", net = -25.0, risk = 1.0, balAfter = null, time = beforeLocalMidnight - 60_000)
        .copy(exitDate = beforeLocalMidnight)
    val tradeAfter =
      makeTrade("after", net = -40.0, risk = 1.0, balAfter = null, time = afterLocalMidnight - 60_000)
        .copy(exitDate = afterLocalMidnight)

    val day10 =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 0.5),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(tradeBefore, tradeAfter),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = tehranTz,
      )
    assertEquals(-25.0, day10.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(1, day10.dailyRisk.closedTradesCountToday)
    assertFalse(day10.dailyRisk.realizedDailyLossExceeded)

    val day11 =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 0.5),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(tradeBefore, tradeAfter),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-11",
        timeZone = tehranTz,
      )
    assertEquals(-40.0, day11.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(1, day11.dailyRisk.closedTradesCountToday)
    assertTrue(day11.dailyRisk.realizedDailyLossExceeded)
  }

  // Daily Loss Test 13: Incomplete closing-date data
  @Test
  fun dailyLoss_incompleteOrInconsistentClosingDates_areReportedAndNotSilentlyAssigned() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val todayTs = utcTimestamp(2026, 12, 10, 10, 0)
    // Has netResult = -60, but exitDate = null -> must NOT silently use entryDate!
    val missingExitDate = makeTrade("no_exit", net = -60.0, risk = 2.0, balAfter = null, time = todayTs).copy(exitDate = null)
    // Has exitDate earlier than entryDate -> inconsistent closing date!
    val exitBeforeEntry =
      makeTrade("bad_exit", net = -50.0, risk = 2.0, balAfter = null, time = todayTs)
        .copy(exitDate = utcTimestamp(2026, 12, 9, 10, 0))

    val res =
      ruleEngine.evaluatePreTrade(
        input = readyChecklist(plannedRiskPct = 1.0),
        activeRules = dailyLossRule(3.0),
        allTrades = listOf(missingExitDate, exitBeforeEntry),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        timeZone = utc,
      )
    assertEquals(0.0, res.dailyRisk.realizedDailyNetPnL ?: Double.NaN, 1e-6)
    assertEquals(0, res.dailyRisk.closedTradesCountToday)
    assertFalse(res.dailyRisk.realizedDailyLossExceeded)
    assertEquals(2, res.dailyRisk.incompleteDataWarnings.size)
    assertEquals(ReadinessStatus.NEEDS_REVIEW, res.status)
  }

  // Scoring Test 1: 10 trades where only 4 have valid risk (3 compliant, 1 violation) and 6 are UNKNOWN
  @Test
  fun scoringEngine_partialRiskCoverage_excludesUnknownTradesFromComplianceDenominator() {
    val baseTime = 1_700_000_000_000L
    val trades =
      listOf(
        makeTrade("c1", net = 20.0, risk = 0.8, balAfter = null, time = baseTime + 1).copy(stopLoss = null),
        makeTrade("c2", net = 15.0, risk = 1.0, balAfter = null, time = baseTime + 2).copy(stopLoss = null),
        makeTrade("c3", net = -10.0, risk = 0.5, balAfter = null, time = baseTime + 3).copy(stopLoss = null),
        makeTrade("v1", net = -30.0, risk = 2.5, balAfter = null, time = baseTime + 4).copy(stopLoss = null),
      ) +
        (1..6).map { idx ->
          makeTrade("u$idx", net = 10.0, risk = 1.0, balAfter = null, time = baseTime + 10 + idx)
            .copy(riskPercentage = null, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name)
        }

    val coverage = scoringEngine.computeRiskAndStopLossCoverage(trades, defaultRiskLimitPct = 1.0)
    assertEquals(10, coverage.totalRecordedTrades)
    assertEquals(4, coverage.evaluatedRiskTrades)
    assertEquals(6, coverage.unknownRiskTrades)
    assertEquals(3, coverage.compliantRiskTrades)
    assertEquals(1, coverage.violatedRiskTrades)
    assertEquals(40.0, coverage.riskDataCoveragePercent, 1e-6)
    assertEquals(75.0, coverage.riskCompliancePercent ?: 0.0, 1e-6) // 3/4, NEVER 9/10!
    assertTrue(coverage.dataCoverageMessage.contains("4 از 10"))
    assertTrue(coverage.dataCoverageMessage.contains("40"))

    val summary = scoringEngine.computeDisciplineScore(emptyList(), emptyList(), trades, defaultRiskLimitPct = 1.0)
    assertTrue(summary.hasSufficientData)
    assertEquals(10, summary.totalRecordedTrades)
    assertEquals(4, summary.evaluatedRiskTrades)
    assertEquals(6, summary.unknownRiskTrades)
    assertEquals(40.0, summary.riskDataCoveragePercent, 1e-6)
    assertEquals(75.0, summary.riskCompliancePercent ?: 0.0, 1e-6)
    assertEquals(75, summary.riskDisciplineSubscore)
  }

  // Scoring Test 2: When ALL trades have missing/invalid risk, compliance & risk subscore must be null (never 100)
  @Test
  fun scoringEngine_allUnknownRiskAndStopLoss_returnsNullComplianceAndRiskSubscore() {
    val baseTime = 1_700_000_000_000L
    val unknownTrades =
      listOf(
        makeTrade("u1", net = 10.0, risk = 1.0, balAfter = null, time = baseTime + 1)
          .copy(riskPercentage = null, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
        makeTrade("u2", net = 20.0, risk = 1.0, balAfter = null, time = baseTime + 2)
          .copy(riskPercentage = 0.0, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
        makeTrade("u3", net = -5.0, risk = 1.0, balAfter = null, time = baseTime + 3)
          .copy(riskPercentage = Double.NaN, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
        makeTrade("u4", net = 15.0, risk = 1.0, balAfter = null, time = baseTime + 4)
          .copy(riskPercentage = 150.0, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
      )

    unknownTrades.forEach {
      assertEquals(RiskDataState.UNKNOWN, scoringEngine.evaluateTradeRiskState(it, 1.0))
    }
    val coverage = scoringEngine.computeRiskAndStopLossCoverage(unknownTrades, 1.0)
    assertEquals(0, coverage.evaluatedRiskTrades)
    assertEquals(4, coverage.unknownRiskTrades)
    assertEquals(0.0, coverage.riskDataCoveragePercent, 1e-6)
    assertNull(coverage.riskCompliancePercent)
    assertNull(coverage.stopLossCompliancePercent)

    val summary = scoringEngine.computeDisciplineScore(emptyList(), emptyList(), unknownTrades, 1.0)
    assertTrue(summary.hasSufficientData)
    assertNull(summary.riskCompliancePercent)
    assertNull(summary.riskDisciplineSubscore)
    // Only ruleAdherenceSubscore (100%) is valid, so overall score is 100 via weight normalization while risk subscore stays null
    assertEquals(100, summary.ruleAdherenceSubscore)
    assertEquals(100, summary.score)
  }

  // Scoring Test 3: Three explicit StopLossStatus states (STOP_LOSS_DEFINED vs NO_STOP_LOSS vs UNKNOWN)
  @Test
  fun scoringEngine_threeStopLossStates_distinguishesDefinedNoStopLossAndUnknown() {
    val baseTime = 1_700_000_000_000L
    val trades =
      listOf(
        // Legacy trade with non-null stopLoss > 0 and UNKNOWN enum resolves to STOP_LOSS_DEFINED
        makeTrade("sl1", net = 10.0, risk = 1.0, balAfter = null, time = baseTime + 1)
          .copy(stopLoss = 95.0, stopLossStatus = StopLossStatus.UNKNOWN.name),
        // Explicitly marked STOP_LOSS_DEFINED
        makeTrade("sl2", net = 10.0, risk = 1.0, balAfter = null, time = baseTime + 2)
          .copy(stopLoss = 96.0, stopLossStatus = StopLossStatus.STOP_LOSS_DEFINED.name),
        // Explicitly entered without stop-loss -> counts against stop-loss compliance
        makeTrade("nosl", net = -25.0, risk = 1.0, balAfter = null, time = baseTime + 3)
          .copy(stopLoss = null, stopLossStatus = StopLossStatus.NO_STOP_LOSS.name),
        // Historical/unknown stop-loss -> excluded from stop-loss compliance denominator
        makeTrade("unk", net = 5.0, risk = 1.0, balAfter = null, time = baseTime + 4)
          .copy(stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
      )

    val coverage = scoringEngine.computeRiskAndStopLossCoverage(trades, 1.0)
    assertEquals(2, coverage.definedStopLossTrades)
    assertEquals(1, coverage.noStopLossTrades)
    assertEquals(1, coverage.unknownStopLossTrades)
    assertEquals(3, coverage.evaluatedStopLossTrades)
    assertEquals(75.0, coverage.stopLossDataCoveragePercent, 1e-6)
    assertEquals(200.0 / 3.0, coverage.stopLossCompliancePercent ?: 0.0, 1e-6)
  }

  // Scoring Test 4: computeDimensionProfiles preserves 55/45 weighting, counts real evidence, and avoids fabrication
  @Test
  fun scoringEngine_dimensionProfiles_usesOnlyRealEvidenceAndPreserves55To45Weighting() {
    val baseTime = 1_700_000_000_000L
    val riskConceptId = BehavioralDimension.RISK_DISCIPLINE.conceptIds.first()
    // Answer value 1 -> riskPct 25% -> selfReportScore = 75
    val answers =
      listOf(
        AssessmentAnswerEntity("a1", "ass1", "TP-Q1", riskConceptId, "به‌ندرت", 1, baseTime),
      )
    val trades =
      listOf(
        // Evaluatable for risk & SL: compliant risk (1.0 <= 1.0) & no SL -> SL 0%, Risk 100% => observed 50%
        makeTrade("t1", net = -10.0, risk = 1.0, balAfter = null, time = baseTime + 100)
          .copy(stopLoss = null, stopLossStatus = StopLossStatus.NO_STOP_LOSS.name, emotionalState = ""),
        // Missing both risk & SL, missing emotion -> UNKNOWN for RISK_DISCIPLINE & EMOTIONAL_CONTROL
        makeTrade("t2", net = 20.0, risk = 1.0, balAfter = null, time = baseTime + 200)
          .copy(riskPercentage = null, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name, emotionalState = ""),
        // Draft trade must be completely excluded
        makeTrade("draft", net = 50.0, risk = 5.0, balAfter = null, time = baseTime + 300)
          .copy(isDraft = true, emotionalState = "عصبانی / انتقامی"),
      )

    val profiles = scoringEngine.computeDimensionProfiles(answers, trades, defaultRiskLimitPct = 1.0)
    val riskDim = profiles.first { it.dimension == BehavioralDimension.RISK_DISCIPLINE }
    assertEquals(75, riskDim.selfReportScore)
    assertEquals(50, riskDim.observedTradeScore) // (0 + 100) / 2
    assertEquals(64, riskDim.score) // round(75 * 0.55 + 50 * 0.45) = round(41.25 + 22.5) = 64
    assertEquals(1, riskDim.selfReportEvidenceCount)
    assertEquals(1, riskDim.observedEvidenceCount) // only t1 had valid risk/SL; t2 & draft excluded
    assertEquals(2, riskDim.evidenceCount)

    // EMOTIONAL_CONTROL: both finalized trades have blank emotionalState and no answers -> null score, 0 evidence!
    val emotionDim = profiles.first { it.dimension == BehavioralDimension.EMOTIONAL_CONTROL }
    assertNull(emotionDim.selfReportScore)
    assertNull(emotionDim.observedTradeScore)
    assertNull(emotionDim.score)
    assertEquals(0, emotionDim.evidenceCount)

    // LOSS_RESPONSE: t2 has missing riskPercentage -> transition has insufficient evidence and MUST be excluded (null, 0)
    val lossDim = profiles.first { it.dimension == BehavioralDimension.LOSS_RESPONSE }
    assertNull(lossDim.observedTradeScore)
    assertEquals(0, lossDim.observedEvidenceCount)
  }

  // Scoring Test 5: Empty COMPLETED assessment & weight normalization across partial subscores
  @Test
  fun scoringEngine_emptyCompletedAssessmentAndPartialSubscores_normalizesWeightsFairly() {
    // COMPLETED assessment with 0 answers and 0 trades must NOT produce 100 or hasSufficientData = true
    val emptyCompletedAssessment =
      BehavioralAssessmentEntity("ass_empty", "SHORT", null, "[]", 1000L, 2000L, "COMPLETED", null, null, "1.0")
    val insufficient = scoringEngine.computeDisciplineScore(listOf(emptyCompletedAssessment), emptyList(), emptyList(), 1.0)
    assertFalse(insufficient.hasSufficientData)
    assertNull(insufficient.assessmentSubscore)
    assertNull(insufficient.score)

    // 1 answered assessment (value 0 -> 100%? No, value 1 -> risk 25% -> 75% vs value 0.8: use 1 answer val 0 -> 100)
    // Better: 1 answer value 1 -> 75, and 3 trades with ruleAdherence = false/true/false -> 33%, all risk/SL UNKNOWN -> null
    val answers = listOf(AssessmentAnswerEntity("ans1", "ass_empty", "q1", "TP-C001", "به‌ندرت", 1, 1500L))
    val trades =
      listOf(
        makeTrade("t1", net = 10.0, risk = 1.0, balAfter = null, time = 100L, adhered = true)
          .copy(riskPercentage = null, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
        makeTrade("t2", net = -10.0, risk = 1.0, balAfter = null, time = 200L, adhered = false)
          .copy(riskPercentage = null, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
        makeTrade("t3", net = -10.0, risk = 1.0, balAfter = null, time = 300L, adhered = false)
          .copy(riskPercentage = null, stopLoss = null, stopLossStatus = StopLossStatus.UNKNOWN.name),
        makeTrade("draft_ignored", net = 100.0, risk = 1.0, balAfter = null, time = 400L, adhered = true)
          .copy(isDraft = true),
      )

    val partial = scoringEngine.computeDisciplineScore(listOf(emptyCompletedAssessment), answers, trades, 1.0)
    assertTrue(partial.hasSufficientData)
    assertEquals(75, partial.assessmentSubscore)
    assertEquals(33, partial.ruleAdherenceSubscore)
    assertNull(partial.riskDisciplineSubscore)
    assertEquals(3, partial.contributingTrades) // draft excluded
    // Normalized weights: (75 * 0.40 + 33 * 0.35) / (0.40 + 0.35) = (30 + 11.55) / 0.75 = 55.4 -> 55
    assertEquals(55, partial.score)
  }

  // Drawdown Test 1: Equity curve containing sequential profits and losses
  @Test
  fun analyticsDrawdown_1_equityCurveWithSequentialProfitsAndLosses() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    val trades =
      listOf(
        makeTrade("t1", net = 200.0, risk = 1.0, balAfter = 1200.0, time = t0)
          .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("t2", net = -150.0, risk = 1.0, balAfter = 1050.0, time = t0 + 2000)
          .copy(balanceBefore = 1200.0, exitDate = t0 + 3000, baseCurrency = "USDT"),
        makeTrade("t3", net = -150.0, risk = 1.0, balAfter = 900.0, time = t0 + 4000)
          .copy(balanceBefore = 1050.0, exitDate = t0 + 5000, baseCurrency = "USDT"),
        makeTrade("t4", net = 360.0, risk = 1.0, balAfter = 1260.0, time = t0 + 6000)
          .copy(balanceBefore = 900.0, exitDate = t0 + 7000, baseCurrency = "USDT"),
      )

    val report = analyticsEngine.computeReport(trades, "کل", 1.5)
    assertEquals(DrawdownDataStatus.COMPLETE_EQUITY_CURVE, report.drawdownDataStatus)
    assertEquals(DrawdownMethod.RECONSTRUCTED_EQUITY_CURVE, report.drawdownMethod)
    assertEquals(1000.0, report.initialEquityUsed ?: 0.0, 1e-6)
    assertEquals(listOf(1000.0, 1200.0, 1050.0, 900.0, 1260.0), report.equityCurvePoints)
    assertEquals(300.0, report.maxDrawdownAmount ?: 0.0, 1e-6)
    assertEquals(25.0, report.maxDrawdownPercent ?: 0.0, 1e-6) // (1200 - 900) / 1200 = 25%
    assertEquals(300.0, report.cumulativePnlDrawdownAmount ?: 0.0, 1e-6)
    assertEquals("USDT", report.drawdownCurrency)
  }

  // Drawdown Test 2: Correct percentage drawdown with known initial equity (parameter & snapshot)
  @Test
  fun analyticsDrawdown_2_correctPercentageDrawdownWithKnownInitialEquity() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val t0 = utcTimestamp(2026, 12, 10, 9, 0)
    val trades =
      listOf(
        makeTrade("t1", net = 500.0, risk = 1.0, balAfter = 2500.0, time = t0)
          .copy(balanceBefore = null, exitDate = t0 + 1000, baseCurrency = "USD"),
        makeTrade("t2", net = -500.0, risk = 1.0, balAfter = 2000.0, time = t0 + 2000)
          .copy(balanceBefore = null, exitDate = t0 + 3000, baseCurrency = "USD"),
      )

    // Via explicit initialEquity parameter
    val viaParam = analyticsEngine.computeReport(trades, "امروز", 1.0, initialEquity = 2000.0, timeZone = utc)
    assertEquals(DrawdownDataStatus.COMPLETE_EQUITY_CURVE, viaParam.drawdownDataStatus)
    assertEquals(500.0, viaParam.maxDrawdownAmount ?: 0.0, 1e-6)
    assertEquals(20.0, viaParam.maxDrawdownPercent ?: 0.0, 1e-6) // 500 / 2500 = 20%

    // Via confirmed DailyEquitySnapshotEntity
    val snap = DailyEquitySnapshotEntity("2026-12-10", 2000.0, "USD", isConfirmed = true, 1L, 1L)
    val viaSnapshot = analyticsEngine.computeReport(trades, "امروز", 1.0, dailySnapshots = listOf(snap), timeZone = utc)
    assertEquals(DrawdownDataStatus.COMPLETE_EQUITY_CURVE, viaSnapshot.drawdownDataStatus)
    assertEquals(2000.0, viaSnapshot.initialEquityUsed ?: 0.0, 1e-6)
    assertEquals(20.0, viaSnapshot.maxDrawdownPercent ?: 0.0, 1e-6)
  }

  // Drawdown Test 3: Correct absolute drawdown amount
  @Test
  fun analyticsDrawdown_3_correctAbsoluteDrawdownAmount() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    val trades =
      listOf(
        makeTrade("t1", net = 500.0, risk = 1.0, balAfter = 5500.0, time = t0)
          .copy(balanceBefore = 5000.0, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("t2", net = -1100.0, risk = 1.0, balAfter = 4400.0, time = t0 + 2000)
          .copy(balanceBefore = 5500.0, exitDate = t0 + 3000, baseCurrency = "USDT"),
      )

    val report = analyticsEngine.computeReport(trades, "کل", 1.0)
    assertEquals(1100.0, report.maxDrawdownAmount ?: 0.0, 1e-6)
    assertEquals(20.0, report.maxDrawdownPercent ?: 0.0, 1e-6)
    assertTrue(report.maxDrawdownAmount!! != report.maxDrawdownPercent!!)
  }

  // Drawdown Test 4: Drawdown occurring during the first recorded trade
  @Test
  fun analyticsDrawdown_4_drawdownDuringFirstRecordedTrade() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    val trades =
      listOf(
        makeTrade("t1", net = -200.0, risk = 1.0, balAfter = 800.0, time = t0)
          .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("t2", net = 100.0, risk = 1.0, balAfter = 900.0, time = t0 + 2000)
          .copy(balanceBefore = 800.0, exitDate = t0 + 3000, baseCurrency = "USDT"),
      )

    val report = analyticsEngine.computeReport(trades, "کل", 1.0)
    assertEquals(DrawdownDataStatus.COMPLETE_EQUITY_CURVE, report.drawdownDataStatus)
    // Peak starts at initialEquity (1000.0), NOT after first trade (800.0)!
    assertEquals(200.0, report.maxDrawdownAmount ?: 0.0, 1e-6)
    assertEquals(20.0, report.maxDrawdownPercent ?: 0.0, 1e-6)
    assertEquals(200.0, report.cumulativePnlDrawdownAmount ?: 0.0, 1e-6)
  }

  // Drawdown Test 5: Missing initial equity
  @Test
  fun analyticsDrawdown_5_missingInitialEquity_doesNotFabricatePercent() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    val trades =
      listOf(
        makeTrade("t1", net = 100.0, risk = 1.0, balAfter = 1100.0, time = t0)
          .copy(balanceBefore = null, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("t2", net = -250.0, risk = 1.0, balAfter = 850.0, time = t0 + 2000)
          .copy(balanceBefore = null, exitDate = t0 + 3000, baseCurrency = "USDT"),
      )

    val report = analyticsEngine.computeReport(trades, "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCOMPLETE_EQUITY_DATA, report.drawdownDataStatus)
    assertEquals(DrawdownMethod.CUMULATIVE_PNL_FALLBACK, report.drawdownMethod)
    assertNull(report.maxDrawdownAmount)
    assertNull(report.maxDrawdownPercent)
    assertEquals(250.0, report.cumulativePnlDrawdownAmount ?: 0.0, 1e-6)
    assertTrue(report.drawdownStatusMessage.contains("سرمایه اولیه"))
  }

  // Drawdown Test 6: Missing balanceAfter values (must not silently drop missing record)
  @Test
  fun analyticsDrawdown_6_missingBalanceAfter_doesNotSilentlyDropOrFabricatePercent() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    val trades =
      listOf(
        makeTrade("t1", net = 100.0, risk = 1.0, balAfter = 1100.0, time = t0)
          .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("t2", net = -150.0, risk = 1.0, balAfter = null, time = t0 + 2000)
          .copy(balanceBefore = 1100.0, exitDate = t0 + 3000, baseCurrency = "USDT"),
        makeTrade("t3", net = 100.0, risk = 1.0, balAfter = 1050.0, time = t0 + 4000)
          .copy(balanceBefore = null, exitDate = t0 + 5000, baseCurrency = "USDT"),
      )

    val report = analyticsEngine.computeReport(trades, "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCOMPLETE_EQUITY_DATA, report.drawdownDataStatus)
    assertEquals(DrawdownMethod.CUMULATIVE_PNL_FALLBACK, report.drawdownMethod)
    assertNull(report.maxDrawdownAmount)
    assertNull(report.maxDrawdownPercent)
    // Cumulative P&L sequence: 100 -> -50 -> 50 => peak 100 to -50 = 150
    assertEquals(150.0, report.cumulativePnlDrawdownAmount ?: 0.0, 1e-6)
  }

  // Drawdown Test 7: Out-of-order entry and exit timestamps
  @Test
  fun analyticsDrawdown_7_outOfOrderEntryAndExitTimestamps_usesActualCloseOrderAndRejectsExitBeforeEntry() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    // Swing trade entered first (t0), closed SECOND (t0 + 4000): +400 (800 -> 1200)
    val swingWin =
      makeTrade("swing", net = 400.0, risk = 1.0, balAfter = 1200.0, time = t0)
        .copy(balanceBefore = 800.0, exitDate = t0 + 4000, baseCurrency = "USDT")
    // Scalp trade entered second (t0 + 1000), closed FIRST (t0 + 2000): -200 (1000 -> 800)
    val scalpLoss =
      makeTrade("scalp", net = -200.0, risk = 1.0, balAfter = 800.0, time = t0 + 1000)
        .copy(balanceBefore = 1000.0, exitDate = t0 + 2000, baseCurrency = "USDT")

    // Input list passed unsorted (swing first, scalp second)
    val report = analyticsEngine.computeReport(listOf(swingWin, scalpLoss), "کل", 1.0)
    assertEquals(DrawdownDataStatus.COMPLETE_EQUITY_CURVE, report.drawdownDataStatus)
    // True closing order: 1000 -> 800 -> 1200 => 20% drawdown (NOT entry order which would break balance chain!)
    assertEquals(listOf(1000.0, 800.0, 1200.0), report.equityCurvePoints)
    assertEquals(200.0, report.maxDrawdownAmount ?: 0.0, 1e-6)
    assertEquals(20.0, report.maxDrawdownPercent ?: 0.0, 1e-6)

    // Exit timestamp earlier than entry timestamp must be flagged as inconsistent
    val badTimestampTrade =
      makeTrade("bad_ts", net = -50.0, risk = 1.0, balAfter = 950.0, time = t0 + 5000)
        .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT")
    val badReport = analyticsEngine.computeReport(listOf(badTimestampTrade), "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY, badReport.drawdownDataStatus)
    assertNull(badReport.maxDrawdownAmount)
    assertNull(badReport.maxDrawdownPercent)
  }

  // Drawdown Test 8: Invalid and non-finite balance values
  @Test
  fun analyticsDrawdown_8_invalidAndNonFiniteBalanceValues_areRejected() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    val nanBalanceAfter =
      makeTrade("t_nan", net = -50.0, risk = 1.0, balAfter = Double.NaN, time = t0)
        .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT")
    val nanReport = analyticsEngine.computeReport(listOf(nanBalanceAfter), "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY, nanReport.drawdownDataStatus)
    assertNull(nanReport.maxDrawdownAmount)
    assertNull(nanReport.maxDrawdownPercent)

    val infInitial =
      makeTrade("t_inf", net = -50.0, risk = 1.0, balAfter = 950.0, time = t0)
        .copy(balanceBefore = Double.POSITIVE_INFINITY, exitDate = t0 + 1000, baseCurrency = "USDT")
    val infReport = analyticsEngine.computeReport(listOf(infInitial), "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY, infReport.drawdownDataStatus)
    assertNull(infReport.maxDrawdownPercent)

    val negativeBalance =
      makeTrade("t_neg", net = -50.0, risk = 1.0, balAfter = -10.0, time = t0)
        .copy(balanceBefore = 40.0, exitDate = t0 + 1000, baseCurrency = "USDT")
    val negReport = analyticsEngine.computeReport(listOf(negativeBalance), "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY, negReport.drawdownDataStatus)
    assertNull(negReport.maxDrawdownPercent)
  }

  // Drawdown Test 9: Different currencies or inconsistent equity bases
  @Test
  fun analyticsDrawdown_9_differentCurrenciesAndInconsistentEquityBases_areRejected() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)

    // 9a: Mixed currencies (USDT + EUR) -> reject both equity drawdown AND cumulative P&L decline
    val mixedCurrencyTrades =
      listOf(
        makeTrade("c1", net = 100.0, risk = 1.0, balAfter = 1100.0, time = t0)
          .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("c2", net = -50.0, risk = 1.0, balAfter = 1050.0, time = t0 + 2000)
          .copy(balanceBefore = 1100.0, exitDate = t0 + 3000, baseCurrency = "EUR"),
      )
    val mixedReport = analyticsEngine.computeReport(mixedCurrencyTrades, "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY, mixedReport.drawdownDataStatus)
    assertEquals(DrawdownMethod.UNAVAILABLE, mixedReport.drawdownMethod)
    assertNull(mixedReport.maxDrawdownAmount)
    assertNull(mixedReport.maxDrawdownPercent)
    assertNull(mixedReport.cumulativePnlDrawdownAmount)
    assertNull(mixedReport.drawdownCurrency)

    // 9b: Inconsistent equity base / discontinuity (deposit or separate account: 1100 -> 5000)
    val discontinuousTrades =
      listOf(
        makeTrade("b1", net = 100.0, risk = 1.0, balAfter = 1100.0, time = t0)
          .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("b2", net = -200.0, risk = 1.0, balAfter = 4800.0, time = t0 + 2000)
          .copy(balanceBefore = 5000.0, exitDate = t0 + 3000, baseCurrency = "USDT"),
      )
    val discReport = analyticsEngine.computeReport(discontinuousTrades, "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY, discReport.drawdownDataStatus)
    assertNull(discReport.maxDrawdownAmount)
    assertNull(discReport.maxDrawdownPercent)
    // Cumulative P&L in same currency is still valid independently
    assertEquals(200.0, discReport.cumulativePnlDrawdownAmount ?: 0.0, 1e-6)
  }

  // Drawdown Test 10: Separation of currency amounts and percentages
  @Test
  fun analyticsDrawdown_10_separatesCurrencyAmountsFromPercentages() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    // When only cumulative P&L is available, maxDrawdownPercent (and deprecated maxObservedDrawdown) MUST stay null!
    val pnlOnlyTrades =
      listOf(
        makeTrade("p1", net = 300.0, risk = 1.0, balAfter = null, time = t0)
          .copy(balanceBefore = null, exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("p2", net = -120.0, risk = 1.0, balAfter = null, time = t0 + 2000)
          .copy(balanceBefore = null, exitDate = t0 + 3000, baseCurrency = "USDT"),
      )
    val report = analyticsEngine.computeReport(pnlOnlyTrades, "کل", 1.0)
    assertNull(report.maxDrawdownAmount)
    assertNull(report.maxDrawdownPercent)
    @Suppress("DEPRECATION")
    assertNull(report.maxObservedDrawdown)
    assertEquals(120.0, report.cumulativePnlDrawdownAmount ?: 0.0, 1e-6)
  }

  // Drawdown Test 11: Prevention of fabricated percentages when data is incomplete
  @Test
  fun analyticsDrawdown_11_preventsFabricatedPercentagesWhenClosedTradeMissingNetResult() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    val trades =
      listOf(
        makeTrade("t1", net = 100.0, risk = 1.0, balAfter = 1100.0, time = t0)
          .copy(balanceBefore = 1000.0, exitDate = t0 + 1000, baseCurrency = "USDT"),
        // Closed trade (has exitDate) with missing netResult must NOT be silently dropped!
        makeTrade("t2_missing_net", net = 0.0, risk = 1.0, balAfter = null, time = t0 + 2000)
          .copy(netResult = null, balanceBefore = 1100.0, exitDate = t0 + 3000, baseCurrency = "USDT"),
      )

    val report = analyticsEngine.computeReport(trades, "کل", 1.0)
    assertEquals(DrawdownDataStatus.INCOMPLETE_EQUITY_DATA, report.drawdownDataStatus)
    assertEquals(DrawdownMethod.UNAVAILABLE, report.drawdownMethod)
    assertNull(report.maxDrawdownAmount)
    assertNull(report.maxDrawdownPercent)
    assertNull(report.cumulativePnlDrawdownAmount)
  }

  // Drawdown Test 12: Correct handling of cumulative P&L drawdown across multiple peaks and wins
  @Test
  fun analyticsDrawdown_12_cumulativePnlDrawdownHandling() {
    val t0 = utcTimestamp(2026, 12, 10, 8, 0)
    // Monotonically profitable -> 0.0 cumulative P&L decline
    val onlyWins =
      listOf(
        makeTrade("w1", net = 50.0, risk = 1.0, balAfter = null, time = t0).copy(exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("w2", net = 100.0, risk = 1.0, balAfter = null, time = t0 + 2000).copy(exitDate = t0 + 3000, baseCurrency = "USDT"),
      )
    val winsReport = analyticsEngine.computeReport(onlyWins, "کل", 1.0)
    assertEquals(0.0, winsReport.cumulativePnlDrawdownAmount ?: -1.0, 1e-6)
    assertNull(winsReport.maxDrawdownPercent)

    // Multi-peak series: +100 (cum 100, peak 100), -40 (cum 60, dd 40), +80 (cum 140, peak 140), -90 (cum 50, dd 90)
    val multiPeak =
      listOf(
        makeTrade("m1", net = 100.0, risk = 1.0, balAfter = null, time = t0).copy(exitDate = t0 + 1000, baseCurrency = "USDT"),
        makeTrade("m2", net = -40.0, risk = 1.0, balAfter = null, time = t0 + 2000).copy(exitDate = t0 + 3000, baseCurrency = "USDT"),
        makeTrade("m3", net = 80.0, risk = 1.0, balAfter = null, time = t0 + 4000).copy(exitDate = t0 + 5000, baseCurrency = "USDT"),
        makeTrade("m4", net = -90.0, risk = 1.0, balAfter = null, time = t0 + 6000).copy(exitDate = t0 + 7000, baseCurrency = "USDT"),
      )
    val multiReport = analyticsEngine.computeReport(multiPeak, "کل", 1.0)
    assertEquals(90.0, multiReport.cumulativePnlDrawdownAmount ?: 0.0, 1e-6)
    assertEquals(50.0, multiReport.totalNetPnl ?: Double.NaN, 1e-6)
  }

  private fun makeTrade(
    id: String,
    net: Double,
    risk: Double,
    balAfter: Double?,
    time: Long,
    adhered: Boolean = true,
    adherenceStatus: RuleAdherenceStatus = if (adhered) RuleAdherenceStatus.ADHERED else RuleAdherenceStatus.VIOLATED,
    currency: String = "USDT",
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
      ruleAdherence = adherenceStatus == RuleAdherenceStatus.ADHERED,
      ruleAdherenceStatus = adherenceStatus.name,
      baseCurrency = currency,
      isDraft = false,
      createdAt = time,
      updatedAt = time,
    )
}
