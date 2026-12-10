package com.example.domain.engines

import com.example.core.content.BehavioralDimension
import com.example.core.content.ContentRepository
import com.example.core.content.ScoringBand
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.BehavioralIndicatorEntity
import com.example.data.entities.TradeEntity
import kotlin.math.roundToInt

data class DimensionScoreResult(
  val dimension: BehavioralDimension,
  val score: Int?, // 0..100 (higher = healthier discipline)
  val selfReportScore: Int?,
  val observedTradeScore: Int?,
  val evidenceCount: Int,
  val calculationExplanation: String,
  val recommendedConceptIds: List<String>,
)

data class DisciplineScoreSummary(
  val score: Int?, // null when insufficient data
  val hasSufficientData: Boolean,
  val statusMessage: String,
  val periodLabel: String,
  val contributingAssessments: Int,
  val contributingTrades: Int,
  val assessmentSubscore: Int?,
  val ruleAdherenceSubscore: Int?,
  val riskDisciplineSubscore: Int?,
  val improvingFactors: List<String>,
  val reducingFactors: List<String>,
  val explanationText: String,
)

class ScoringEngine(private val contentRepository: ContentRepository) {

  fun calculateNormalizedRiskPercent(answerValues: List<Int>): Double {
    if (answerValues.isEmpty()) return 0.0
    val sum = answerValues.sumOf { it.coerceIn(0, 4) }
    return (sum.toDouble() / (4.0 * answerValues.size)) * 100.0
  }

  fun findBandForScore(riskPercent: Double): ScoringBand {
    val bands = contentRepository.getScoringRules().assessmentDesign.scoring.suggestedBands
    val rounded = riskPercent.roundToInt().coerceIn(0, 100)
    return bands.firstOrNull { rounded in it.min..it.max }
      ?: ScoringBand(
        min = 0,
        max = 100,
        labelFa = "نیازمند بررسی",
        interpretationFa = "امتیاز ثبت شد.",
      )
  }

  fun computeAssessmentIndicators(
    assessmentId: String,
    answers: List<AssessmentAnswerEntity>,
    now: Long,
  ): List<BehavioralIndicatorEntity> {
    if (answers.isEmpty()) return emptyList()
    return answers
      .groupBy { it.conceptId }
      .map { (conceptId, group) ->
        val riskPct = calculateNormalizedRiskPercent(group.map { it.answerValue })
        val band = findBandForScore(riskPct)
        BehavioralIndicatorEntity(
          id = "${assessmentId}_$conceptId",
          assessmentId = assessmentId,
          conceptId = conceptId,
          score = riskPct,
          evidenceCount = group.size,
          bandLabel = band.labelFa,
          createdAt = now,
        )
      }
      .sortedByDescending { it.score }
  }

  fun computeDimensionProfiles(
    answers: List<AssessmentAnswerEntity>,
    trades: List<TradeEntity>,
    defaultRiskLimitPct: Double,
  ): List<DimensionScoreResult> {
    val finalizedTrades = trades.filter { !it.isDraft }
    return BehavioralDimension.entries.map { dim ->
      val relevantAnswers = answers.filter { it.conceptId in dim.conceptIds }
      val selfScore =
        if (relevantAnswers.isNotEmpty()) {
          val riskPct = calculateNormalizedRiskPercent(relevantAnswers.map { it.answerValue })
          (100.0 - riskPct).roundToInt().coerceIn(0, 100)
        } else {
          null
        }

      val observedScore = computeObservedDimensionScore(dim, finalizedTrades, defaultRiskLimitPct)
      val combinedScore =
        when {
          selfScore != null && observedScore != null ->
            ((selfScore * 0.55) + (observedScore * 0.45)).roundToInt().coerceIn(0, 100)
          selfScore != null -> selfScore
          observedScore != null -> observedScore
          else -> null
        }

      val evidenceCount = relevantAnswers.size + if (observedScore != null) finalizedTrades.size else 0
      val explanation = buildString {
        append("فرمول خودارزیابی: ۱۰۰ منهای درصد فراوانی رفتار پرریسک در مفاهیم مرتبط.")
        if (selfScore != null) append(" خودارزیابی (${relevantAnswers.size} پاسخ): $selfScore٪.")
        if (observedScore != null) append(" مشاهده در ژورنال (${finalizedTrades.size} معامله): $observedScore٪.")
        if (combinedScore == null) append(" هنوز داده‌ای برای این بُعد ثبت نشده است.")
      }

      DimensionScoreResult(
        dimension = dim,
        score = combinedScore,
        selfReportScore = selfScore,
        observedTradeScore = observedScore,
        evidenceCount = evidenceCount,
        calculationExplanation = explanation,
        recommendedConceptIds = dim.conceptIds.take(3),
      )
    }
  }

  private fun computeObservedDimensionScore(
    dim: BehavioralDimension,
    finalizedTrades: List<TradeEntity>,
    defaultRiskLimitPct: Double,
  ): Int? {
    if (finalizedTrades.isEmpty()) return null
    return when (dim) {
      BehavioralDimension.RISK_DISCIPLINE -> {
        val withStop = finalizedTrades.count { it.stopLoss != null && it.stopLoss > 0 }
        val withinRisk =
          finalizedTrades.count {
            it.riskPercentage == null || it.riskPercentage <= defaultRiskLimitPct * 1.1
          }
        (((withStop.toDouble() / finalizedTrades.size) * 50.0) +
            ((withinRisk.toDouble() / finalizedTrades.size) * 50.0))
          .roundToInt()
          .coerceIn(0, 100)
      }
      BehavioralDimension.STRATEGY_ADHERENCE -> {
        val adhered = finalizedTrades.count { it.ruleAdherence }
        ((adhered.toDouble() / finalizedTrades.size) * 100.0).roundToInt().coerceIn(0, 100)
      }
      BehavioralDimension.EMOTIONAL_CONTROL -> {
        val calmStates = setOf("آرام و متمرکز", "خنثی", "منضبط")
        val calmCount = finalizedTrades.count { it.emotionalState in calmStates }
        ((calmCount.toDouble() / finalizedTrades.size) * 100.0).roundToInt().coerceIn(0, 100)
      }
      BehavioralDimension.LOSS_RESPONSE -> {
        val sorted = finalizedTrades.sortedBy { it.entryDate }
        var lossCount = 0
        var disciplinedAfterLoss = 0
        for (i in 0 until sorted.size - 1) {
          val net = sorted[i].netResult ?: continue
          if (net < 0) {
            lossCount++
            val next = sorted[i + 1]
            val prevRisk = sorted[i].riskPercentage ?: defaultRiskLimitPct
            val nextRisk = next.riskPercentage ?: prevRisk
            if (next.ruleAdherence && nextRisk <= prevRisk * 1.25) {
              disciplinedAfterLoss++
            }
          }
        }
        if (lossCount == 0) null
        else ((disciplinedAfterLoss.toDouble() / lossCount) * 100.0).roundToInt().coerceIn(0, 100)
      }
      BehavioralDimension.DECISION_CONSISTENCY -> {
        val documented = finalizedTrades.count { it.entryRationale.isNotBlank() }
        ((documented.toDouble() / finalizedTrades.size) * 100.0).roundToInt().coerceIn(0, 100)
      }
      else -> null
    }
  }

  fun computeDisciplineScore(
    assessments: List<BehavioralAssessmentEntity>,
    answers: List<AssessmentAnswerEntity>,
    trades: List<TradeEntity>,
    defaultRiskLimitPct: Double,
  ): DisciplineScoreSummary {
    val completedAssessments = assessments.filter { it.status == "COMPLETED" }
    val finalizedTrades = trades.filter { !it.isDraft }

    val hasSufficient = completedAssessments.isNotEmpty() || finalizedTrades.size >= 3
    if (!hasSufficient) {
      return DisciplineScoreSummary(
        score = null,
        hasSufficientData = false,
        statusMessage = "برای ارزیابی دقیق‌تر، اطلاعات بیشتری ثبت کنید.",
        periodLabel = "دوره فعلی (در انتظار ثبت حداقل ۱ آزمون یا ۳ معامله)",
        contributingAssessments = completedAssessments.size,
        contributingTrades = finalizedTrades.size,
        assessmentSubscore = null,
        ruleAdherenceSubscore = null,
        riskDisciplineSubscore = null,
        improvingFactors = listOf("تکمیل اولین آزمون رفتاری در بخش ذهنیت", "ثبت حداقل ۳ معامله در ژورنال"),
        reducingFactors = emptyList(),
        explanationText =
          "تریدپاز هرگز امتیاز تصادفی یا ساختگی تولید نمی‌کند. پس از تکمیل حداقل یک ارزیابی رفتاری یا ثبت ۳ معامله نهایی‌شده، امتیاز شفاف انضباط محاسبه می‌شود.",
      )
    }

    val assessmentSubscore =
      if (completedAssessments.isNotEmpty()) {
        val recentAnswers =
          answers.filter { ans -> completedAssessments.any { it.id == ans.assessmentId } }
        val riskPct = calculateNormalizedRiskPercent(recentAnswers.map { it.answerValue })
        (100.0 - riskPct).roundToInt().coerceIn(0, 100)
      } else {
        null
      }

    val ruleAdherenceSubscore =
      if (finalizedTrades.isNotEmpty()) {
        val adhered = finalizedTrades.count { it.ruleAdherence }
        ((adhered.toDouble() / finalizedTrades.size) * 100.0).roundToInt().coerceIn(0, 100)
      } else {
        null
      }

    val riskDisciplineSubscore =
      if (finalizedTrades.isNotEmpty()) {
        val stopCount = finalizedTrades.count { it.stopLoss != null && it.stopLoss > 0.0 }
        val riskWithinLimit =
          finalizedTrades.count {
            it.riskPercentage == null || it.riskPercentage <= defaultRiskLimitPct
          }
        (((stopCount.toDouble() / finalizedTrades.size) * 50.0) +
            ((riskWithinLimit.toDouble() / finalizedTrades.size) * 50.0))
          .roundToInt()
          .coerceIn(0, 100)
      } else {
        null
      }

    val weightedComponents = mutableListOf<Pair<Double, Double>>()
    assessmentSubscore?.let { weightedComponents.add(it.toDouble() to 0.40) }
    ruleAdherenceSubscore?.let { weightedComponents.add(it.toDouble() to 0.35) }
    riskDisciplineSubscore?.let { weightedComponents.add(it.toDouble() to 0.25) }

    val totalWeight = weightedComponents.sumOf { it.second }.coerceAtLeast(1e-6)
    val finalScore =
      (weightedComponents.sumOf { it.first * it.second } / totalWeight)
        .roundToInt()
        .coerceIn(0, 100)

    val improving = mutableListOf<String>()
    val reducing = mutableListOf<String>()

    if ((ruleAdherenceSubscore ?: 0) >= 75) improving.add("پایبندی بالا به قوانین شخصی معامله‌گری")
    else if (ruleAdherenceSubscore != null && ruleAdherenceSubscore < 70) {
      reducing.add("تکرار نقض قوانین شخصی در معاملات ثبت‌شده")
    }

    if ((riskDisciplineSubscore ?: 0) >= 75) improving.add("تعریف حد ضرر و کنترل درصد ریسک")
    else if (riskDisciplineSubscore != null && riskDisciplineSubscore < 70) {
      reducing.add("نبود حد ضرر یا عبور از سقف ریسک مجاز")
    }

    if ((assessmentSubscore ?: 0) >= 70) improving.add("فراوانی پایین الگوهای پرریسک در خودارزیابی")
    else if (assessmentSubscore != null && assessmentSubscore < 60) {
      reducing.add("گزارش نشانه‌های پرتکرار سوگیری‌های رفتاری در آزمون‌ها")
    }

    val statusMsg =
      when {
        finalScore >= 75 -> "روند انضباط رفتاری مطلوب است"
        finalScore >= 50 -> "وضعیت متعادل با نقاط قابل بهبود"
        else -> "نیازمند بازبینی ساختارمند و مکث پیش از معامله"
      }

    return DisciplineScoreSummary(
      score = finalScore,
      hasSufficientData = true,
      statusMessage = statusMsg,
      periodLabel = "بر اساس کل سوابق معتبر ثبت‌شده",
      contributingAssessments = completedAssessments.size,
      contributingTrades = finalizedTrades.size,
      assessmentSubscore = assessmentSubscore,
      ruleAdherenceSubscore = ruleAdherenceSubscore,
      riskDisciplineSubscore = riskDisciplineSubscore,
      improvingFactors = improving,
      reducingFactors = reducing,
      explanationText =
        "این امتیاز از ترکیب وزن‌دار خودارزیابی‌های رفتاری (۴۰٪)، پایبندی به قوانین شخصی در ژورنال (۳۵٪) و انضباط حد ضرر و ریسک (۲۵٪) به دست می‌آید و جایگزین تشخیص بالینی نیست.",
    )
  }
}
