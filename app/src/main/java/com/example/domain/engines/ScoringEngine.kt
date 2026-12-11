package com.example.domain.engines

import com.example.core.content.BehavioralDimension
import com.example.core.content.ContentRepository
import com.example.core.content.ScoringBand
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.BehavioralIndicatorEntity
import com.example.data.entities.RuleAdherenceStatus
import com.example.data.entities.StopLossStatus
import com.example.data.entities.TradeEntity
import kotlin.math.roundToInt

enum class RiskDataState(val labelFa: String) {
  COMPLIANT("منطبق با سقف ریسک"),
  VIOLATION("عبور از سقف ریسک"),
  UNKNOWN("نامشخص / ثبت‌نشده"),
}

data class RiskAndStopLossCoverage(
  val totalRecordedTrades: Int,
  val evaluatedRiskTrades: Int,
  val unknownRiskTrades: Int,
  val compliantRiskTrades: Int,
  val violatedRiskTrades: Int,
  val riskDataCoveragePercent: Double,
  val riskCompliancePercent: Double?,
  val evaluatedStopLossTrades: Int,
  val unknownStopLossTrades: Int,
  val definedStopLossTrades: Int,
  val noStopLossTrades: Int,
  val stopLossDataCoveragePercent: Double,
  val stopLossCompliancePercent: Double?,
  val dataCoverageMessage: String,
)

data class DimensionScoreResult(
  val dimension: BehavioralDimension,
  val score: Int?, // 0..100 (higher = healthier discipline)
  val selfReportScore: Int?,
  val observedTradeScore: Int?,
  val evidenceCount: Int,
  val selfReportEvidenceCount: Int = 0,
  val observedEvidenceCount: Int = 0,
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
  val totalRecordedTrades: Int = 0,
  val evaluatedRiskTrades: Int = 0,
  val unknownRiskTrades: Int = 0,
  val compliantRiskTrades: Int = 0,
  val violatedRiskTrades: Int = 0,
  val riskDataCoveragePercent: Double = 0.0,
  val riskCompliancePercent: Double? = null,
  val evaluatedStopLossTrades: Int = 0,
  val unknownStopLossTrades: Int = 0,
  val definedStopLossTrades: Int = 0,
  val noStopLossTrades: Int = 0,
  val stopLossDataCoveragePercent: Double = 0.0,
  val stopLossCompliancePercent: Double? = null,
  val evaluatedRuleTrades: Int = 0,
  val unknownRuleTrades: Int = 0,
  val adheredRuleTrades: Int = 0,
  val violatedRuleTrades: Int = 0,
  val dataCoverageMessage: String = "",
  val improvingFactors: List<String>,
  val reducingFactors: List<String>,
  val explanationText: String,
)

class ScoringEngine(private val contentRepository: ContentRepository? = null) {

  fun evaluateTradeRiskState(
    trade: TradeEntity,
    defaultRiskLimitPct: Double,
  ): RiskDataState {
    if (!defaultRiskLimitPct.isFinite() || defaultRiskLimitPct <= 0.0) {
      return RiskDataState.UNKNOWN
    }
    val risk = trade.riskPercentage
    if (risk == null || !risk.isFinite() || risk <= 0.0 || risk > 100.0) {
      return RiskDataState.UNKNOWN
    }
    return if (risk <= defaultRiskLimitPct + 1e-9) {
      RiskDataState.COMPLIANT
    } else {
      RiskDataState.VIOLATION
    }
  }

  fun resolveStopLossStatus(trade: TradeEntity): StopLossStatus {
    val sl = trade.stopLoss
    if (sl != null) {
      return if (sl.isFinite() && sl > 0.0) {
        StopLossStatus.STOP_LOSS_DEFINED
      } else {
        StopLossStatus.UNKNOWN
      }
    }
    return runCatching { StopLossStatus.valueOf(trade.stopLossStatus) }
      .getOrDefault(StopLossStatus.UNKNOWN)
  }

  fun computeRiskAndStopLossCoverage(
    finalizedTrades: List<TradeEntity>,
    defaultRiskLimitPct: Double,
  ): RiskAndStopLossCoverage {
    val total = finalizedTrades.size
    var compliantRisk = 0
    var violatedRisk = 0
    var unknownRisk = 0

    var definedStopLoss = 0
    var noStopLoss = 0
    var unknownStopLoss = 0

    for (trade in finalizedTrades) {
      when (evaluateTradeRiskState(trade, defaultRiskLimitPct)) {
        RiskDataState.COMPLIANT -> compliantRisk++
        RiskDataState.VIOLATION -> violatedRisk++
        RiskDataState.UNKNOWN -> unknownRisk++
      }
      when (resolveStopLossStatus(trade)) {
        StopLossStatus.STOP_LOSS_DEFINED -> definedStopLoss++
        StopLossStatus.NO_STOP_LOSS -> noStopLoss++
        StopLossStatus.UNKNOWN -> unknownStopLoss++
      }
    }

    val evaluatedRisk = compliantRisk + violatedRisk
    val riskCoverage =
      if (total > 0) (evaluatedRisk.toDouble() / total.toDouble()) * 100.0 else 0.0
    val riskCompliance =
      if (evaluatedRisk > 0) (compliantRisk.toDouble() / evaluatedRisk.toDouble()) * 100.0 else null

    val evaluatedSl = definedStopLoss + noStopLoss
    val slCoverage =
      if (total > 0) (evaluatedSl.toDouble() / total.toDouble()) * 100.0 else 0.0
    val slCompliance =
      if (evaluatedSl > 0) (definedStopLoss.toDouble() / evaluatedSl.toDouble()) * 100.0 else null

    val coverageMessage =
      if (total == 0) {
        "هنوز معامله نهایی‌شده‌ای برای ارزیابی پوشش داده ریسک ثبت نشده است."
      } else {
        buildString {
          append(
            "اطلاعات ریسک برای $evaluatedRisk از $total معامله ثبت‌شده موجود است. پوشش داده: ${riskCoverage.roundToInt()}٪."
          )
          if (unknownRisk > 0) {
            append(" ($unknownRisk معامله با ریسک نامشخص در محاسبه رعایت ریسک لحاظ نشدند.)")
          }
        }
      }

    return RiskAndStopLossCoverage(
      totalRecordedTrades = total,
      evaluatedRiskTrades = evaluatedRisk,
      unknownRiskTrades = unknownRisk,
      compliantRiskTrades = compliantRisk,
      violatedRiskTrades = violatedRisk,
      riskDataCoveragePercent = riskCoverage,
      riskCompliancePercent = riskCompliance,
      evaluatedStopLossTrades = evaluatedSl,
      unknownStopLossTrades = unknownStopLoss,
      definedStopLossTrades = definedStopLoss,
      noStopLossTrades = noStopLoss,
      stopLossDataCoveragePercent = slCoverage,
      stopLossCompliancePercent = slCompliance,
      dataCoverageMessage = coverageMessage,
    )
  }

  fun calculateNormalizedRiskPercent(answerValues: List<Int>): Double {
    if (answerValues.isEmpty()) return 0.0
    val sum = answerValues.sumOf { it.coerceIn(0, 4) }
    return (sum.toDouble() / (4.0 * answerValues.size)) * 100.0
  }

  fun findBandForScore(riskPercent: Double): ScoringBand {
    val bands = contentRepository?.getScoringRules()?.assessmentDesign?.scoring?.suggestedBands.orEmpty()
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

  private data class ObservedDimensionOutcome(
    val score: Int?,
    val evidenceCount: Int,
    val detailNote: String = "",
  )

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

      val observed = computeObservedDimensionOutcome(dim, finalizedTrades, defaultRiskLimitPct)
      val observedScore = observed.score
      val combinedScore =
        when {
          selfScore != null && observedScore != null ->
            ((selfScore * 0.55) + (observedScore * 0.45)).roundToInt().coerceIn(0, 100)
          selfScore != null -> selfScore
          observedScore != null -> observedScore
          else -> null
        }

      val evidenceCount = relevantAnswers.size + observed.evidenceCount
      val explanation = buildString {
        append("خودارزیابی (وزن ۵۵٪): ")
        if (selfScore != null) {
          append("$selfScore٪ از ${relevantAnswers.size} پاسخ مرتبط.")
        } else {
          append("داده‌ای ثبت نشده.")
        }
        append(" رفتار مشاهده‌شده در ژورنال (وزن ۴۵٪): ")
        if (observedScore != null) {
          append("$observedScore٪ از ${observed.evidenceCount} شاهد معتبر.")
          if (observed.detailNote.isNotBlank()) append(" (${observed.detailNote})")
        } else {
          append("شواهد معتبر کافی در ژورنال موجود نیست.")
          if (observed.detailNote.isNotBlank()) append(" (${observed.detailNote})")
        }
        if (selfScore != null && observedScore != null) {
          append(" امتیاز ترکیبی: $combinedScore٪.")
        } else if (combinedScore == null) {
          append(" امتیاز این بُعد به‌دلیل فقدان شواهد نامشخص است.")
        }
      }

      DimensionScoreResult(
        dimension = dim,
        score = combinedScore,
        selfReportScore = selfScore,
        observedTradeScore = observedScore,
        evidenceCount = evidenceCount,
        selfReportEvidenceCount = relevantAnswers.size,
        observedEvidenceCount = observed.evidenceCount,
        calculationExplanation = explanation,
        recommendedConceptIds = dim.conceptIds.take(3),
      )
    }
  }

  private fun computeObservedDimensionOutcome(
    dim: BehavioralDimension,
    finalizedTrades: List<TradeEntity>,
    defaultRiskLimitPct: Double,
  ): ObservedDimensionOutcome {
    if (finalizedTrades.isEmpty()) return ObservedDimensionOutcome(null, 0)
    return when (dim) {
      BehavioralDimension.RISK_DISCIPLINE -> {
        val coverage = computeRiskAndStopLossCoverage(finalizedTrades, defaultRiskLimitPct)
        val slComp = coverage.stopLossCompliancePercent
        val riskComp = coverage.riskCompliancePercent
        val score =
          when {
            slComp != null && riskComp != null ->
              ((slComp * 0.5) + (riskComp * 0.5)).roundToInt().coerceIn(0, 100)
            slComp != null -> slComp.roundToInt().coerceIn(0, 100)
            riskComp != null -> riskComp.roundToInt().coerceIn(0, 100)
            else -> null
          }
        val evaluatableTradeCount =
          finalizedTrades.count {
            evaluateTradeRiskState(it, defaultRiskLimitPct) != RiskDataState.UNKNOWN ||
              resolveStopLossStatus(it) != StopLossStatus.UNKNOWN
          }
        val note =
          "ریسک معتبر: ${coverage.evaluatedRiskTrades}/${coverage.totalRecordedTrades} | حد ضرر مشخص/تأییدشده: ${coverage.evaluatedStopLossTrades}/${coverage.totalRecordedTrades}"
        ObservedDimensionOutcome(score, evaluatableTradeCount, note)
      }
      BehavioralDimension.STRATEGY_ADHERENCE -> {
        val evaluated =
          finalizedTrades.filter { it.resolvedRuleAdherenceStatus() != RuleAdherenceStatus.UNKNOWN }
        if (evaluated.isEmpty()) {
          ObservedDimensionOutcome(
            score = null,
            evidenceCount = 0,
            detailNote = "پایبندی به قوانین برای معاملات ثبت‌شده نامشخص است",
          )
        } else {
          val adhered =
            evaluated.count { it.resolvedRuleAdherenceStatus() == RuleAdherenceStatus.ADHERED }
          val score = ((adhered.toDouble() / evaluated.size) * 100.0).roundToInt().coerceIn(0, 100)
          ObservedDimensionOutcome(
            score = score,
            evidenceCount = evaluated.size,
            detailNote = "ارزیابی‌شده: ${evaluated.size}/${finalizedTrades.size}",
          )
        }
      }
      BehavioralDimension.EMOTIONAL_CONTROL -> {
        val withEmotion = finalizedTrades.filter { it.emotionalState.isNotBlank() }
        if (withEmotion.isEmpty()) {
          ObservedDimensionOutcome(null, 0)
        } else {
          val calmStates = setOf("آرام و متمرکز", "خنثی", "منضبط")
          val calmCount = withEmotion.count { it.emotionalState in calmStates }
          val score = ((calmCount.toDouble() / withEmotion.size) * 100.0).roundToInt().coerceIn(0, 100)
          ObservedDimensionOutcome(score, withEmotion.size)
        }
      }
      BehavioralDimension.LOSS_RESPONSE -> {
        val sorted = finalizedTrades.sortedBy { it.exitDate ?: it.entryDate }
        var evaluatedTransitions = 0
        var skippedUnknownTransitions = 0
        var disciplinedAfterLoss = 0
        for (i in 0 until sorted.size - 1) {
          val net = sorted[i].netResult?.takeIf { it.isFinite() } ?: continue
          if (net < 0.0) {
            val next = sorted[i + 1]
            val prevRisk = sorted[i].riskPercentage?.takeIf { it.isFinite() && it > 0.0 && it <= 100.0 }
            val nextRisk = next.riskPercentage?.takeIf { it.isFinite() && it > 0.0 && it <= 100.0 }
            val nextAdherence = next.resolvedRuleAdherenceStatus()
            if (prevRisk == null || nextRisk == null || nextAdherence == RuleAdherenceStatus.UNKNOWN) {
              skippedUnknownTransitions++
              continue
            }
            evaluatedTransitions++
            val riskControlled = nextRisk <= prevRisk * 1.25
            if (nextAdherence == RuleAdherenceStatus.ADHERED && riskControlled) {
              disciplinedAfterLoss++
            }
          }
        }
        if (evaluatedTransitions == 0) {
          val note =
            if (skippedUnknownTransitions > 0) {
              "$skippedUnknownTransitions واکنش پس از ضرر به‌دلیل نبود ریسک یا وضعیت قانون معتبر نامشخص ماند"
            } else {
              ""
            }
          ObservedDimensionOutcome(null, 0, note)
        } else {
          val score =
            ((disciplinedAfterLoss.toDouble() / evaluatedTransitions) * 100.0)
              .roundToInt()
              .coerceIn(0, 100)
          val note =
            if (skippedUnknownTransitions > 0) {
              "$skippedUnknownTransitions مورد با داده ناقص از محاسبه حذف شد"
            } else {
              ""
            }
          ObservedDimensionOutcome(score, evaluatedTransitions, note)
        }
      }
      BehavioralDimension.DECISION_CONSISTENCY -> {
        val documented = finalizedTrades.count { it.entryRationale.isNotBlank() }
        val score = ((documented.toDouble() / finalizedTrades.size) * 100.0).roundToInt().coerceIn(0, 100)
        ObservedDimensionOutcome(score, finalizedTrades.size)
      }
      else -> ObservedDimensionOutcome(null, 0)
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
    val coverage = computeRiskAndStopLossCoverage(finalizedTrades, defaultRiskLimitPct)

    val recentAnswers =
      if (completedAssessments.isNotEmpty()) {
        val completedIds = completedAssessments.map { it.id }.toSet()
        answers.filter { it.assessmentId in completedIds }
      } else {
        emptyList()
      }

    val assessmentSubscore =
      if (completedAssessments.isNotEmpty() && recentAnswers.isNotEmpty()) {
        val riskPct = calculateNormalizedRiskPercent(recentAnswers.map { it.answerValue })
        (100.0 - riskPct).roundToInt().coerceIn(0, 100)
      } else {
        null
      }

    val evaluatedRuleTradesList =
      finalizedTrades.filter { it.resolvedRuleAdherenceStatus() != RuleAdherenceStatus.UNKNOWN }
    val adheredRuleTrades =
      evaluatedRuleTradesList.count { it.resolvedRuleAdherenceStatus() == RuleAdherenceStatus.ADHERED }
    val violatedRuleTrades = evaluatedRuleTradesList.size - adheredRuleTrades
    val unknownRuleTrades = finalizedTrades.size - evaluatedRuleTradesList.size

    val ruleAdherenceSubscore =
      if (evaluatedRuleTradesList.isNotEmpty()) {
        ((adheredRuleTrades.toDouble() / evaluatedRuleTradesList.size) * 100.0)
          .roundToInt()
          .coerceIn(0, 100)
      } else {
        null
      }

    val riskDisciplineSubscore =
      when {
        coverage.stopLossCompliancePercent != null && coverage.riskCompliancePercent != null ->
          ((coverage.stopLossCompliancePercent * 0.5) + (coverage.riskCompliancePercent * 0.5))
            .roundToInt()
            .coerceIn(0, 100)
        coverage.stopLossCompliancePercent != null ->
          coverage.stopLossCompliancePercent.roundToInt().coerceIn(0, 100)
        coverage.riskCompliancePercent != null ->
          coverage.riskCompliancePercent.roundToInt().coerceIn(0, 100)
        else -> null
      }

    val weightedComponents = mutableListOf<Pair<Double, Double>>()
    assessmentSubscore?.let { weightedComponents.add(it.toDouble() to 0.40) }
    ruleAdherenceSubscore?.let { weightedComponents.add(it.toDouble() to 0.35) }
    riskDisciplineSubscore?.let { weightedComponents.add(it.toDouble() to 0.25) }

    val hasMeaningfulEvidence =
      (assessmentSubscore != null || finalizedTrades.size >= 3) && weightedComponents.isNotEmpty()

    if (!hasMeaningfulEvidence) {
      return DisciplineScoreSummary(
        score = null,
        hasSufficientData = false,
        statusMessage = "برای ارزیابی دقیق‌تر، اطلاعات بیشتری ثبت کنید.",
        periodLabel = "دوره فعلی (در انتظار ثبت حداقل ۱ آزمون با پاسخ یا ۳ معامله)",
        contributingAssessments = completedAssessments.size,
        contributingTrades = finalizedTrades.size,
        assessmentSubscore = assessmentSubscore,
        ruleAdherenceSubscore = ruleAdherenceSubscore,
        riskDisciplineSubscore = riskDisciplineSubscore,
        totalRecordedTrades = coverage.totalRecordedTrades,
        evaluatedRiskTrades = coverage.evaluatedRiskTrades,
        unknownRiskTrades = coverage.unknownRiskTrades,
        compliantRiskTrades = coverage.compliantRiskTrades,
        violatedRiskTrades = coverage.violatedRiskTrades,
        riskDataCoveragePercent = coverage.riskDataCoveragePercent,
        riskCompliancePercent = coverage.riskCompliancePercent,
        evaluatedStopLossTrades = coverage.evaluatedStopLossTrades,
        unknownStopLossTrades = coverage.unknownStopLossTrades,
        definedStopLossTrades = coverage.definedStopLossTrades,
        noStopLossTrades = coverage.noStopLossTrades,
        stopLossDataCoveragePercent = coverage.stopLossDataCoveragePercent,
        stopLossCompliancePercent = coverage.stopLossCompliancePercent,
        evaluatedRuleTrades = evaluatedRuleTradesList.size,
        unknownRuleTrades = unknownRuleTrades,
        adheredRuleTrades = adheredRuleTrades,
        violatedRuleTrades = violatedRuleTrades,
        dataCoverageMessage = coverage.dataCoverageMessage,
        improvingFactors = listOf("تکمیل اولین آزمون رفتاری در بخش ذهنیت", "ثبت حداقل ۳ معامله در ژورنال"),
        reducingFactors = emptyList(),
        explanationText =
          "تریدپاز هرگز امتیاز تصادفی یا ساختگی تولید نمی‌کند و داده‌های ثبت‌نشده را نشانه انضباط در نظر نمی‌گیرد. پس از تکمیل حداقل یک ارزیابی رفتاری یا ثبت ۳ معامله نهایی‌شده، امتیاز شفاف انضباط محاسبه می‌شود.",
      )
    }

    val totalWeight = weightedComponents.sumOf { it.second }
    val finalScore =
      (weightedComponents.sumOf { it.first * it.second } / totalWeight)
        .roundToInt()
        .coerceIn(0, 100)

    val improving = mutableListOf<String>()
    val reducing = mutableListOf<String>()

    if (ruleAdherenceSubscore != null && ruleAdherenceSubscore >= 75) {
      improving.add("پایبندی بالا به قوانین شخصی معامله‌گری")
    } else if (ruleAdherenceSubscore != null && ruleAdherenceSubscore < 70) {
      reducing.add("تکرار نقض قوانین شخصی در معاملات ثبت‌شده")
    }

    if (riskDisciplineSubscore != null && riskDisciplineSubscore >= 75) {
      improving.add("تعریف حد ضرر و کنترل درصد ریسک در داده‌های معتبر")
    } else if (riskDisciplineSubscore != null && riskDisciplineSubscore < 70) {
      reducing.add("ورود بدون حد ضرر یا عبور از سقف ریسک مجاز")
    }

    if (assessmentSubscore != null && assessmentSubscore >= 70) {
      improving.add("فراوانی پایین الگوهای پرریسک در خودارزیابی")
    } else if (assessmentSubscore != null && assessmentSubscore < 60) {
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
      totalRecordedTrades = coverage.totalRecordedTrades,
      evaluatedRiskTrades = coverage.evaluatedRiskTrades,
      unknownRiskTrades = coverage.unknownRiskTrades,
      compliantRiskTrades = coverage.compliantRiskTrades,
      violatedRiskTrades = coverage.violatedRiskTrades,
      riskDataCoveragePercent = coverage.riskDataCoveragePercent,
      riskCompliancePercent = coverage.riskCompliancePercent,
      evaluatedStopLossTrades = coverage.evaluatedStopLossTrades,
      unknownStopLossTrades = coverage.unknownStopLossTrades,
      definedStopLossTrades = coverage.definedStopLossTrades,
      noStopLossTrades = coverage.noStopLossTrades,
      stopLossDataCoveragePercent = coverage.stopLossDataCoveragePercent,
      stopLossCompliancePercent = coverage.stopLossCompliancePercent,
      evaluatedRuleTrades = evaluatedRuleTradesList.size,
      unknownRuleTrades = unknownRuleTrades,
      adheredRuleTrades = adheredRuleTrades,
      violatedRuleTrades = violatedRuleTrades,
      dataCoverageMessage = coverage.dataCoverageMessage,
      improvingFactors = improving,
      reducingFactors = reducing,
      explanationText =
        "این امتیاز از ترکیب وزن‌دار اجزای دارای داده معتبر به دست می‌آید: خودارزیابی رفتاری (۴۰٪)، پایبندی به قوانین شخصی (۳۵٪) و انضباط حد ضرر و ریسک (۲۵٪). وزن اجزای فاقد شواهد کافی نرمال‌سازی می‌شود و داده‌های نامشخص هرگز به‌عنوان رعایت قانون شمرده نمی‌شوند.",
    )
  }
}
