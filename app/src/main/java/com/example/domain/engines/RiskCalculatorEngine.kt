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
  /** One-way fee percentage per side (applied at entry and at exit). */
  val feeRatePercent: Double = 0.0,
  /** Estimated adverse execution slippage percentage per side (applied at entry and at exit). */
  val slippagePercent: Double = 0.0,
  val contractMultiplier: Double = 1.0,
  val currencyConversionRate: Double = 1.0,
)

data class RiskCalculationResult(
  val isValid: Boolean,
  val errorMessage: String? = null,
  val warnings: List<String> = emptyList(),
  val isManualPositionSize: Boolean = false,
  val riskBudget: Double? = null,
  val calculatedPositionUnits: Double = 0.0,
  val positionNotionalValue: Double = 0.0,
  val grossRiskPerUnit: Double = 0.0,
  val feesPerUnitAtStop: Double = 0.0,
  val slippagePerUnitAtStop: Double = 0.0,
  val netRiskPerUnit: Double = 0.0,
  val potentialGrossLoss: Double = 0.0,
  val estimatedFeesAtStop: Double = 0.0,
  val estimatedSlippageAtStop: Double = 0.0,
  val netPotentialLoss: Double = 0.0,
  val effectiveRiskPercent: Double = 0.0,
  val hasTarget: Boolean = false,
  val potentialGrossProfit: Double = 0.0,
  val estimatedFeesAtTarget: Double = 0.0,
  val estimatedSlippageAtTarget: Double = 0.0,
  val netPotentialProfit: Double = 0.0,
  val grossRiskToRewardRatio: Double? = null,
  val netRiskToRewardRatio: Double? = null,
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
    val target = input.targetPrice
    val manualSize = input.manualPositionSize

    if (balance == null || !balance.isFinite() || balance <= 0.0) {
      return RiskCalculationResult(false, "موجودی حساب باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    }
    if (entry == null || !entry.isFinite() || entry <= 0.0) {
      return RiskCalculationResult(false, "قیمت ورود باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    }
    if (stop == null || !stop.isFinite() || stop <= 0.0) {
      return RiskCalculationResult(false, "حد ضرر معتبر برای محاسبه ریسک الزامی است.")
    }
    if (!input.leverage.isFinite() || input.leverage <= 0.0) {
      return RiskCalculationResult(false, "اهرم باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    }
    if (!input.contractMultiplier.isFinite() || input.contractMultiplier <= 0.0) {
      return RiskCalculationResult(false, "ضریب قرارداد باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    }
    if (!input.currencyConversionRate.isFinite() || input.currencyConversionRate <= 0.0) {
      return RiskCalculationResult(false, "نرخ تبدیل ارز باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    }
    if (!input.feeRatePercent.isFinite() || input.feeRatePercent < 0.0 || input.feeRatePercent >= 100.0) {
      return RiskCalculationResult(false, "نرخ کارمزد یک‌طرفه باید عددی متناهی بین ۰ تا کمتر از ۱۰۰ درصد باشد.")
    }
    if (!input.slippagePercent.isFinite() || input.slippagePercent < 0.0 || input.slippagePercent >= 100.0) {
      return RiskCalculationResult(false, "نرخ اسلیپیج یک‌طرفه باید عددی متناهی بین ۰ تا کمتر از ۱۰۰ درصد باشد.")
    }
    if (input.feeRatePercent + input.slippagePercent >= 100.0) {
      return RiskCalculationResult(false, "مجموع نرخ کارمزد و اسلیپیج یک‌طرفه باید کمتر از ۱۰۰ درصد باشد.")
    }
    if (!maxAllowedRiskPct.isFinite() || maxAllowedRiskPct <= 0.0 || maxAllowedRiskPct > 100.0) {
      return RiskCalculationResult(false, "حداکثر درصد ریسک مجاز باید عددی متناهی بین ۰ تا ۱۰۰ باشد.")
    }
    if (!minAcceptableRR.isFinite() || minAcceptableRR <= 0.0) {
      return RiskCalculationResult(false, "حداقل نسبت ریسک به ریوارد قابل قبول باید بزرگ‌تر از صفر باشد.")
    }

    if (manualSize != null && (!manualSize.isFinite() || manualSize <= 0.0)) {
      return RiskCalculationResult(false, "حجم دستی واردشده باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    }

    if (input.riskPercentage != null &&
      (!input.riskPercentage.isFinite() || input.riskPercentage <= 0.0 || input.riskPercentage > 100.0)
    ) {
      return RiskCalculationResult(false, "درصد ریسک باید عددی متناهی و بزرگ‌تر از ۰ تا ۱۰۰ باشد.")
    }

    if (manualSize == null && input.riskPercentage == null) {
      return RiskCalculationResult(false, "در حالت محاسبه خودکار، وارد کردن درصد ریسک بین ۰ تا ۱۰۰ الزامی است.")
    }

    val priceRiskPerUnit = abs(entry - stop)
    if (!priceRiskPerUnit.isFinite() || priceRiskPerUnit <= 1e-12) {
      return RiskCalculationResult(false, "فاصله قیمت ورود و حد ضرر بسیار کوچک یا صفر است؛ محاسبه امکان‌پذیر نیست.")
    }

    // Strict direction validation for stop-loss
    if (input.direction == TradeDirection.LONG && stop >= entry) {
      return RiskCalculationResult(false, "در پوزیشن خرید (Long)، حد ضرر باید پایین‌تر از قیمت ورود باشد.")
    }
    if (input.direction == TradeDirection.SHORT && stop <= entry) {
      return RiskCalculationResult(false, "در پوزیشن فروش (Short)، حد ضرر باید بالاتر از قیمت ورود باشد.")
    }

    // Validate optional target price and its direction
    if (target != null) {
      if (!target.isFinite() || target <= 0.0) {
        return RiskCalculationResult(false, "قیمت هدف باید عددی متناهی و بزرگ‌تر از صفر باشد.")
      }
      if (input.direction == TradeDirection.LONG && target <= entry) {
        return RiskCalculationResult(false, "در پوزیشن خرید (Long)، قیمت هدف باید بالاتر از قیمت ورود باشد.")
      }
      if (input.direction == TradeDirection.SHORT && target >= entry) {
        return RiskCalculationResult(false, "در پوزیشن فروش (Short)، قیمت هدف باید پایین‌تر از قیمت ورود باشد.")
      }
    }

    val scale = input.contractMultiplier * input.currencyConversionRate
    if (!scale.isFinite() || scale <= 0.0) {
      return RiskCalculationResult(false, "حاصل‌ضرب ضریب قرارداد و نرخ تبدیل نامعتبر است.")
    }

    val grossRiskPerUnit = priceRiskPerUnit * scale
    val feesPerUnitAtStop = (entry + stop) * scale * (input.feeRatePercent / 100.0)
    val slippagePerUnitAtStop = (entry + stop) * scale * (input.slippagePercent / 100.0)
    val netRiskPerUnit = grossRiskPerUnit + feesPerUnitAtStop + slippagePerUnitAtStop

    if (!grossRiskPerUnit.isFinite() || grossRiskPerUnit <= 1e-12 ||
      !feesPerUnitAtStop.isFinite() || !slippagePerUnitAtStop.isFinite() ||
      !netRiskPerUnit.isFinite() || netRiskPerUnit <= 1e-12
    ) {
      return RiskCalculationResult(false, "مقادیر ورودی منجر به سرریز عددی یا ریسک واحد نامعتبر شده‌اند.")
    }

    val riskBudget = input.riskPercentage?.let { balance * (it / 100.0) }
    val isManual = manualSize != null

    val positionUnits =
      if (manualSize != null) {
        manualSize
      } else {
        // Guaranteed non-null by validation above
        riskBudget!! / netRiskPerUnit
      }

    if (!positionUnits.isFinite() || positionUnits <= 0.0) {
      return RiskCalculationResult(false, "اندازه پوزیشن محاسبه‌شده نامعتبر است.")
    }

    val notionalValue = positionUnits * entry * scale
    val potentialGrossLoss = positionUnits * grossRiskPerUnit
    val estimatedFeesAtStop = positionUnits * feesPerUnitAtStop
    val estimatedSlippageAtStop = positionUnits * slippagePerUnitAtStop
    val netPotentialLoss = potentialGrossLoss + estimatedFeesAtStop + estimatedSlippageAtStop
    val effectiveRiskPercent = (netPotentialLoss / balance) * 100.0

    val marginRequired = notionalValue / input.leverage

    if (!notionalValue.isFinite() || !potentialGrossLoss.isFinite() ||
      !estimatedFeesAtStop.isFinite() || !estimatedSlippageAtStop.isFinite() ||
      !netPotentialLoss.isFinite() || !effectiveRiskPercent.isFinite() ||
      !marginRequired.isFinite()
    ) {
      return RiskCalculationResult(false, "نتیجه محاسبات از محدوده عددی مجاز خارج شد.")
    }

    val warnings = mutableListOf<String>()

    if (isManual && riskBudget != null && netPotentialLoss > riskBudget * (1.0 + 1e-9)) {
      warnings.add("زیان خالص تخمینی با حجم دستی از بودجه ریسک مشخص‌شده بیشتر است.")
    }

    if (effectiveRiskPercent > maxAllowedRiskPct * (1.0 + 1e-9)) {
      warnings.add("درصد ریسک مؤثر (با احتساب کارمزد و اسلیپیج) از سقف مجاز شخصی شما بیشتر است.")
    }

    var hasTarget = false
    var potentialGrossProfit = 0.0
    var estimatedFeesAtTarget = 0.0
    var estimatedSlippageAtTarget = 0.0
    var netPotentialProfit = 0.0
    var grossRR: Double? = null
    var netRR: Double? = null

    if (target != null) {
      val rewardPerUnit =
        if (input.direction == TradeDirection.LONG) target - entry else entry - target
      if (!rewardPerUnit.isFinite() || rewardPerUnit <= 1e-12) {
        return RiskCalculationResult(false, "فاصله قیمت ورود و قیمت هدف بسیار کوچک یا نامعتبر است.")
      }
      hasTarget = true
      val grossRewardPerUnit = rewardPerUnit * scale
      val feesPerUnitAtTarget = (entry + target) * scale * (input.feeRatePercent / 100.0)
      val slippagePerUnitAtTarget = (entry + target) * scale * (input.slippagePercent / 100.0)

      potentialGrossProfit = positionUnits * grossRewardPerUnit
      estimatedFeesAtTarget = positionUnits * feesPerUnitAtTarget
      estimatedSlippageAtTarget = positionUnits * slippagePerUnitAtTarget
      netPotentialProfit = potentialGrossProfit - estimatedFeesAtTarget - estimatedSlippageAtTarget

      if (!potentialGrossProfit.isFinite() || !estimatedFeesAtTarget.isFinite() ||
        !estimatedSlippageAtTarget.isFinite() || !netPotentialProfit.isFinite()
      ) {
        return RiskCalculationResult(false, "محاسبه سود و هزینه در قیمت هدف از محدوده عددی مجاز خارج شد.")
      }

      if (potentialGrossLoss > 1e-12 && potentialGrossProfit > 0.0) {
        val computedGrossRR = potentialGrossProfit / potentialGrossLoss
        if (computedGrossRR.isFinite()) {
          grossRR = computedGrossRR
        }
      }

      if (netPotentialProfit > 0.0 && netPotentialLoss > 1e-12) {
        val computedNetRR = netPotentialProfit / netPotentialLoss
        if (computedNetRR.isFinite()) {
          netRR = computedNetRR
          if (computedNetRR < minAcceptableRR) {
            warnings.add("نسبت ریسک به ریوارد خالص کمتر از حداقل قانون شخصی شماست.")
          }
        }
      } else {
        warnings.add("پس از کسر کارمزد و اسلیپیج تخمینی، سود خالص در قیمت هدف مثبت نیست؛ نسبت R:R خالص محاسبه نشد.")
      }
    }

    if (marginRequired > balance * (1.0 + 1e-9)) {
      warnings.add("مارجین تخمینی مورد نیاز از کل موجودی حساب بیشتر است.")
    }

    val marketAssumptions =
      when (input.market) {
        MarketCategory.FOREX ->
          "ضریب قرارداد (${input.contractMultiplier}) و نرخ تبدیل (${input.currencyConversionRate}) اعمال شده است؛ اندازه لات و ارزش پیپ در کارگزاری‌ها ممکن است متفاوت باشد."
        MarketCategory.CRYPTO ->
          "محاسبه خطی بر مبنای قیمت دارایی، کارمزد یک‌طرفه (${input.feeRatePercent}٪ در ورود و خروج) و اسلیپیج یک‌طرفه (${input.slippagePercent}٪ در ورود و خروج) است."
        MarketCategory.STOCKS ->
          "محاسبه برآوردی بر اساس تعداد سهم/واحد است؛ کارمزدهای خاص بازار یا مالیات محلی به‌جز نرخ یک‌طرفه واردشده لحاظ نمی‌شوند."
      }
    val liquidationDisclaimer =
      "مارجین برآوردی از تقسیم ارزش اسمی بر اهرم به دست می‌آید و مکانیک لیکوییدیشن یا مارجین نگهداری (Maintenance Margin) صرافی/کارگزار در این نسخه مدل‌سازی نشده است."

    return RiskCalculationResult(
      isValid = true,
      warnings = warnings,
      isManualPositionSize = isManual,
      riskBudget = riskBudget,
      calculatedPositionUnits = positionUnits,
      positionNotionalValue = notionalValue,
      grossRiskPerUnit = grossRiskPerUnit,
      feesPerUnitAtStop = feesPerUnitAtStop,
      slippagePerUnitAtStop = slippagePerUnitAtStop,
      netRiskPerUnit = netRiskPerUnit,
      potentialGrossLoss = potentialGrossLoss,
      estimatedFeesAtStop = estimatedFeesAtStop,
      estimatedSlippageAtStop = estimatedSlippageAtStop,
      netPotentialLoss = netPotentialLoss,
      effectiveRiskPercent = effectiveRiskPercent,
      hasTarget = hasTarget,
      potentialGrossProfit = potentialGrossProfit,
      estimatedFeesAtTarget = estimatedFeesAtTarget,
      estimatedSlippageAtTarget = estimatedSlippageAtTarget,
      netPotentialProfit = netPotentialProfit,
      grossRiskToRewardRatio = grossRR,
      netRiskToRewardRatio = netRR,
      estimatedMarginRequired = marginRequired,
      isEstimate = true,
      assumptionsNote = "$marketAssumptions $liquidationDisclaimer",
    )
  }
}
