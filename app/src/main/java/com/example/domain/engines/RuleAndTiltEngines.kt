package com.example.domain.engines

import com.example.core.localization.PersianUtils
import com.example.data.entities.RuleAdherenceStatus
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradingRuleEntity
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

enum class ReadinessStatus(val labelFa: String) {
  READY("آمادگی مناسب"),
  NEEDS_REVIEW("نیازمند بررسی بیشتر"),
  BEHAVIORAL_WARNING("هشدار رفتاری"),
  RULE_VIOLATION("مغایرت با قوانین شخصی"),
}

enum class StartingEquityStatus(val labelFa: String) {
  CONFIRMED_VALID("تأییدشده"),
  MISSING("ثبت‌نشده"),
  UNCONFIRMED("تأییدنشده"),
  INVALID("نامعتبر"),
}

enum class ChecklistResponse(val labelFa: String) {
  YES("بله"),
  NO("خیر"),
  UNKNOWN("پاسخ‌داده‌نشده"),
}

data class PreTradeChecklistInput(
  val chasingRecentMove: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val recoveringPreviousLoss: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val hasDefinedStopLoss: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val sizeMatchesCapital: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val checkedOpposingEvidence: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val alignsWithStrategy: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val calmEmotionalState: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val outsideDailyPlan: ChecklistResponse = ChecklistResponse.UNKNOWN,
  val direction: TradeDirection = TradeDirection.LONG,
  val entryPrice: Double? = null,
  val stopLossPrice: Double? = null,
  val targetPrice: Double? = null,
  val plannedRiskPercent: Double? = null,
  val plannedRR: Double? = null,
  val whySucceed: String = "",
  val whyFail: String = "",
  val opposingEvidence: String = "",
  val invalidationCriteria: String = "",
  val worstPlausibleOutcome: String = "",
)

data class DailyRiskEvaluation(
  val tradingDateKey: String,
  val startingEquity: Double?,
  val startingEquityStatus: StartingEquityStatus,
  val baseCurrency: String,
  val dailyMaxLossLimitPercent: Double?,
  val realizedDailyNetPnL: Double?,
  val realizedDailyLossAmount: Double?,
  val realizedDailyLossPercent: Double?,
  val realizedDailyLossExceeded: Boolean,
  val remainingDailyLossAllowanceAmount: Double?,
  val remainingDailyLossAllowancePercent: Double?,
  val closedTradesCountToday: Int,
  val openedTradesCountToday: Int,
  val openTradesCount: Int,
  val draftTradesIgnoredCount: Int,
  val incompleteDataWarnings: List<String> = emptyList(),
  val isCurrencyConsistent: Boolean = true,
  // Separate hypothetical projection for a proposed new trade reaching its stop-loss
  val plannedRiskAmount: Double? = null,
  val projectedDayPnL: Double? = null,
  val projectedDailyLossPercent: Double? = null,
  val projectedExceedsDailyLimit: Boolean = false,
  val projectedWarningMessage: String? = null,
)

data class ReadinessEvaluationResult(
  val status: ReadinessStatus,
  val reasons: List<String>,
  val violatedRuleNames: List<String>,
  val dailyRisk: DailyRiskEvaluation,
)

class RuleEvaluationEngine {

  fun evaluatePreTrade(
    input: PreTradeChecklistInput,
    activeRules: List<TradingRuleEntity>,
    allTrades: List<TradeEntity>,
    dayStartEquity: Double?,
    isStartingEquityConfirmed: Boolean,
    targetDateKey: String = PersianUtils.todayLocalDateKey(),
    baseCurrency: String = "USDT",
    timeZone: TimeZone = TimeZone.getDefault(),
    snapshotBaseCurrency: String? = null,
  ): ReadinessEvaluationResult {
    val violations = mutableListOf<String>()
    val behavioralWarnings = mutableListOf<String>()
    val reviewItems = mutableListOf<String>()

    val sortedRules = activeRules.filter { it.enabled }.sortedBy { it.priority }
    val draftTradesIgnoredCount = allTrades.count { it.isDraft }
    val nonDraftTrades = allTrades.filter { !it.isDraft }

    val incompleteDataWarnings = mutableListOf<String>()
    val openedOnTargetDate = mutableListOf<TradeEntity>()
    val closedOnTargetDateWithValidNetResult = mutableListOf<TradeEntity>()
    var openTradesCount = 0

    for (trade in nonDraftTrades) {
      val entryDateKey =
        if (trade.entryDate > 0L) PersianUtils.formatLocalDateKey(trade.entryDate, timeZone) else null
      if (entryDateKey == targetDateKey) {
        openedOnTargetDate.add(trade)
      }

      val exitTs = trade.exitDate
      val hasValidExitTs = exitTs != null && exitTs > 0L
      val hasAnyClosureField = trade.netResult != null || trade.exitPrice != null

      if (!hasValidExitTs) {
        if (hasAnyClosureField) {
          incompleteDataWarnings.add(
            "معامله ${trade.symbol} دارای نتیجه یا قیمت خروج است اما تاریخ بسته شدن آن ثبت نشده و در سود/زیان محقق‌شده روزانه لحاظ نشد."
          )
        } else {
          openTradesCount++
        }
        continue
      }

      if (exitTs < trade.entryDate) {
        incompleteDataWarnings.add(
          "معامله ${trade.symbol} تاریخ بسته شدن زودتر از تاریخ ورود دارد؛ داده‌های زمان‌بندی این معامله ناسازگار است و در محاسبه روزانه لحاظ نشد."
        )
        continue
      }

      val exitDateKey = PersianUtils.formatLocalDateKey(exitTs, timeZone)
      if (exitDateKey == targetDateKey) {
        val net = trade.netResult
        if (net != null && net.isFinite()) {
          closedOnTargetDateWithValidNetResult.add(trade)
        } else {
          incompleteDataWarnings.add(
            "معامله ${trade.symbol} در تاریخ $targetDateKey بسته شده اما سود/زیان خالص تحقق‌یافته (netResult) آن ثبت نشده یا نامعتبر است."
          )
        }
      }
    }

    val consecutiveLosses = countTrailingLosses(nonDraftTrades)

    // Multi-currency homogeneity validation before summing daily monetary P&L
    val normalizedExpectedCurrency = baseCurrency.trim().uppercase()
    val normalizedSnapshotCurrency = snapshotBaseCurrency?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
    val tradeCurrenciesToday =
      closedOnTargetDateWithValidNetResult.map { it.baseCurrency.trim().uppercase() }
    val hasBlankTradeCurrency = tradeCurrenciesToday.any { it.isEmpty() }
    val distinctNonBlankTradeCurrencies = tradeCurrenciesToday.filter { it.isNotEmpty() }.distinct()
    val hasSnapshotCurrencyConflict =
      normalizedSnapshotCurrency != null &&
        normalizedExpectedCurrency.isNotEmpty() &&
        normalizedSnapshotCurrency != normalizedExpectedCurrency
    val hasTradeCurrencyConflict =
      distinctNonBlankTradeCurrencies.size > 1 ||
        (normalizedExpectedCurrency.isNotEmpty() &&
          distinctNonBlankTradeCurrencies.any { it != normalizedExpectedCurrency })
    val isCurrencyConsistent =
      normalizedExpectedCurrency.isNotEmpty() &&
        !hasBlankTradeCurrency &&
        !hasSnapshotCurrencyConflict &&
        !hasTradeCurrencyConflict

    if (!isCurrencyConsistent) {
      val currencyDetails =
        buildString {
          if (normalizedExpectedCurrency.isEmpty()) {
            append("ارز پایه حساب مشخص نیست.")
          } else if (hasBlankTradeCurrency) {
            append("برخی از معاملات بسته‌شده امروز فاقد ارز پایه ثبت‌شده هستند.")
          } else {
            val found =
              (listOfNotNull(normalizedExpectedCurrency.takeIf { it.isNotEmpty() }, normalizedSnapshotCurrency) +
                distinctNonBlankTradeCurrencies)
                .distinct()
                .joinToString(" / ")
            append("ناسازگاری ارز پایه ($found) شناسایی شد.")
          }
          append(" برای جلوگیری از جمع گمراه‌کننده مبالغ، سود/زیان روزانه و پیش‌بینی ریسک محاسبه نشد.")
        }
      incompleteDataWarnings.add(currencyDetails)
    }

    // Realized daily P&L: sum of netResult only when currencies are homogeneous and valid
    val dailyNetPnL: Double? =
      if (isCurrencyConsistent) closedOnTargetDateWithValidNetResult.sumOf { it.netResult!! } else null
    val realizedDailyLossAmount: Double? =
      dailyNetPnL?.let { max(0.0, -it) }

    val equityStatus =
      when {
        dayStartEquity == null ->
          if (isStartingEquityConfirmed) StartingEquityStatus.INVALID else StartingEquityStatus.MISSING
        !dayStartEquity.isFinite() || dayStartEquity <= 0.0 -> StartingEquityStatus.INVALID
        !isStartingEquityConfirmed -> StartingEquityStatus.UNCONFIRMED
        else -> StartingEquityStatus.CONFIRMED_VALID
      }
    val hasValidConfirmedEquity = equityStatus == StartingEquityStatus.CONFIRMED_VALID

    val dailyLossRule = sortedRules.firstOrNull { it.ruleType == "MAX_DAILY_LOSS_PCT" }
    val dailyMaxLossLimit = dailyLossRule?.ruleValue?.takeIf { it.isFinite() && it > 0.0 }

    val realizedDailyLossPercent: Double?
    var realizedDailyLossExceeded = false
    val remainingDailyLossAllowanceAmount: Double?
    val remainingDailyLossAllowancePercent: Double?

    if (hasValidConfirmedEquity && isCurrencyConsistent && dailyNetPnL != null && realizedDailyLossAmount != null) {
      val equity = dayStartEquity!!
      val lossPct = (realizedDailyLossAmount / equity) * 100.0
      realizedDailyLossPercent = lossPct

      if (dailyMaxLossLimit != null) {
        val maxLossAmount = equity * (dailyMaxLossLimit / 100.0)
        val remainingAmount = max(0.0, maxLossAmount + dailyNetPnL)
        remainingDailyLossAllowanceAmount = remainingAmount
        remainingDailyLossAllowancePercent = (remainingAmount / equity) * 100.0

        if (realizedDailyLossAmount > 0.0 && lossPct >= dailyMaxLossLimit - 1e-9) {
          realizedDailyLossExceeded = true
        }
      } else {
        remainingDailyLossAllowanceAmount = null
        remainingDailyLossAllowancePercent = null
      }
    } else {
      realizedDailyLossPercent = null
      remainingDailyLossAllowanceAmount = null
      remainingDailyLossAllowancePercent = null
      when (equityStatus) {
        StartingEquityStatus.INVALID ->
          reviewItems.add(
            "سرمایه شروع روز نامعتبر است (باید عددی متناهی و بزرگ‌تر از صفر باشد)؛ تا پیش از ثبت و تأیید مقدار معتبر، درصد زیان روزانه محاسبه نمی‌شود."
          )
        StartingEquityStatus.UNCONFIRMED,
        StartingEquityStatus.MISSING ->
          reviewItems.add(
            "سرمایه شروع روز برای تاریخ $targetDateKey وارد یا تأیید نشده است؛ برای محاسبه دقیق درصد زیان روزانه و ریسک پیش‌بینی‌شده، ابتدا سرمایه شروع روز را ثبت و تأیید کنید."
          )
        StartingEquityStatus.CONFIRMED_VALID -> Unit
      }
    }

    if (incompleteDataWarnings.isNotEmpty()) {
      reviewItems.addAll(incompleteDataWarnings)
    }

    // Validate planned numeric parameters & entry/stop-loss/target direction consistency
    val entryPrice = input.entryPrice
    val stopLossPrice = input.stopLossPrice
    val targetPrice = input.targetPrice
    val hasValidEntryPrice = entryPrice != null && entryPrice.isFinite() && entryPrice > 0.0
    val hasValidStopPrice = stopLossPrice != null && stopLossPrice.isFinite() && stopLossPrice > 0.0

    if (entryPrice == null) {
      reviewItems.add("قیمت ورود معامله وارد نشده است؛ برای بررسی جهت حد ضرر و نسبت ریسک به ریوارد باید قیمت ورود معتبر ثبت شود.")
    } else if (!hasValidEntryPrice) {
      reviewItems.add("قیمت ورود نامعتبر است؛ باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    }

    val isStopDirectionValid =
      if (hasValidEntryPrice && hasValidStopPrice) {
        when (input.direction) {
          TradeDirection.LONG -> stopLossPrice!! < entryPrice!!
          TradeDirection.SHORT -> stopLossPrice!! > entryPrice!!
        }
      } else {
        false
      }

    if (stopLossPrice == null) {
      reviewItems.add("قیمت حد ضرر مشخص وارد نشده است؛ بدون قیمت حد ضرر معتبر وضعیت آمادگی کامل (READY) صادر نمی‌شود.")
    } else if (!hasValidStopPrice) {
      reviewItems.add("قیمت حد ضرر نامعتبر است؛ باید عددی متناهی و بزرگ‌تر از صفر باشد.")
    } else if (hasValidEntryPrice && !isStopDirectionValid) {
      val dirWarning =
        when (input.direction) {
          TradeDirection.LONG -> "حد ضرر در معامله خرید (Long) باید پایین‌تر از قیمت ورود باشد."
          TradeDirection.SHORT -> "حد ضرر در معامله فروش (Short) باید بالاتر از قیمت ورود باشد."
        }
      reviewItems.add(dirWarning)
    }

    if (targetPrice != null) {
      if (!targetPrice.isFinite() || targetPrice <= 0.0) {
        reviewItems.add("قیمت حد سود نامعتبر است؛ باید عددی متناهی و بزرگ‌تر از صفر باشد.")
      } else if (hasValidEntryPrice) {
        val isTargetDirectionValid =
          when (input.direction) {
            TradeDirection.LONG -> targetPrice > entryPrice!!
            TradeDirection.SHORT -> targetPrice < entryPrice!!
          }
        if (!isTargetDirectionValid) {
          val dirWarning =
            when (input.direction) {
              TradeDirection.LONG -> "حد سود در معامله خرید (Long) باید بالاتر از قیمت ورود باشد."
              TradeDirection.SHORT -> "حد سود در معامله فروش (Short) باید پایین‌تر از قیمت ورود باشد."
            }
          reviewItems.add(dirWarning)
        }
      }
    }

    val plannedRiskPct = input.plannedRiskPercent
    if (plannedRiskPct != null && (!plannedRiskPct.isFinite() || plannedRiskPct <= 0.0 || plannedRiskPct > 100.0)) {
      reviewItems.add("درصد ریسک برنامه‌ریزی‌شده نامعتبر است؛ باید عددی متناهی بین ۰ تا ۱۰۰ باشد.")
    }

    val hasRequireStopLossRule = sortedRules.any { it.ruleType == "REQUIRE_STOP_LOSS" }
    for (rule in sortedRules) {
      when (rule.ruleType) {
        "MAX_RISK_PCT" -> {
          val limit = rule.ruleValue?.takeIf { it.isFinite() && it > 0.0 } ?: continue
          if (plannedRiskPct != null && plannedRiskPct.isFinite() && plannedRiskPct > 0.0 && plannedRiskPct > limit) {
            violations.add(
              "${rule.name}: ریسک برنامه‌ریزی‌شده (${String.format(Locale.US, "%.2f", plannedRiskPct)}٪) از سقف ${limit}٪ بیشتر است."
            )
          }
        }
        "MIN_RR" -> {
          val minRR = rule.ruleValue?.takeIf { it.isFinite() && it > 0.0 } ?: continue
          val plannedRR = input.plannedRR
          if (plannedRR != null && plannedRR.isFinite() && plannedRR > 0.0 && plannedRR < minRR) {
            violations.add(
              "${rule.name}: نسبت R:R (${String.format(Locale.US, "%.2f", plannedRR)}) کمتر از حداقل ${minRR} است."
            )
          }
        }
        "REQUIRE_STOP_LOSS" -> {
          if (input.hasDefinedStopLoss == ChecklistResponse.NO) {
            violations.add("${rule.name}: حد ضرر مشخص تعریف نشده است.")
          }
        }
        "MAX_DAILY_TRADES" -> {
          val maxTrades = rule.ruleValue?.toInt() ?: continue
          if (openedOnTargetDate.size >= maxTrades) {
            violations.add(
              "${rule.name}: تعداد معاملات بازشده در تاریخ $targetDateKey به سقف مجاز ($maxTrades) رسیده است."
            )
          }
        }
        "MAX_CONSECUTIVE_LOSSES" -> {
          val maxLosses = rule.ruleValue?.toInt() ?: continue
          if (consecutiveLosses >= maxLosses) {
            violations.add(
              "${rule.name}: پس از $consecutiveLosses ضرر پیاپی، ورود جدید نیاز به توقف و بازبینی دارد."
            )
          }
        }
        "MAX_DAILY_LOSS_PCT" -> {
          val maxLossLimit = rule.ruleValue?.takeIf { it.isFinite() && it > 0.0 } ?: continue
          if (hasValidConfirmedEquity && isCurrencyConsistent && realizedDailyLossExceeded && realizedDailyLossPercent != null) {
            violations.add(
              "${rule.name}: زیان خالص محقق‌شده امروز (${String.format(Locale.US, "%.2f", realizedDailyLossPercent)}٪) به سقف مجاز روزانه (${maxLossLimit}٪) رسیده یا از آن فراتر رفته است."
            )
          }
        }
      }
    }

    // Separate hypothetical projection for proposed new trade reaching stop-loss
    var plannedRiskAmount: Double? = null
    var projectedDayPnL: Double? = null
    var projectedDailyLossPercent: Double? = null
    var projectedExceedsDailyLimit = false
    var projectedWarningMessage: String? = null

    if (hasValidConfirmedEquity &&
      isCurrencyConsistent &&
      dailyNetPnL != null &&
      plannedRiskPct != null &&
      plannedRiskPct.isFinite() &&
      plannedRiskPct > 0.0 &&
      plannedRiskPct <= 100.0
    ) {
      val equity = dayStartEquity!!
      val riskAmt = equity * (plannedRiskPct / 100.0)
      val projPnL = dailyNetPnL - riskAmt
      val projLossPct = (max(0.0, -projPnL) / equity) * 100.0

      plannedRiskAmount = riskAmt
      projectedDayPnL = projPnL
      projectedDailyLossPercent = projLossPct

      if (dailyMaxLossLimit != null && projLossPct > dailyMaxLossLimit + 1e-9) {
        projectedExceedsDailyLimit = true
        projectedWarningMessage =
          "هشدار فرضی: در صورت فعال شدن حد ضرر این معامله، زیان روزانه به ${String.format(Locale.US, "%.2f", projLossPct)}٪ می‌رسد و از سقف مجاز روزانه (${dailyMaxLossLimit}٪) عبور خواهد کرد (این مورد پیش‌بینی فرضی است و نقض قطعی محسوب نمی‌شود)."
        reviewItems.add(projectedWarningMessage)
      }
    }

    // Behavioral flags (require explicit confirmation; UNKNOWN prevents READY)
    when (input.recoveringPreviousLoss) {
      ChecklistResponse.YES -> behavioralWarnings.add("نشانه تلاش برای جبران ضرر قبلی (احتمال معامله انتقامی)")
      ChecklistResponse.UNKNOWN -> reviewItems.add("پرسش «تلاش برای جبران ضرر قبلی» هنوز پاسخ داده نشده است")
      ChecklistResponse.NO -> Unit
    }
    when (input.chasingRecentMove) {
      ChecklistResponse.YES -> behavioralWarnings.add("انگیزه ورود صرفاً بر اساس حرکت سریع اخیر قیمت (احتمال FOMO)")
      ChecklistResponse.UNKNOWN -> reviewItems.add("پرسش «تعقیب حرکت سریع قیمت» هنوز پاسخ داده نشده است")
      ChecklistResponse.NO -> Unit
    }
    when (input.calmEmotionalState) {
      ChecklistResponse.NO -> behavioralWarnings.add("وضعیت احساسی فعلی برای تصمیم‌گیری آرام مناسب گزارش نشده است")
      ChecklistResponse.UNKNOWN -> reviewItems.add("وضعیت احساسی فعلی در چک‌لیست هنوز تأیید نشده است")
      ChecklistResponse.YES -> Unit
    }
    when (input.outsideDailyPlan) {
      ChecklistResponse.YES -> behavioralWarnings.add("این معامله خارج از برنامه روزانه طراحی شده است")
      ChecklistResponse.UNKNOWN -> reviewItems.add("پرسش «خارج از برنامه روزانه» هنوز پاسخ داده نشده است")
      ChecklistResponse.NO -> Unit
    }

    // Analytical / Devil's Advocate checks (require explicit YES; NO or UNKNOWN prevents READY)
    when (input.hasDefinedStopLoss) {
      ChecklistResponse.UNKNOWN -> reviewItems.add("تعریف حد ضرر در چک‌لیست هنوز پاسخ داده نشده است")
      ChecklistResponse.NO ->
        if (!hasRequireStopLossRule) {
          reviewItems.add("معامله بدون تعریف حد ضرر در چک‌لیست ثبت شده است")
        }
      ChecklistResponse.YES -> Unit
    }
    when (input.sizeMatchesCapital) {
      ChecklistResponse.NO -> reviewItems.add("حجم معامله با سرمایه و بودجه ریسک هماهنگ نیست")
      ChecklistResponse.UNKNOWN -> reviewItems.add("تناسب حجم معامله با سرمایه هنوز تأیید نشده است")
      ChecklistResponse.YES -> Unit
    }
    when (input.checkedOpposingEvidence) {
      ChecklistResponse.NO -> reviewItems.add("شواهد مخالف فرضیه ورود بررسی نشده است")
      ChecklistResponse.UNKNOWN -> reviewItems.add("بررسی شواهد مخالف هنوز پاسخ داده نشده است")
      ChecklistResponse.YES ->
        if (input.opposingEvidence.isBlank()) {
          reviewItems.add("متن شواهد مخالف فرضیه ورود هنوز ثبت نشده است")
        }
    }
    when (input.alignsWithStrategy) {
      ChecklistResponse.NO -> reviewItems.add("هم‌راستایی کامل با استراتژی مکتوب تأیید نشده است")
      ChecklistResponse.UNKNOWN -> reviewItems.add("پرسش هم‌راستایی با استراتژی مکتوب هنوز پاسخ داده نشده است")
      ChecklistResponse.YES -> Unit
    }
    if (input.whyFail.isBlank() || input.invalidationCriteria.isBlank()) {
      reviewItems.add("دلیل شکست احتمالی یا شرط ابطال در بخش وکیل شیطان تکمیل نشده است")
    }

    val status =
      when {
        violations.isNotEmpty() -> ReadinessStatus.RULE_VIOLATION
        behavioralWarnings.isNotEmpty() -> ReadinessStatus.BEHAVIORAL_WARNING
        reviewItems.isNotEmpty() -> ReadinessStatus.NEEDS_REVIEW
        else -> ReadinessStatus.READY
      }

    val allReasons = violations + behavioralWarnings + reviewItems
    val dailyRisk =
      DailyRiskEvaluation(
        tradingDateKey = targetDateKey,
        startingEquity = dayStartEquity,
        startingEquityStatus = equityStatus,
        baseCurrency = baseCurrency,
        dailyMaxLossLimitPercent = dailyMaxLossLimit,
        realizedDailyNetPnL = dailyNetPnL,
        realizedDailyLossAmount = realizedDailyLossAmount,
        realizedDailyLossPercent = realizedDailyLossPercent,
        realizedDailyLossExceeded = realizedDailyLossExceeded,
        remainingDailyLossAllowanceAmount = remainingDailyLossAllowanceAmount,
        remainingDailyLossAllowancePercent = remainingDailyLossAllowancePercent,
        closedTradesCountToday = if (isCurrencyConsistent) closedOnTargetDateWithValidNetResult.size else 0,
        openedTradesCountToday = openedOnTargetDate.size,
        openTradesCount = openTradesCount,
        draftTradesIgnoredCount = draftTradesIgnoredCount,
        incompleteDataWarnings = incompleteDataWarnings,
        isCurrencyConsistent = isCurrencyConsistent,
        plannedRiskAmount = plannedRiskAmount,
        projectedDayPnL = projectedDayPnL,
        projectedDailyLossPercent = projectedDailyLossPercent,
        projectedExceedsDailyLimit = projectedExceedsDailyLimit,
        projectedWarningMessage = projectedWarningMessage,
      )

    return ReadinessEvaluationResult(
      status = status,
      reasons =
        allReasons.ifEmpty {
          listOf("تمام بررسی‌های پیش از معامله، حد ضرر، سرمایه شروع روز و وکیل شیطان تکمیل و با قوانین شخصی شما هم‌راستاست.")
        },
      violatedRuleNames = violations,
      dailyRisk = dailyRisk,
    )
  }

  private fun countTrailingLosses(nonDraftTrades: List<TradeEntity>): Int {
    val closed =
      nonDraftTrades
        .filter { !it.isDraft && it.netResult != null && it.netResult.isFinite() }
        .sortedByDescending { it.exitDate ?: it.entryDate }
    var count = 0
    for (t in closed) {
      if ((t.netResult ?: 0.0) < 0.0) count++ else break
    }
    return count
  }
}

data class TiltSignal(
  val title: String,
  val evidenceDescription: String,
  val severityLevel: String, // بالا، متوسط
)

data class TiltEvaluationReport(
  val hasTiltWarning: Boolean,
  val signals: List<TiltSignal>,
  val recommendedCooldownMinutes: Int,
  val summaryText: String,
)

class TiltDetectorEngine {

  fun evaluateTilt(
    trades: List<TradeEntity>,
    maxConsecutiveLossesThreshold: Int,
    maxDailyTradesThreshold: Int,
    defaultCooldownMinutes: Int,
  ): TiltEvaluationReport {
    val finalized = trades.filter { !it.isDraft }.sortedByDescending { it.exitDate ?: it.entryDate }
    if (finalized.isEmpty()) {
      return TiltEvaluationReport(
        hasTiltWarning = false,
        signals = emptyList(),
        recommendedCooldownMinutes = defaultCooldownMinutes,
        summaryText = "هنوز معامله ثبت‌شده‌ای برای بررسی الگوهای فشار رفتاری وجود ندارد.",
      )
    }

    val signals = mutableListOf<TiltSignal>()

    // 1. Consecutive losses
    var trailingLosses = 0
    for (t in finalized) {
      val net = t.netResult?.takeIf { it.isFinite() } ?: break
      if (net < 0.0) trailingLosses++ else break
    }
    if (trailingLosses >= maxConsecutiveLossesThreshold) {
      signals.add(
        TiltSignal(
          title = "توالی ضررهای پیاپی",
          evidenceDescription =
            "در $trailingLosses معامله متوالی اخیر نتیجه منفی ثبت شده است (آستانه تنظیم‌شده: $maxConsecutiveLossesThreshold).",
          severityLevel = "بالا",
        )
      )
    }

    // 2. Sudden position size or risk spike
    val withRisk =
      finalized.mapNotNull { it.riskPercentage?.takeIf { r -> r.isFinite() && r > 0.0 && r <= 100.0 } }
    if (withRisk.size >= 4) {
      val latestRisk = withRisk.first()
      val priorAvg = withRisk.drop(1).take(5).average()
      if (priorAvg > 0.0 && latestRisk >= priorAvg * 1.6) {
        signals.add(
          TiltSignal(
            title = "افزایش ناگهانی ریسک معامله",
            evidenceDescription =
              "درصد ریسک آخرین معامله (${String.format("%.1f", latestRisk)}٪) بیش از ۱.۶ برابر میانگین معاملات قبلی (${String.format("%.1f", priorAvg)}٪) بوده است.",
            severityLevel = "بالا",
          )
        )
      }
    }

    // 3. Repeated explicit rule violations in last 5 trades (UNKNOWN is excluded)
    val recentFive = finalized.take(5)
    val violationsCount = recentFive.count { it.resolvedRuleAdherenceStatus() == RuleAdherenceStatus.VIOLATED }
    if (violationsCount >= 2) {
      signals.add(
        TiltSignal(
          title = "تکرار نقض قوانین شخصی",
          evidenceDescription =
            "در ${recentFive.size} معامله اخیر، $violationsCount مورد نقض قانون شخصی ثبت شده است.",
          severityLevel = "بالا",
        )
      )
    }

    // 4. Today's trading frequency in local calendar day
    val todayKey = PersianUtils.todayLocalDateKey()
    val todayTrades =
      finalized.filter { t ->
        PersianUtils.formatLocalDateKey(t.entryDate) == todayKey
      }
    if (todayTrades.size >= maxDailyTradesThreshold) {
      signals.add(
        TiltSignal(
          title = "افزایش تعداد معاملات روزانه",
          evidenceDescription =
            "امروز ${todayTrades.size} معامله ثبت شده که به سقف روزانه شما ($maxDailyTradesThreshold) رسیده یا از آن عبور کرده است.",
          severityLevel = "متوسط",
        )
      )
    }

    // 5. Self-reported distressed emotional state
    val distressedStates = setOf("عصبانی / انتقامی", "ترس از جاماندن (FOMO)", "مضطرب", "خسته")
    val recentDistress = finalized.take(3).count { it.emotionalState in distressedStates }
    if (recentDistress >= 1) {
      signals.add(
        TiltSignal(
          title = "ثبت حالت هیجانی پرتنش در معاملات اخیر",
          evidenceDescription =
            "در گزارش‌های اخیر خود وضعیت هیجانی پرتنش یا خستگی تصمیم ثبت کرده‌اید.",
          severityLevel = "متوسط",
        )
      )
    }

    val summary =
      if (signals.isEmpty()) {
        "در سوابق معاملاتی اخیر نشانه قابل‌توجهی از تیلت یا تشدید تکانشگری مشاهده نشد."
      } else {
        "بر اساس سوابق ثبت‌شده، ${signals.size} نشانه رفتاری قابل‌توضیح مشاهده شد. تریدپاز ذهن‌خوانی نمی‌کند، اما این الگوها نشان می‌دهند یک وقفه کوتاه می‌تواند به بازبینی شفاف‌تر کمک کند."
      }

    return TiltEvaluationReport(
      hasTiltWarning = signals.isNotEmpty(),
      signals = signals,
      recommendedCooldownMinutes = defaultCooldownMinutes,
      summaryText = summary,
    )
  }
}
