package com.example.domain.engines

import kotlin.math.abs

enum class TradeDirection(val labelFa: String) {
  LONG("خرید (Long)"),
  SHORT("فروش (Short)"),
}

enum class MarketCategory(val labelFa: String) {
  CRYPTO("رمزارز"),
  FOREX("فارکس"),
  STOCKS("بورس"),
}

data class RiskCalculationInput(
  val market: MarketCategory = MarketCategory.CRYPTO,
  val direction: TradeDirection = TradeDirection.LONG,
  val accountBalance: Double?,
  val riskPercentage: Double?,
  val entryPrice: Double?,
  val stopLossPrice: Double?,
  val targetPrice: Double?,
  val manualPositionSize: Double? = null,
  val leverage: Double = 1.0,
  val feeRatePercent: Double = 0.0, // Total round-trip or per-side % estimate
  val slippagePercent: Double = 0.0,
  val contractMultiplier: Double = 1.0,
  val currencyConversionRate: Double = 1.0,
)

data class RiskCalculationResult(
  val isValid: Boolean,
  val errorMessage: String? = null,
  val warnings: List<String> = emptyList(),
  val monetaryRisk: Double = 0.0,
  val effectiveRiskPercent: Double = 0.0,
  val calculatedPositionUnits: Double = 0.0,
  val positionNotionalValue: Double = 0.0,
  val potentialGrossProfit: Double = 0.0,
  val potentialGrossLoss: Double = 0.0,
  val estimatedFees: Double = 0.0,
  val estimatedSlippageCost: Double = 0.0,
  val netPotentialProfit: Double = 0.0,
  val netPotentialLoss: Double = 0.0,
  val riskToRewardRatio: Double? = null,
  val estimatedMarginRequired: Double? = null,
  val isEstimate: Boolean = true,
  val assumptionsNote: String = "",
)

class RiskCalculatorEngine {

  fun calculate(
    input: RiskCalculationInput,
    maxAllowedRiskPct: Double = 2.0,
    minAcceptableRR: Double = 1.5,
  ): RiskCalculationResult {
    val balance = input.accountBalance
    val entry = input.entryPrice
    val stop = input.stopLossPrice

    if (balance == null || balance <= 0.0 || !balance.isFinite()) {
      return RiskCalculationResult(false, "موجودی حساب باید عددی بزرگ‌تر از صفر باشد.")
    }
    if (entry == null || entry <= 0.0 || !entry.isFinite()) {
      return RiskCalculationResult(false, "قیمت ورود باید عددی بزرگ‌تر از صفر باشد.")
    }
    if (stop == null || stop <= 0.0 || !stop.isFinite()) {
      return RiskCalculationResult(false, "حد ضرر معتبر برای محاسبه ریسک الزامی است.")
    }
    if (input.leverage <= 0.0 || !input.leverage.isFinite()) {
      return RiskCalculationResult(false, "اهرم باید بزرگ‌تر از صفر باشد.")
    }
    if (input.contractMultiplier <= 0.0 || input.currencyConversionRate <= 0.0) {
      return RiskCalculationResult(false, "ضریب قرارداد و نرخ تبدیل باید بزرگ‌تر از صفر باشند.")
    }
    if (input.feeRatePercent < 0.0 || input.slippagePercent < 0.0) {
      return RiskCalculationResult(false, "کارمزد و اسلیپیج نمی‌توانند منفی باشند.")
    }

    val priceRiskPerUnit = abs(entry - stop)
    if (priceRiskPerUnit <= 1e-12) {
      return RiskCalculationResult(false, "فاصله قیمت ورود و حد ضرر صفر است؛ تقسیم بر صفر مجاز نیست.")
    }

    val warnings = mutableListOf<String>()
    if (input.direction == TradeDirection.LONG && stop >= entry) {
      warnings.add("در پوزیشن خرید (Long)، حد ضرر معمولاً باید پایین‌تر از قیمت ورود باشد.")
    }
    if (input.direction == TradeDirection.SHORT && stop <= entry) {
      warnings.add("در پوزیشن فروش (Short)، حد ضرر معمولاً باید بالاتر از قیمت ورود باشد.")
    }

    val unitRiskValue = priceRiskPerUnit * input.contractMultiplier * input.currencyConversionRate

    val (positionUnits, riskAmount, riskPct) =
      if (input.manualPositionSize != null && input.manualPositionSize > 0.0) {
        val calcRiskAmount = input.manualPositionSize * unitRiskValue
        val calcRiskPct = (calcRiskAmount / balance) * 100.0
        Triple(input.manualPositionSize, calcRiskAmount, calcRiskPct)
      } else {
        val pct = input.riskPercentage
        if (pct == null || pct <= 0.0 || pct > 100.0) {
          return RiskCalculationResult(false, "درصد ریسک باید بین ۰ تا ۱۰۰ باشد.")
        }
        val calcRiskAmount = balance * (pct / 100.0)
        val calcUnits = calcRiskAmount / unitRiskValue
        Triple(calcUnits, calcRiskAmount, pct)
      }

    if (riskPct > maxAllowedRiskPct) {
      warnings.add("درصد ریسک محاسبه‌شده از سقف مجاز شخصی شما بیشتر است.")
    }

    val notionalValue = positionUnits * entry * input.contractMultiplier * input.currencyConversionRate
    // Round-trip estimated fees (entry + exit)
    val estFees = notionalValue * (input.feeRatePercent / 100.0) * 2.0
    val estSlippage = notionalValue * (input.slippagePercent / 100.0)

    val grossLoss = positionUnits * unitRiskValue
    val netLoss = grossLoss + estFees + estSlippage

    val target = input.targetPrice
    var grossProfit = 0.0
    var netProfit = 0.0
    var rrRatio: Double? = null

    if (target != null && target > 0.0) {
      val rewardPerUnit =
        if (input.direction == TradeDirection.LONG) target - entry else entry - target
      if (rewardPerUnit <= 0.0) {
        warnings.add("قیمت هدف در جهت خلاف معامله قرار دارد.")
      }
      grossProfit = rewardPerUnit * positionUnits * input.contractMultiplier * input.currencyConversionRate
      netProfit = grossProfit - estFees - estSlippage
      if (grossLoss > 1e-12) {
        rrRatio = rewardPerUnit / priceRiskPerUnit
        if (rrRatio < minAcceptableRR) {
          warnings.add("نسبت ریسک به ریوارد کمتر از حداقل قانون شخصی شماست.")
        }
      }
    }

    val marginRequired =
      if (input.leverage > 1.0 || input.market != MarketCategory.STOCKS) {
        notionalValue / input.leverage
      } else {
        notionalValue
      }

    if (marginRequired > balance) {
      warnings.add("مارجین یا ارزش اسمی تخمینی از کل موجودی حساب بیشتر است.")
    }

    val assumptionsNote =
      when (input.market) {
        MarketCategory.FOREX ->
          "محاسبه برآوردی بر اساس ضریب قرارداد (${input.contractMultiplier}) و نرخ تبدیل (${input.currencyConversionRate}) است؛ مشخصات لات و پیپ در کارگزاری‌ها متفاوت است."
        MarketCategory.CRYPTO ->
          "محاسبه خطی بر مبنای قیمت دارایی، کارمزد رفت‌وبرگشت و اسلیپیج تخمینی است."
        MarketCategory.STOCKS ->
          "محاسبه برآوردی بر اساس تعداد سهم/واحد بدون احتساب کارمزدهای خاص بازار یا مالیات محلی است."
      }

    return RiskCalculationResult(
      isValid = true,
      warnings = warnings,
      monetaryRisk = riskAmount,
      effectiveRiskPercent = riskPct,
      calculatedPositionUnits = positionUnits,
      positionNotionalValue = notionalValue,
      potentialGrossProfit = grossProfit,
      potentialGrossLoss = grossLoss,
      estimatedFees = estFees,
      estimatedSlippageCost = estSlippage,
      netPotentialProfit = netProfit,
      netPotentialLoss = netLoss,
      riskToRewardRatio = rrRatio,
      estimatedMarginRequired = marginRequired,
      isEstimate = true,
      assumptionsNote = assumptionsNote,
    )
  }
}
