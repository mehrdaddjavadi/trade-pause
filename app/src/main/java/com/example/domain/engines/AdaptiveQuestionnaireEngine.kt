package com.example.domain.engines

import com.example.core.content.ContentRepository
import com.example.core.content.QuestionItem
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralIndicatorEntity

enum class AssessmentType(
  val id: String,
  val titleFa: String,
  val descriptionFa: String,
  val targetCount: Int,
) {
  SHORT("SHORT", "آزمون سریع", "۶ سؤال هدفمند برای سنجش سریع پیش از جلسه معاملاتی", 6),
  STANDARD("STANDARD", "آزمون استاندارد", "۱۲ سؤال متعادل در ابعاد شناختی، هیجانی و ریسک", 12),
  COMPREHENSIVE("COMPREHENSIVE", "آزمون جامع", "۲۵ سؤال عمیق در میان مفاهیم اصلی رفتاری", 25),
  PERIODIC("PERIODIC", "ارزیابی دوره‌ای", "۱۲ سؤال برای مقایسه روند تغییرات رفتاری شما در طول زمان", 12),
  TOPIC_SPECIFIC("TOPIC_SPECIFIC", "آزمون موضوعی", "۹ سؤال متمرکز بر یک سوگیری یا مفهوم مشخص", 9),
}

class AdaptiveQuestionnaireEngine(private val contentRepository: ContentRepository) {

  fun selectInitialQuestions(
    type: AssessmentType,
    preferredMarket: String,
    experienceLevel: String,
    previousAnswers: List<AssessmentAnswerEntity>,
    observedIndicators: List<BehavioralIndicatorEntity>,
    topicConceptId: String? = null,
    stageFilter: String? = null,
  ): List<QuestionItem> {
    val allQuestions = contentRepository.getQuestions()
    if (allQuestions.isEmpty()) return emptyList()

    if (type == AssessmentType.TOPIC_SPECIFIC && !topicConceptId.isNullOrBlank()) {
      return allQuestions.filter { it.conceptId == topicConceptId }.distinctBy { it.questionId }
    }

    val answeredQuestionIds = previousAnswers.map { it.questionId }.toSet()
    val highRiskConcepts =
      observedIndicators
        .groupBy { it.conceptId }
        .mapValues { (_, list) -> list.maxOf { it.score } }
        .filterValues { it >= 50.0 }
        .keys

    val stageFiltered =
      if (stageFilter.isNullOrBlank()) allQuestions
      else allQuestions.filter { it.stage == stageFilter }.ifEmpty { allQuestions }

    // Score each question deterministically for relevance without repeating IDs
    val scored =
      stageFiltered
        .distinctBy { it.questionId }
        .map { q ->
          var priorityScore = 0
          // Prefer unanswered questions strongly
          if (q.questionId !in answeredQuestionIds) priorityScore += 50

          // Prioritize concepts showing elevated signals in prior assessments
          if (q.conceptId in highRiskConcepts) priorityScore += 25

          // Periodic reassessment favors monitoring previously flagged concepts + fresh coverage
          if (type == AssessmentType.PERIODIC && q.conceptId in highRiskConcepts) {
            priorityScore += 15
          }

          // Market weighting
          if (preferredMarket.contains("رمزارز") || preferredMarket.contains("فارکس")) {
            if (q.conceptId in setOf("TP-C001", "TP-C018", "TP-C019", "TP-C036", "TP-C048")) {
              priorityScore += 12
            }
          } else if (preferredMarket.contains("بورس")) {
            if (q.conceptId in setOf("TP-C009", "TP-C011", "TP-C017", "TP-C020", "TP-C023")) {
              priorityScore += 12
            }
          }

          // Experience level adaptation
          when {
            experienceLevel.contains("مبتدی") || experienceLevel.contains("تازه") -> {
              if (q.conceptId in setOf("TP-C001", "TP-C008", "TP-C009", "TP-C018", "TP-C048")) {
                priorityScore += 10
              }
            }
            experienceLevel.contains("پیشرفته") -> {
              if (q.conceptId in setOf("TP-C014", "TP-C015", "TP-C043", "TP-C044", "TP-C049", "TP-C050")) {
                priorityScore += 10
              }
            }
            else -> {
              if (q.stage == "پیش از ورود" || q.stage == "هنگام معامله") priorityScore += 5
            }
          }

          q to priorityScore
        }
        .sortedWith(compareByDescending<Pair<QuestionItem, Int>> { it.second }.thenBy { it.first.questionId })

    // Ensure broad concept coverage (at most 1 initial question per concept until count is reached)
    val selected = mutableListOf<QuestionItem>()
    val usedConcepts = mutableSetOf<String>()
    for ((q, _) in scored) {
      if (selected.size >= type.targetCount) break
      if (q.conceptId !in usedConcepts) {
        selected.add(q)
        usedConcepts.add(q.conceptId)
      }
    }
    if (selected.size < type.targetCount) {
      val selectedIds = selected.map { it.questionId }.toSet()
      for ((q, _) in scored) {
        if (selected.size >= type.targetCount) break
        if (q.questionId !in selectedIds) {
          selected.add(q)
        }
      }
    }
    return selected
  }

  /**
   * Rules-based follow-up selection: when a user reports high frequency (score >= 3),
   * proposes an unseen question from the same concept to verify behavioral consistency.
   */
  fun selectFollowUpQuestion(
    answeredQuestion: QuestionItem,
    answerValue: Int,
    currentSessionQuestionIds: List<String>,
  ): QuestionItem? {
    if (answerValue < 3) return null
    val sessionSet = currentSessionQuestionIds.toSet()
    return contentRepository
      .getQuestionsForConcept(answeredQuestion.conceptId)
      .firstOrNull { it.questionId !in sessionSet && it.focus != answeredQuestion.focus }
  }
}
