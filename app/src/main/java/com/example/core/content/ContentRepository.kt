package com.example.core.content

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

data class ContentValidationReport(
  val isValid: Boolean,
  val contentVersion: String,
  val conceptCount: Int,
  val questionCount: Int,
  val scenarioCount: Int,
  val sourceCount: Int,
  val warnings: List<String>,
)

class ContentRepository(private val context: Context) {

  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private var cachedConcepts: List<ConceptItem>? = null
  private var cachedQuestions: List<QuestionItem>? = null
  private var cachedScenarios: List<ScenarioItem>? = null
  private var cachedSources: List<SourceReference>? = null
  private var cachedScoringRules: ScoringRulesPack? = null
  private var cachedReport: ContentValidationReport? = null

  private val lock = Any()

  fun ensureLoaded() {
    if (cachedConcepts != null) return
    synchronized(lock) {
      if (cachedConcepts != null) return
      val warnings = mutableListOf<String>()

      val conceptsPack =
        readAssetJson("content/concepts.json", ConceptsPack::class.java)
          ?: ConceptsPack("unavailable", emptyList()).also {
            warnings.add("فایل concepts.json بارگذاری نشد.")
          }
      val questionsPack =
        readAssetJson("content/questions.json", QuestionsPack::class.java)
          ?: QuestionsPack("unavailable", emptyList()).also {
            warnings.add("فایل questions.json بارگذاری نشد.")
          }
      val scenariosPack =
        readAssetJson("content/scenarios.json", ScenariosPack::class.java)
          ?: ScenariosPack("unavailable", emptyList()).also {
            warnings.add("فایل scenarios.json بارگذاری نشد.")
          }
      val sourcesPack =
        readAssetJson("content/sources.json", SourcesPack::class.java)
          ?: SourcesPack("unavailable", emptyList()).also {
            warnings.add("فایل sources.json بارگذاری نشد.")
          }
      val scoringRulesPack =
        readAssetJson("content/scoring_rules.json", ScoringRulesPack::class.java)
          ?: defaultScoringFallback().also {
            warnings.add("فایل scoring_rules.json بارگذاری نشد؛ از قواعد پیش‌فرض استفاده شد.")
          }

      cachedConcepts = conceptsPack.concepts
      cachedQuestions = questionsPack.questions
      cachedScenarios = scenariosPack.scenarios
      cachedSources = sourcesPack.references
      cachedScoringRules = scoringRulesPack

      val conceptIds = conceptsPack.concepts.map { it.conceptId }.toSet()
      val orphanQuestions = questionsPack.questions.count { it.conceptId !in conceptIds }
      val orphanScenarios = scenariosPack.scenarios.count { it.conceptId !in conceptIds }
      if (orphanQuestions > 0) warnings.add("$orphanQuestions سؤال بدون مفهوم مرجع یافت شد.")
      if (orphanScenarios > 0) warnings.add("$orphanScenarios سناریو بدون مفهوم مرجع یافت شد.")

      cachedReport =
        ContentValidationReport(
          isValid = warnings.isEmpty(),
          contentVersion = scoringRulesPack.contentVersion,
          conceptCount = conceptsPack.concepts.size,
          questionCount = questionsPack.questions.size,
          scenarioCount = scenariosPack.scenarios.size,
          sourceCount = sourcesPack.references.size,
          warnings = warnings,
        )
    }
  }

  private fun <T> readAssetJson(path: String, clazz: Class<T>): T? {
    return runCatching {
      context.assets.open(path).bufferedReader(Charsets.UTF_8).use { reader ->
        moshi.adapter(clazz).fromJson(reader.readText())
      }
    }.getOrNull()
  }

  private fun defaultScoringFallback(): ScoringRulesPack =
    ScoringRulesPack(
      product = "TradePause",
      contentVersion = "1.0.0-fa-draft",
      locale = "fa-IR",
      direction = "rtl",
      offlineFirst = true,
      aiRequired = false,
      apiRequired = false,
      contentCounts = ContentCounts(0, 0, 0, 0),
      assessmentDesign =
        AssessmentDesign(
          questionScale =
            listOf(
              LikertOption(0, "هرگز"),
              LikertOption(1, "به‌ندرت"),
              LikertOption(2, "گاهی"),
              LikertOption(3, "اغلب"),
              LikertOption(4, "تقریباً همیشه"),
            ),
          scoring =
            ScoringConfig(
              rawPerItem = "0..4",
              normalizedPercentFormula = "(sum_of_answer_scores / (4 * answered_item_count)) * 100",
              suggestedBands =
                listOf(
                  ScoringBand(0, 24, "فراوانی گزارش‌شده پایین", "در پاسخ‌های این نوبت رفتار هدف کمتر گزارش شده است."),
                  ScoringBand(25, 49, "نشانه قابل‌توجه برای بازبینی", "برخی موقعیت‌ها ارزش توجه و تمرین دارند."),
                  ScoringBand(50, 74, "فراوانی گزارش‌شده نسبتاً بالا", "این الگو در پاسخ‌ها تکرار شده؛ بهتر است با ژورنال تطبیق داده شود."),
                  ScoringBand(75, 100, "فراوانی گزارش‌شده بالا", "این الگو در خودارزیابی پرتکرار است و ارزش بازبینی ساختارمند دارد."),
                ),
              cautionFa = "این بازه‌ها صرفاً قواعد محصول برای بازخورد آموزشی هستند؛ تشخیص بالینی نیستند.",
            ),
          selectionGuidanceFa = "برای هر نوبت ۵ تا ۱۲ سؤال مرتبط انتخاب شود.",
        ),
    )

  fun getValidationReport(): ContentValidationReport {
    ensureLoaded()
    return cachedReport!!
  }

  fun getContentVersion(): String {
    ensureLoaded()
    return cachedScoringRules?.contentVersion ?: "1.0.0-fa-draft"
  }

  fun getConcepts(): List<ConceptItem> {
    ensureLoaded()
    return cachedConcepts.orEmpty()
  }

  fun getConceptById(conceptId: String): ConceptItem? =
    getConcepts().firstOrNull { it.conceptId == conceptId }

  fun getQuestions(): List<QuestionItem> {
    ensureLoaded()
    return cachedQuestions.orEmpty()
  }

  fun getQuestionById(questionId: String): QuestionItem? =
    getQuestions().firstOrNull { it.questionId == questionId }

  fun getQuestionsForConcept(conceptId: String): List<QuestionItem> =
    getQuestions().filter { it.conceptId == conceptId }

  fun getScenarios(): List<ScenarioItem> {
    ensureLoaded()
    return cachedScenarios.orEmpty()
  }

  fun getScenarioById(scenarioId: String): ScenarioItem? =
    getScenarios().firstOrNull { it.scenarioId == scenarioId }

  fun getScenariosForConcept(conceptId: String): List<ScenarioItem> =
    getScenarios().filter { it.conceptId == conceptId }

  fun getSources(): List<SourceReference> {
    ensureLoaded()
    return cachedSources.orEmpty()
  }

  fun getSourcesByIds(ids: List<String>): List<SourceReference> {
    val set = ids.toSet()
    return getSources().filter { it.sourceId in set }
  }

  fun getScoringRules(): ScoringRulesPack {
    ensureLoaded()
    return cachedScoringRules ?: defaultScoringFallback()
  }

  fun getCategoryForConcept(concept: ConceptItem): KnowledgeCategory {
    return when (concept.conceptId) {
      "TP-C009", "TP-C010", "TP-C011", "TP-C021", "TP-C023", "TP-C024" ->
        KnowledgeCategory.BEHAVIORAL_ECONOMICS
      "TP-C015", "TP-C031", "TP-C045", "TP-C046", "TP-C047", "TP-C048", "TP-C049", "TP-C050" ->
        KnowledgeCategory.BLACK_SWAN_RISK
      "TP-C017", "TP-C018", "TP-C019", "TP-C035", "TP-C036", "TP-C039" ->
        KnowledgeCategory.TRADING_PSYCHOLOGY
      "TP-C002", "TP-C014", "TP-C025", "TP-C026", "TP-C032", "TP-C033", "TP-C034", "TP-C043", "TP-C044" ->
        KnowledgeCategory.DECISION_SCIENCE
      else -> KnowledgeCategory.COGNITIVE_BIASES
    }
  }

  fun getConceptsByCategory(category: KnowledgeCategory): List<ConceptItem> {
    return if (category == KnowledgeCategory.LEARNING_LAB) {
      getConcepts()
    } else {
      getConcepts().filter { getCategoryForConcept(it) == category }
    }
  }

  fun getRelatedConcepts(conceptId: String, limit: Int = 4): List<ConceptItem> {
    val current = getConceptById(conceptId) ?: return emptyList()
    val category = getCategoryForConcept(current)
    return getConcepts()
      .filter { it.conceptId != conceptId }
      .sortedByDescending { other ->
        var score = 0
        if (getCategoryForConcept(other) == category) score += 2
        if (other.domain == current.domain) score += 2
        score += other.sourceIds.count { it in current.sourceIds }
        score
      }
      .take(limit)
  }

  fun linkedFeatureForConcept(conceptId: String): Pair<String, String> {
    return when (conceptId) {
      "TP-C001", "TP-C002", "TP-C004" -> "مکث و ارزیابی پیش از معامله" to "trade_guard"
      "TP-C008", "TP-C027", "TP-C040" -> "ابزار وکیل شیطان" to "trade_guard"
      "TP-C009", "TP-C010", "TP-C011", "TP-C020", "TP-C035" -> "تحلیل معاملات و ضررها" to "journal"
      "TP-C012", "TP-C026", "TP-C028", "TP-C043" -> "کالیبراسیون اعتماد و پروفایل ذهنی" to "mindset"
      "TP-C014" -> "تفکیک کیفیت تصمیم از نتیجه (قرارداد معاملاتی)" to "journal"
      "TP-C018", "TP-C019", "TP-C036", "TP-C039" -> "تشخیص تیلت و دوره آرام‌سازی" to "cooldown"
      "TP-C045", "TP-C046", "TP-C047", "TP-C048", "TP-C049", "TP-C050" -> "آزمایشگاه ریسک و شبیه‌ساز سناریو" to "risk_lab"
      else -> "آزمون رفتاری و قوانین شخصی" to "rules"
    }
  }
}
