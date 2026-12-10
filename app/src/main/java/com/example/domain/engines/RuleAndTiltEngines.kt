package com.example.domain.engines

import com.example.data.entities.TradeEntity
import com.example.data.entities.TradingRuleEntity
import java.util.Calendar

enum class ReadinessStatus(val labelFa: String) {
  READY("آمادگی مناسب"),
  NEEDS_REVIEW("نیازمند بررسی بیشتر"),
  BEHAVIORAL_WARNING("هشدار رفتاری"),
  RULE_VIOLATION("مغایرت با قوانین شخصی"),
}

data class PreTradeChecklistInput(
  val chasingRecentMove: Boolean = false,
  val recoveringPreviousLoss: Boolean = false,
  val hasDefinedStopLoss: Boolean = true,
  val sizeMatchesCapital: Boolean = true,
  val checkedOpposingEvidence: Boolean = true,
  val alignsWithStrategy: Boolean = true,
  val calmEmotionalState: Boolean = true,
  val outsideDailyPlan: Boolean = false,
  val plannedRiskPercent: Double? = null,
  val plannedRR: Double? = null,
  val whySucceed: String = "",
  val whyFail: String = "",
  val opposingEvidence: String = "",
  val invalidationCriteria: String = "",
  val worstPlausibleOutcome: String = "",
)

data class ReadinessEvaluationResult(
  val status: ReadinessStatus,
  val reasons: List<String>,
  val violatedRuleNames: List<String>,
)

class RuleEvaluationEngine {

  fun evaluatePreTrade(
    input: PreTradeChecklistInput,
    activeRules: List<TradingRuleEntity>,
    todayTrades: List<TradeEntity>,
    recentClosedTrades: List<TradeEntity>,
  ): ReadinessEvaluationResult {
    val violations = mutableListOf<String>()
    val behavioralWarnings = mutableListOf<String>()
    val reviewItems = mutableListOf<String>()

    // Evaluate against active personal rules
    val sortedRules = activeRules.filter { it.enabled }.sortedBy { it.priority }
    val consecutiveLosses = countTrailingLosses(recentClosedTrades)
    val todayNetLoss =
      todayTrades.filter { !it.isDraft }.sumOf { it.netResult ?: 0.0 }

    for (rule in sortedRules) {
      when (rule.ruleType) {
        "MAX_RISK_PCT" -> {
          val limit = rule.ruleValue ?: continue
          if (input.plannedRiskPercent != null && input.plannedRiskPercent > limit) {
            violations.add("${rule.name}: ریسک برنامه‌ریزی‌شده (${input.plannedRiskPercent}٪) از سقف ${limit}٪ بیشتر است.")
          }
        }
        "MIN_RR" -> {
          val minRR = rule.ruleValue ?: continue
          if (input.plannedRR != null && input.plannedRR < minRR) {
            violations.add("${rule.name}: نسبت R:R (${String.format("%.2f", input.plannedRR)}) کمتر از حداقل ${minRR} است.")
          }
        }
        "REQUIRE_STOP_LOSS" -> {
          if (!input.hasDefinedStopLoss) {
            violations.add("${rule.name}: حد ضرر مشخص تعریف نشده است.")
          }
        }
        "MAX_DAILY_TRADES" -> {
          val maxTrades = rule.ruleValue?.toInt() ?: continue
          if (todayTrades.count { !it.isDraft } >= maxTrades) {
            violations.add("${rule.name}: تعداد معاملات امروز به سقف مجاز ($maxTrades) رسیده است.")
          }
        }
        "MAX_CONSECUTIVE_LOSSES" -> {
          val maxLosses = rule.ruleValue?.toInt() ?: continue
          if (consecutiveLosses >= maxLosses) {
            violations.add("${rule.name}: پس از $consecutiveLosses ضرر پیاپی، ورود جدید نیاز به توقف و بازبینی دارد.")
          }
        }
        "MAX_DAILY_LOSS_PCT" -> {
          val maxLossLimit = rule.ruleValue ?: continue
          // Approximate using recorded daily risk pct losses when balance isn't fixed
          val todayLossRiskPct =
            todayTrades
              .filter { !it.isDraft && (it.netResult ?: 0.0) < 0.0 }
              .sumOf { it.riskPercentage ?: 0.0 }
          if (todayLossRiskPct >= maxLossLimit && todayNetLoss < 0.0) {
            violations.add("${rule.name}: مجموع ریسک زیان‌های امروز به سقف روزانه (${maxLossLimit}٪) رسیده است.")
          }
        }
      }
    }

    // Behavioral flags
    if (input.recoveringPreviousLoss) {
      behavioralWarnings.add("نشانه تلاش برای جبران ضرر قبلی (احتمال معامله انتقامی)")
    }
    if (input.chasingRecentMove) {
      behavioralWarnings.add("انگیزه ورود صرفاً بر اساس حرکت سریع اخیر قیمت (احتمال FOMO)")
    }
    if (!input.calmEmotionalState) {
      behavioralWarnings.add("وضعیت احساسی فعلی برای تصمیم‌گیری آرام مناسب گزارش نشده است")
    }
    if (input.outsideDailyPlan) {
      behavioralWarnings.add("این معامله خارج از برنامه روزانه طراحی شده است")
    }

    // Analytical / Devil's Advocate checks
    if (!input.sizeMatchesCapital) {
      reviewItems.add("حجم معامله با سرمایه و بودجه ریسک هماهنگ نیست")
    }
    if (!input.checkedOpposingEvidence || input.opposingEvidence.isBlank()) {
      reviewItems.add("شواهد مخالف فرضیه ورود هنوز ثبت یا بررسی نشده است")
    }
    if (!input.alignsWithStrategy) {
      reviewItems.add("هم‌راستایی کامل با استراتژی مکتوب تأیید نشده است")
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
    return ReadinessEvaluationResult(
      status = status,
      reasons =
        allReasons.ifEmpty {
          listOf("تمام بررسی‌های پیش از معامله، حد ضرر و وکیل شیطان تکمیل و با قوانین شخصی شما هم‌راستاست.")
        },
      violatedRuleNames = violations,
    )
  }

  private fun countTrailingLosses(sortedDescOrAny: List<TradeEntity>): Int {
    val closed = sortedDescOrAny.filter { !it.isDraft && it.netResult != null }.sortedByDescending { it.entryDate }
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
    val finalized = trades.filter { !it.isDraft }.sortedByDescending { it.entryDate }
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
      val net = t.netResult ?: break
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
    val withRisk = finalized.mapNotNull { it.riskPercentage }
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

    // 3. Repeated rule violations in last 5 trades
    val recentFive = finalized.take(5)
    val violationsCount = recentFive.count { !it.ruleAdherence }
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

    // 4. Today's trading frequency
    val cal = Calendar.getInstance()
    val todayYear = cal.get(Calendar.YEAR)
    val todayDay = cal.get(Calendar.DAY_OF_YEAR)
    val todayTrades =
      finalized.filter { t ->
        cal.timeInMillis = t.entryDate
        cal.get(Calendar.YEAR) == todayYear && cal.get(Calendar.DAY_OF_YEAR) == todayDay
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
