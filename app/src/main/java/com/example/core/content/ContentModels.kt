package com.example.core.content

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LikertOption(
  val value: Int,
  @Json(name = "label_fa") val labelFa: String,
)

@JsonClass(generateAdapter = true)
data class ConceptItem(
  @Json(name = "concept_id") val conceptId: String,
  @Json(name = "title_fa") val titleFa: String,
  @Json(name = "title_en") val titleEn: String,
  val domain: String,
  @Json(name = "definition_fa") val definitionFa: String,
  @Json(name = "trading_example_fa") val tradingExampleFa: String,
  @Json(name = "warning_signs_fa") val warningSignsFa: String,
  @Json(name = "practice_fa") val practiceFa: String,
  @Json(name = "risk_behavior_fa") val riskBehaviorFa: String,
  @Json(name = "trigger_fa") val triggerFa: String,
  @Json(name = "pretrade_risk_behavior_fa") val pretradeRiskBehaviorFa: String,
  @Json(name = "adverse_move_risk_behavior_fa") val adverseMoveRiskBehaviorFa: String,
  @Json(name = "scenario_1_fa") val scenario1Fa: String,
  @Json(name = "scenario_2_fa") val scenario2Fa: String,
  @Json(name = "source_ids") val sourceIds: List<String>,
  @Json(name = "content_note_fa") val contentNoteFa: String,
)

@JsonClass(generateAdapter = true)
data class QuestionItem(
  @Json(name = "question_id") val questionId: String,
  @Json(name = "concept_id") val conceptId: String,
  @Json(name = "concept_fa") val conceptFa: String,
  val domain: String,
  val focus: String,
  val stage: String,
  @Json(name = "question_fa") val questionFa: String,
  @Json(name = "response_type") val responseType: String,
  val options: List<LikertOption>,
  @Json(name = "score_direction") val scoreDirection: String,
  @Json(name = "reverse_scored") val reverseScored: Boolean = false,
  @Json(name = "interpretation_note_fa") val interpretationNoteFa: String,
  @Json(name = "source_ids") val sourceIds: List<String>,
)

@JsonClass(generateAdapter = true)
data class ScenarioOption(
  @Json(name = "option_id") val optionId: String,
  @Json(name = "text_fa") val textFa: String,
  @Json(name = "feedback_fa") val feedbackFa: String,
  @Json(name = "process_quality") val processQuality: String,
)

@JsonClass(generateAdapter = true)
data class ScenarioItem(
  @Json(name = "scenario_id") val scenarioId: String,
  @Json(name = "concept_id") val conceptId: String,
  @Json(name = "concept_fa") val conceptFa: String,
  @Json(name = "scenario_variant") val scenarioVariant: Int,
  val stage: String,
  @Json(name = "market_context") val marketContext: String,
  val difficulty: String,
  @Json(name = "title_fa") val titleFa: String,
  @Json(name = "scenario_fa") val scenarioFa: String,
  @Json(name = "prompt_fa") val promptFa: String,
  val options: List<ScenarioOption>,
  @Json(name = "process_preferred_option") val processPreferredOption: String,
  @Json(name = "explanation_fa") val explanationFa: String,
  @Json(name = "learning_action_fa") val learningActionFa: String,
  @Json(name = "reflection_question_fa") val reflectionQuestionFa: String,
  @Json(name = "source_ids") val sourceIds: List<String>,
  @Json(name = "disclaimer_fa") val disclaimerFa: String,
)

@JsonClass(generateAdapter = true)
data class SourceReference(
  @Json(name = "source_id") val sourceId: String,
  val type: String,
  val authors: String,
  val year: Int,
  val title: String,
  val details: String,
  @Json(name = "scope_fa") val scopeFa: String,
  val url: String = "",
)

@JsonClass(generateAdapter = true)
data class ScoringBand(
  val min: Int,
  val max: Int,
  @Json(name = "label_fa") val labelFa: String,
  @Json(name = "interpretation_fa") val interpretationFa: String,
)

@JsonClass(generateAdapter = true)
data class ScoringConfig(
  @Json(name = "raw_per_item") val rawPerItem: String,
  @Json(name = "normalized_percent_formula") val normalizedPercentFormula: String,
  @Json(name = "suggested_bands") val suggestedBands: List<ScoringBand>,
  @Json(name = "caution_fa") val cautionFa: String,
)

@JsonClass(generateAdapter = true)
data class AssessmentDesign(
  @Json(name = "question_scale") val questionScale: List<LikertOption>,
  val scoring: ScoringConfig,
  @Json(name = "selection_guidance_fa") val selectionGuidanceFa: String,
)

@JsonClass(generateAdapter = true)
data class ContentCounts(
  val concepts: Int,
  val questions: Int,
  val scenarios: Int,
  val references: Int,
)

@JsonClass(generateAdapter = true)
data class ConceptsPack(
  @Json(name = "content_version") val contentVersion: String,
  val concepts: List<ConceptItem>,
)

@JsonClass(generateAdapter = true)
data class QuestionsPack(
  @Json(name = "content_version") val contentVersion: String,
  val questions: List<QuestionItem>,
)

@JsonClass(generateAdapter = true)
data class ScenariosPack(
  @Json(name = "content_version") val contentVersion: String,
  val scenarios: List<ScenarioItem>,
)

@JsonClass(generateAdapter = true)
data class SourcesPack(
  @Json(name = "content_version") val contentVersion: String,
  val references: List<SourceReference>,
)

@JsonClass(generateAdapter = true)
data class ScoringRulesPack(
  val product: String,
  @Json(name = "content_version") val contentVersion: String,
  val locale: String,
  val direction: String,
  @Json(name = "offline_first") val offlineFirst: Boolean,
  @Json(name = "ai_required") val aiRequired: Boolean,
  @Json(name = "api_required") val apiRequired: Boolean,
  @Json(name = "content_counts") val contentCounts: ContentCounts,
  @Json(name = "assessment_design") val assessmentDesign: AssessmentDesign,
)

enum class KnowledgeCategory(
  val id: String,
  val titleFa: String,
  val titleEn: String,
  val descriptionFa: String,
) {
  COGNITIVE_BIASES(
    id = "cognitive_biases",
    titleFa = "سوگیری‌های شناختی",
    titleEn = "Cognitive Biases",
    descriptionFa = "الگوهای خطای نظام‌مند در پردازش اطلاعات، قضاوت و ارزیابی شواهد",
  ),
  BEHAVIORAL_ECONOMICS(
    id = "behavioral_economics",
    titleFa = "اقتصاد رفتاری",
    titleEn = "Behavioral Economics",
    descriptionFa = "چگونگی ارزش‌گذاری سود و زیان، نقاط مرجع و رفتار سرمایه‌گذاران",
  ),
  BLACK_SWAN_RISK(
    id = "black_swan_risk",
    titleFa = "عدم‌قطعیت و ریسک",
    titleEn = "Black Swan & Risk",
    descriptionFa = "ریسک‌های دنباله‌ای، اندازه موقعیت، افت سرمایه و تاب‌آوری سیستم",
  ),
  TRADING_PSYCHOLOGY(
    id = "trading_psychology",
    titleFa = "روان‌شناسی معامله‌گری",
    titleEn = "Trading Psychology",
    descriptionFa = "هیجان‌های معاملاتی، ترس از جا ماندن، معامله انتقامی و انضباط رفتاری",
  ),
  DECISION_SCIENCE(
    id = "decision_science",
    titleFa = "علم تصمیم‌گیری",
    titleEn = "Decision Science",
    descriptionFa = "تفکر احتمالی، ارزش مورد انتظار، کالیبراسیون و تفکیک کیفیت تصمیم از نتیجه",
  ),
  LEARNING_LAB(
    id = "learning_lab",
    titleFa = "آزمایشگاه یادگیری",
    titleEn = "Learning Lab",
    descriptionFa = "تمرین‌های تعاملی، سناریوهای تصمیم‌گیری و تمرین‌های اصلاحی",
  ),
}

enum class BehavioralDimension(
  val id: String,
  val titleFa: String,
  val titleEn: String,
  val descriptionFa: String,
  val conceptIds: List<String>,
) {
  EMOTIONAL_CONTROL(
    id = "emotional_control",
    titleFa = "کنترل هیجانی",
    titleEn = "Emotional Control",
    descriptionFa = "توانایی حفظ آرامش هنگام نوسان ناگهانی و پرهیز از واکنش‌های هیجانی فوری",
    conceptIds = listOf("TP-C001", "TP-C018", "TP-C039"),
  ),
  RISK_DISCIPLINE(
    id = "risk_discipline",
    titleFa = "انضباط ریسک",
    titleEn = "Risk Discipline",
    descriptionFa = "پایبندی به حجم موقعیت، حد ضرر و بودجه ریسک مشخص",
    conceptIds = listOf("TP-C045", "TP-C046", "TP-C047", "TP-C048", "TP-C049", "TP-C050"),
  ),
  LOSS_RESPONSE(
    id = "loss_response",
    titleFa = "واکنش به زیان",
    titleEn = "Loss Response",
    descriptionFa = "نحوه مواجهه با ضرر بدون گرفتار شدن در انتقام‌جویی یا جابه‌جایی حد ضرر",
    conceptIds = listOf("TP-C009", "TP-C010", "TP-C011", "TP-C019", "TP-C020", "TP-C035"),
  ),
  CONFIDENCE_CALIBRATION(
    id = "confidence_calibration",
    titleFa = "کالیبراسیون اعتمادبه‌نفس",
    titleEn = "Confidence Calibration",
    descriptionFa = "تناسب میان قطعیت ذهنی و شواهد واقعی و احتمال‌ها",
    conceptIds = listOf("TP-C012", "TP-C026", "TP-C028", "TP-C030", "TP-C043"),
  ),
  DECISION_CONSISTENCY(
    id = "decision_consistency",
    titleFa = "ثبات تصمیم‌گیری",
    titleEn = "Decision Consistency",
    descriptionFa = "پیروی از فرآیند تحلیل آهسته، بررسی شواهد مخالف و ارزیابی غیرنتیجه‌محور",
    conceptIds = listOf("TP-C002", "TP-C004", "TP-C008", "TP-C014", "TP-C044"),
  ),
  STRATEGY_ADHERENCE(
    id = "strategy_adherence",
    titleFa = "پایبندی به استراتژی",
    titleEn = "Strategy Adherence",
    descriptionFa = "وفاداری به برنامه مکتوب معاملاتی در برابر نویز و فشار اجتماعی",
    conceptIds = listOf("TP-C007", "TP-C017", "TP-C022", "TP-C023", "TP-C027"),
  ),
  IMPULSE_CONTROL(
    id = "impulse_control",
    titleFa = "کنترل تکانشگری",
    titleEn = "Impulse Control",
    descriptionFa = "پرهیز از بیش‌معامله‌گری و نیاز به اقدام پیوسته در بازارهای کم‌فرصت",
    conceptIds = listOf("TP-C003", "TP-C005", "TP-C025", "TP-C036", "TP-C038"),
  ),
  PATIENCE(
    id = "patience",
    titleFa = "شکیبایی و زمان‌بندی",
    titleEn = "Patience",
    descriptionFa = "صبر برای تشکیل کامل شرایط ورود و عدم شتاب‌زدگی تحت فشار زمانی",
    conceptIds = listOf("TP-C006", "TP-C016", "TP-C029", "TP-C032", "TP-C033"),
  ),
}

class RiskGuideItemJsonAdapter : com.squareup.moshi.JsonAdapter<RiskGuideItem>() {
  override fun fromJson(reader: com.squareup.moshi.JsonReader): RiskGuideItem? {
    if (reader.peek() == com.squareup.moshi.JsonReader.Token.NULL) {
      reader.nextNull<Unit>()
      return null
    }
    var guideId = ""
    var titleFa = ""
    var overviewFa = ""
    var formulaOrMethodFa = ""
    var workedExampleFa = ""
    var limitationsFa = ""
    var practicalChecksFa: List<String> = emptyList()
    var sourceIds: List<String> = emptyList()
    var disclaimerFa = ""

    reader.beginObject()
    while (reader.hasNext()) {
      when (reader.nextName()) {
        "guide_id" -> guideId = readStringSafe(reader)
        "title_fa" -> titleFa = readStringSafe(reader)
        "overview_fa" -> overviewFa = readStringSafe(reader)
        "formula_or_method_fa" -> formulaOrMethodFa = readStringSafe(reader)
        "worked_example_fa" -> workedExampleFa = readStringSafe(reader)
        "limitations_fa" -> limitationsFa = readStringSafe(reader)
        "practical_checks_fa" -> practicalChecksFa = readStringOrList(reader)
        "source_ids" -> sourceIds = readStringOrList(reader)
        "disclaimer_fa" -> disclaimerFa = readStringSafe(reader)
        else -> reader.skipValue()
      }
    }
    reader.endObject()
    return RiskGuideItem(
      guideId = guideId,
      titleFa = titleFa,
      overviewFa = overviewFa,
      formulaOrMethodFa = formulaOrMethodFa,
      workedExampleFa = workedExampleFa,
      limitationsFa = limitationsFa,
      practicalChecksFa = practicalChecksFa,
      sourceIds = sourceIds,
      disclaimerFa = disclaimerFa,
    )
  }

  override fun toJson(writer: com.squareup.moshi.JsonWriter, value: RiskGuideItem?) {
    if (value == null) {
      writer.nullValue()
      return
    }
    writer.beginObject()
    writer.name("guide_id").value(value.guideId)
    writer.name("title_fa").value(value.titleFa)
    writer.name("overview_fa").value(value.overviewFa)
    writer.name("formula_or_method_fa").value(value.formulaOrMethodFa)
    writer.name("worked_example_fa").value(value.workedExampleFa)
    writer.name("limitations_fa").value(value.limitationsFa)
    writer.name("practical_checks_fa").beginArray()
    value.practicalChecksFa.forEach { writer.value(it) }
    writer.endArray()
    writer.name("source_ids").beginArray()
    value.sourceIds.forEach { writer.value(it) }
    writer.endArray()
    writer.name("disclaimer_fa").value(value.disclaimerFa)
    writer.endObject()
  }

  private fun readStringSafe(reader: com.squareup.moshi.JsonReader): String {
    return if (reader.peek() == com.squareup.moshi.JsonReader.Token.NULL) {
      reader.nextNull<Unit>()
      ""
    } else {
      reader.nextString()
    }
  }

  private fun readStringOrList(reader: com.squareup.moshi.JsonReader): List<String> {
    return when (reader.peek()) {
      com.squareup.moshi.JsonReader.Token.BEGIN_ARRAY -> {
        val list = mutableListOf<String>()
        reader.beginArray()
        while (reader.hasNext()) {
          if (reader.peek() == com.squareup.moshi.JsonReader.Token.STRING) {
            list.add(reader.nextString())
          } else {
            reader.skipValue()
          }
        }
        reader.endArray()
        list
      }
      com.squareup.moshi.JsonReader.Token.STRING -> listOf(reader.nextString())
      com.squareup.moshi.JsonReader.Token.NULL -> {
        reader.nextNull<Unit>()
        emptyList()
      }
      else -> {
        reader.skipValue()
        emptyList()
      }
    }
  }
}

@JsonClass(generateAdapter = true)
data class LessonSection(
  @Json(name = "heading_fa") val headingFa: String,
  @Json(name = "body_fa") val bodyFa: String,
)

@JsonClass(generateAdapter = true)
data class LessonItem(
  @Json(name = "lesson_id") val lessonId: String,
  @Json(name = "module_fa") val moduleFa: String,
  @Json(name = "title_fa") val titleFa: String,
  @Json(name = "title_en") val titleEn: String = "",
  @Json(name = "summary_fa") val summaryFa: String,
  @Json(name = "estimated_minutes") val estimatedMinutes: Int,
  val difficulty: String,
  @Json(name = "learning_objectives_fa") val learningObjectivesFa: List<String> = emptyList(),
  val sections: List<LessonSection> = emptyList(),
  @Json(name = "key_takeaways_fa") val keyTakeawaysFa: List<String> = emptyList(),
  @Json(name = "related_concept_ids") val relatedConceptIds: List<String> = emptyList(),
  @Json(name = "source_ids") val sourceIds: List<String> = emptyList(),
  @Json(name = "caution_fa") val cautionFa: String,
)

@JsonClass(generateAdapter = true)
data class LessonsPack(
  @Json(name = "content_version") val contentVersion: String,
  val lessons: List<LessonItem>,
)

@JsonClass(generateAdapter = true)
data class GlossaryEntry(
  @Json(name = "term_id") val termId: String,
  @Json(name = "term_en") val termEn: String,
  @Json(name = "term_fa") val termFa: String,
  @Json(name = "category_fa") val categoryFa: String,
  @Json(name = "definition_fa") val definitionFa: String,
  @Json(name = "example_fa") val exampleFa: String,
  @Json(name = "formula_or_note_fa") val formulaOrNoteFa: String,
  @Json(name = "related_lesson_ids") val relatedLessonIds: List<String> = emptyList(),
  @Json(name = "related_concept_ids") val relatedConceptIds: List<String> = emptyList(),
  @Json(name = "source_ids") val sourceIds: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GlossaryPack(
  @Json(name = "content_version") val contentVersion: String,
  val glossary: List<GlossaryEntry>,
)

@JsonClass(generateAdapter = true)
data class ChecklistItem(
  @Json(name = "item_id") val itemId: String,
  @Json(name = "text_fa") val textFa: String,
  val critical: Boolean = false,
  @Json(name = "completion_rule") val completionRule: String,
)

@JsonClass(generateAdapter = true)
data class ChecklistSpec(
  @Json(name = "checklist_id") val checklistId: String,
  @Json(name = "title_fa") val titleFa: String,
  @Json(name = "category_code") val categoryCode: String,
  @Json(name = "stage_fa") val stageFa: String,
  @Json(name = "description_fa") val descriptionFa: String,
  val items: List<ChecklistItem> = emptyList(),
  @Json(name = "source_ids") val sourceIds: List<String> = emptyList(),
  @Json(name = "disclaimer_fa") val disclaimerFa: String,
  @Json(name = "related_lesson_ids") val relatedLessonIds: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ChecklistsPack(
  @Json(name = "content_version") val contentVersion: String,
  val checklists: List<ChecklistSpec>,
)

@JsonClass(generateAdapter = true)
data class CaseStudyItem(
  @Json(name = "case_id") val caseId: String,
  @Json(name = "title_fa") val titleFa: String,
  @Json(name = "topic_fa") val topicFa: String,
  @Json(name = "market_context") val marketContext: String,
  @Json(name = "case_type") val caseType: String,
  @Json(name = "story_fa") val storyFa: String,
  @Json(name = "discussion_questions_fa") val discussionQuestionsFa: List<String> = emptyList(),
  @Json(name = "analysis_fa") val analysisFa: String,
  @Json(name = "recommended_process_fa") val recommendedProcessFa: String,
  @Json(name = "related_concept_ids") val relatedConceptIds: List<String> = emptyList(),
  @Json(name = "related_lesson_ids") val relatedLessonIds: List<String> = emptyList(),
  @Json(name = "source_ids") val sourceIds: List<String> = emptyList(),
  @Json(name = "disclaimer_fa") val disclaimerFa: String,
)

@JsonClass(generateAdapter = true)
data class CaseStudiesPack(
  @Json(name = "content_version") val contentVersion: String,
  @Json(name = "case_studies") val caseStudies: List<CaseStudyItem>,
)

@JsonClass(generateAdapter = true)
data class DailyExerciseItem(
  @Json(name = "exercise_id") val exerciseId: String,
  @Json(name = "title_fa") val titleFa: String,
  @Json(name = "goal_fa") val goalFa: String,
  @Json(name = "estimated_minutes") val estimatedMinutes: Int,
  @Json(name = "instructions_fa") val instructionsFa: List<String> = emptyList(),
  @Json(name = "reflection_questions_fa") val reflectionQuestionsFa: List<String> = emptyList(),
  @Json(name = "completion_criteria_fa") val completionCriteriaFa: String,
  @Json(name = "related_concept_ids") val relatedConceptIds: List<String> = emptyList(),
  @Json(name = "related_lesson_ids") val relatedLessonIds: List<String> = emptyList(),
  @Json(name = "source_ids") val sourceIds: List<String> = emptyList(),
  @Json(name = "disclaimer_fa") val disclaimerFa: String,
)

@JsonClass(generateAdapter = true)
data class DailyExercisesPack(
  @Json(name = "content_version") val contentVersion: String,
  @Json(name = "daily_exercises") val dailyExercises: List<DailyExerciseItem>,
)

data class RiskGuideItem(
  @Json(name = "guide_id") val guideId: String,
  @Json(name = "title_fa") val titleFa: String,
  @Json(name = "overview_fa") val overviewFa: String,
  @Json(name = "formula_or_method_fa") val formulaOrMethodFa: String,
  @Json(name = "worked_example_fa") val workedExampleFa: String,
  @Json(name = "limitations_fa") val limitationsFa: String,
  @Json(name = "practical_checks_fa") val practicalChecksFa: List<String> = emptyList(),
  @Json(name = "source_ids") val sourceIds: List<String> = emptyList(),
  @Json(name = "disclaimer_fa") val disclaimerFa: String,
)

@JsonClass(generateAdapter = true)
data class RiskGuidesPack(
  @Json(name = "content_version") val contentVersion: String,
  @Json(name = "risk_guides") val riskGuides: List<RiskGuideItem>,
)

@JsonClass(generateAdapter = true)
data class SourcesAdditionsPack(
  @Json(name = "content_version") val contentVersion: String,
  val references: List<SourceReference>,
)

@JsonClass(generateAdapter = true)
data class ManifestFileSpec(
  val count: Int,
  @Json(name = "id_prefix") val idPrefix: String,
  @Json(name = "id_range") val idRange: String? = null,
  @Json(name = "top_level_key") val topLevelKey: String,
)

@JsonClass(generateAdapter = true)
data class ContentPackManifest(
  val product: String,
  @Json(name = "content_pack") val contentPack: String,
  @Json(name = "content_version") val contentVersion: String,
  val locale: String,
  val direction: String,
  @Json(name = "offline_first") val offlineFirst: Boolean,
  @Json(name = "ai_required") val aiRequired: Boolean,
  @Json(name = "api_required") val apiRequired: Boolean,
  @Json(name = "non_destructive") val nonDestructive: Boolean,
  @Json(name = "existing_assets_must_remain_unchanged") val existingAssetsMustRemainUnchanged: List<String> = emptyList(),
  val files: Map<String, ManifestFileSpec> = emptyMap(),
  @Json(name = "notes_fa") val notesFa: List<String> = emptyList(),
)
