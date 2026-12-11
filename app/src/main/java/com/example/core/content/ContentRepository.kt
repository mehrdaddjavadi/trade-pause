package com.example.core.content

import android.content.Context
import com.example.core.localization.PersianUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

enum class LessonProgressStatus(val labelFa: String) {
  NOT_STARTED("شروع‌نشده"),
  IN_PROGRESS("در حال مطالعه"),
  COMPLETED("تکمیل‌شده"),
}

data class ContentValidationReport(
  val isValid: Boolean,
  val contentVersion: String,
  val conceptCount: Int,
  val questionCount: Int,
  val scenarioCount: Int,
  val sourceCount: Int,
  val warnings: List<String>,
  val baseSourceCount: Int = 0,
  val additionalSourceCount: Int = 0,
  val lessonCount: Int = 0,
  val glossaryCount: Int = 0,
  val checklistCount: Int = 0,
  val caseStudyCount: Int = 0,
  val dailyExerciseCount: Int = 0,
  val riskGuideCount: Int = 0,
  val manifestMatches: Boolean = false,
  val duplicateIds: List<String> = emptyList(),
  val orphanReferences: List<String> = emptyList(),
  val originalAssetScenarioCount: Int = 0,
  val additionalAssetScenarioCount: Int = 0,
  val combinedScenarioCount: Int = 0,
  val activeScenarioCount: Int = 0,
  val behavioralQuestionCount: Int = 0,
  val totalActiveAssessmentCount: Int = 0,
  val duplicateScenarioIdsCount: Int = 0,
  val invalidConceptReferencesCount: Int = 0,
  val invalidSourceReferencesCount: Int = 0,
)

class ContentRepository(private val context: Context) {

  private val moshi: Moshi =
    Moshi.Builder()
      .add(RiskGuideItem::class.java, RiskGuideItemJsonAdapter())
      .addLast(KotlinJsonAdapterFactory())
      .build()

  private var cachedConcepts: List<ConceptItem>? = null
  private var cachedQuestions: List<QuestionItem>? = null
  private var cachedScenarios: List<ScenarioItem>? = null
  private var cachedBaseSources: List<SourceReference>? = null
  private var cachedAdditionalSources: List<SourceReference>? = null
  private var cachedMergedSources: List<SourceReference>? = null
  private var cachedScoringRules: ScoringRulesPack? = null
  private var cachedLessons: List<LessonItem>? = null
  private var cachedGlossary: List<GlossaryEntry>? = null
  private var cachedChecklists: List<ChecklistSpec>? = null
  private var cachedCaseStudies: List<CaseStudyItem>? = null
  private var cachedDailyExercises: List<DailyExerciseItem>? = null
  private var cachedRiskGuides: List<RiskGuideItem>? = null
  private var cachedManifest: ContentPackManifest? = null
  private var cachedReport: ContentValidationReport? = null

  private val lock = Any()

  fun ensureLoaded() {
    if (cachedConcepts != null) return
    synchronized(lock) {
      if (cachedConcepts != null) return
      val warnings = mutableListOf<String>()
      val duplicateIds = mutableListOf<String>()
      val orphanRefs = mutableListOf<String>()

      val conceptsPack =
        readAssetJson("content/concepts.json", ConceptsPack::class.java, warnings)
          ?: ConceptsPack("unavailable", emptyList())
      val questionsPack =
        readAssetJson("content/questions.json", QuestionsPack::class.java, warnings)
          ?: QuestionsPack("unavailable", emptyList())
      val scenariosPack =
        readAssetJson("content/scenarios.json", ScenariosPack::class.java, warnings)
          ?: ScenariosPack("unavailable", emptyList())
      val expandedScenariosPack =
        readAssetJson("content/scenarios_expanded_v2.json", ScenariosPack::class.java, warnings)
          ?: ScenariosPack("unavailable", emptyList())
      val sourcesPack =
        readAssetJson("content/sources.json", SourcesPack::class.java, warnings)
          ?: SourcesPack("unavailable", emptyList())
      val scoringRulesPack =
        readAssetJson("content/scoring_rules.json", ScoringRulesPack::class.java, warnings)
          ?: defaultScoringFallback().also {
            warnings.add("content/scoring_rules.json: از قواعد پیش‌فرض استفاده شد.")
          }

      val lessonsPack =
        readAssetJson("content/lessons.json", LessonsPack::class.java, warnings)
          ?: LessonsPack("unavailable", emptyList())
      val glossaryPack =
        readAssetJson("content/glossary.json", GlossaryPack::class.java, warnings)
          ?: GlossaryPack("unavailable", emptyList())
      val checklistsPack =
        readAssetJson("content/checklists.json", ChecklistsPack::class.java, warnings)
          ?: ChecklistsPack("unavailable", emptyList())
      val caseStudiesPack =
        readAssetJson("content/case_studies.json", CaseStudiesPack::class.java, warnings)
          ?: CaseStudiesPack("unavailable", emptyList())
      val dailyExercisesPack =
        readAssetJson("content/daily_exercises.json", DailyExercisesPack::class.java, warnings)
          ?: DailyExercisesPack("unavailable", emptyList())
      val riskGuidesPack =
        readAssetJson("content/risk_guides.json", RiskGuidesPack::class.java, warnings)
          ?: RiskGuidesPack("unavailable", emptyList())
      val sourcesAdditionsPack =
        readAssetJson("content/sources_additions.json", SourcesAdditionsPack::class.java, warnings)
          ?: SourcesAdditionsPack("unavailable", emptyList())
      val manifest =
        readAssetJson("content/manifest.json", ContentPackManifest::class.java, warnings)

      val mergedSources =
        mergeSources(
          baseSources = sourcesPack.references,
          additions = sourcesAdditionsPack.references,
          warnings = warnings,
          duplicateIds = duplicateIds,
        )

      val duplicateScenarioIdsCounter = intArrayOf(0)
      val combinedScenarios =
        mergeScenarios(
          baseScenarios = scenariosPack.scenarios,
          additionalScenarios = expandedScenariosPack.scenarios,
          warnings = warnings,
          duplicateIds = duplicateIds,
          duplicateCounter = duplicateScenarioIdsCounter,
        )

      cachedConcepts = conceptsPack.concepts
      cachedQuestions = questionsPack.questions
      cachedScenarios = combinedScenarios
      cachedBaseSources = sourcesPack.references
      cachedAdditionalSources = sourcesAdditionsPack.references
      cachedMergedSources = mergedSources
      cachedScoringRules = scoringRulesPack
      cachedLessons = lessonsPack.lessons
      cachedGlossary = glossaryPack.glossary
      cachedChecklists = checklistsPack.checklists
      cachedCaseStudies = caseStudiesPack.caseStudies
      cachedDailyExercises = dailyExercisesPack.dailyExercises
      cachedRiskGuides = riskGuidesPack.riskGuides
      cachedManifest = manifest

      val invalidConceptRefsCounter = intArrayOf(0)
      val invalidSourceRefsCounter = intArrayOf(0)
      val manifestMatches =
        validateAllContent(
          concepts = conceptsPack.concepts,
          questions = questionsPack.questions,
          scenarios = combinedScenarios,
          mergedSources = mergedSources,
          lessons = lessonsPack.lessons,
          glossary = glossaryPack.glossary,
          checklists = checklistsPack.checklists,
          caseStudies = caseStudiesPack.caseStudies,
          dailyExercises = dailyExercisesPack.dailyExercises,
          riskGuides = riskGuidesPack.riskGuides,
          additionsSources = sourcesAdditionsPack.references,
          manifest = manifest,
          warnings = warnings,
          duplicateIds = duplicateIds,
          orphanRefs = orphanRefs,
          invalidScenarioConceptCounter = invalidConceptRefsCounter,
          invalidScenarioSourceCounter = invalidSourceRefsCounter,
        )

      val questionCount = questionsPack.questions.size
      val combinedScenarioCount = combinedScenarios.size
      cachedReport =
        ContentValidationReport(
          isValid = warnings.isEmpty() && duplicateIds.isEmpty() && orphanRefs.isEmpty() && manifestMatches,
          contentVersion = scoringRulesPack.contentVersion,
          conceptCount = conceptsPack.concepts.size,
          questionCount = questionCount,
          scenarioCount = combinedScenarioCount,
          sourceCount = mergedSources.size,
          warnings = warnings.toList(),
          baseSourceCount = sourcesPack.references.size,
          additionalSourceCount = sourcesAdditionsPack.references.size,
          lessonCount = lessonsPack.lessons.size,
          glossaryCount = glossaryPack.glossary.size,
          checklistCount = checklistsPack.checklists.size,
          caseStudyCount = caseStudiesPack.caseStudies.size,
          dailyExerciseCount = dailyExercisesPack.dailyExercises.size,
          riskGuideCount = riskGuidesPack.riskGuides.size,
          manifestMatches = manifestMatches,
          duplicateIds = duplicateIds.toList(),
          orphanReferences = orphanRefs.toList(),
          originalAssetScenarioCount = scenariosPack.scenarios.size,
          additionalAssetScenarioCount = expandedScenariosPack.scenarios.size,
          combinedScenarioCount = combinedScenarioCount,
          activeScenarioCount = combinedScenarioCount,
          behavioralQuestionCount = questionCount,
          totalActiveAssessmentCount = questionCount + combinedScenarioCount,
          duplicateScenarioIdsCount = duplicateScenarioIdsCounter[0],
          invalidConceptReferencesCount = invalidConceptRefsCounter[0],
          invalidSourceReferencesCount = invalidSourceRefsCounter[0],
        )
    }
  }

  private fun <T> readAssetJson(path: String, clazz: Class<T>, warnings: MutableList<String>): T? {
    return try {
      context.assets.open(path).bufferedReader(Charsets.UTF_8).use { reader ->
        val parsed = moshi.adapter(clazz).fromJson(reader.readText())
        if (parsed == null) {
          warnings.add("$path: خروجی پارس JSON تهی بود.")
        }
        parsed
      }
    } catch (e: Exception) {
      warnings.add("$path: خطا در بارگذاری یا خواندن JSON (${e.javaClass.simpleName}: ${e.message ?: "نامشخص"})")
      null
    }
  }

  private fun validateAllContent(
    concepts: List<ConceptItem>,
    questions: List<QuestionItem>,
    scenarios: List<ScenarioItem>,
    mergedSources: List<SourceReference>,
    lessons: List<LessonItem>,
    glossary: List<GlossaryEntry>,
    checklists: List<ChecklistSpec>,
    caseStudies: List<CaseStudyItem>,
    dailyExercises: List<DailyExerciseItem>,
    riskGuides: List<RiskGuideItem>,
    additionsSources: List<SourceReference>,
    manifest: ContentPackManifest?,
    warnings: MutableList<String>,
    duplicateIds: MutableList<String>,
    orphanRefs: MutableList<String>,
    invalidScenarioConceptCounter: IntArray = intArrayOf(0),
    invalidScenarioSourceCounter: IntArray = intArrayOf(0),
  ): Boolean {
    fun checkUnique(file: String, ids: List<String>, existingPool: Set<String> = emptySet()) {
      val seen = mutableSetOf<String>()
      ids.forEach { id ->
        if (id.isBlank()) {
          warnings.add("$file: شناسه خالی یافت شد.")
        } else if (!seen.add(id)) {
          val msg = "$file: شناسه تکراری ($id)"
          duplicateIds.add(msg)
          warnings.add(msg)
        } else if (id in existingPool) {
          val msg = "$file: تداخل شناسه با محتوای موجود ($id)"
          duplicateIds.add(msg)
          warnings.add(msg)
        }
      }
    }

    val conceptIdSet = concepts.map { it.conceptId }.toSet()
    val questionIdSet = questions.map { it.questionId }.toSet()
    val scenarioIdSet = scenarios.map { it.scenarioId }.toSet()
    val existingPool = conceptIdSet + questionIdSet + scenarioIdSet

    checkUnique("concepts.json", concepts.map { it.conceptId })
    checkUnique("questions.json", questions.map { it.questionId })
    checkUnique("lessons.json", lessons.map { it.lessonId }, existingPool)
    checkUnique("glossary.json", glossary.map { it.termId }, existingPool)
    checkUnique("checklists.json", checklists.map { it.checklistId }, existingPool)
    checkUnique("case_studies.json", caseStudies.map { it.caseId }, existingPool)
    checkUnique("daily_exercises.json", dailyExercises.map { it.exerciseId }, existingPool)
    checkUnique("risk_guides.json", riskGuides.map { it.guideId }, existingPool)

    val lessonIdSet = lessons.map { it.lessonId }.toSet()
    val sourceIdSet = mergedSources.map { it.sourceId }.toSet()

    val orphanQuestions = questions.count { it.conceptId !in conceptIdSet }
    val orphanScenarios = scenarios.count { it.conceptId !in conceptIdSet }
    invalidScenarioConceptCounter[0] = orphanScenarios
    if (orphanQuestions > 0) {
      val msg = "$orphanQuestions سؤال بدون مفهوم مرجع یافت شد."
      orphanRefs.add(msg)
      warnings.add(msg)
    }
    if (orphanScenarios > 0) {
      val msg = "$orphanScenarios سناریو بدون مفهوم مرجع یافت شد."
      orphanRefs.add(msg)
      warnings.add(msg)
    }

    scenarios.forEach { sc ->
      val invalidSources = sc.sourceIds.filter { it !in sourceIdSet }
      if (invalidSources.isNotEmpty()) {
        invalidScenarioSourceCounter[0] += invalidSources.size
        invalidSources.forEach { bad ->
          val msg = "scenarios[${sc.scenarioId}]: شناسه منبع نامعتبر ($bad)"
          orphanRefs.add(msg)
          warnings.add(msg)
        }
      }
      if (sc.titleFa.isBlank() || sc.scenarioFa.isBlank() || sc.promptFa.isBlank() ||
        sc.explanationFa.isBlank() || sc.learningActionFa.isBlank() || sc.reflectionQuestionFa.isBlank() ||
        sc.disclaimerFa.isBlank()
      ) {
        warnings.add("scenarios[${sc.scenarioId}]: فیلد متنی فارسی ضروری سناریو خالی است.")
      }
      if (sc.options.size != 4 || sc.options.any { it.textFa.isBlank() || it.feedbackFa.isBlank() || it.optionId.isBlank() }) {
        warnings.add("scenarios[${sc.scenarioId}]: گزینه‌های سناریو ناقص هستند.")
      }
      if (sc.options.none { it.optionId == sc.processPreferredOption }) {
        warnings.add("scenarios[${sc.scenarioId}]: گزینه فرایندمحور ترجیحی نامعتبر است (${sc.processPreferredOption}).")
      }
    }

    fun checkRefs(
      recordLabel: String,
      relatedConcepts: List<String> = emptyList(),
      relatedLessons: List<String> = emptyList(),
      sourceIds: List<String> = emptyList(),
    ) {
      relatedConcepts.filter { it !in conceptIdSet }.forEach { bad ->
        val msg = "$recordLabel: شناسه مفهوم نامعتبر ($bad)"
        orphanRefs.add(msg)
        warnings.add(msg)
      }
      relatedLessons.filter { it !in lessonIdSet }.forEach { bad ->
        val msg = "$recordLabel: شناسه درس نامعتبر ($bad)"
        orphanRefs.add(msg)
        warnings.add(msg)
      }
      sourceIds.filter { it !in sourceIdSet }.forEach { bad ->
        val msg = "$recordLabel: شناسه منبع نامعتبر ($bad)"
        orphanRefs.add(msg)
        warnings.add(msg)
      }
    }

    lessons.forEach { l ->
      checkRefs("lessons.json[${l.lessonId}]", relatedConcepts = l.relatedConceptIds, sourceIds = l.sourceIds)
      if (l.moduleFa.isBlank() || l.titleFa.isBlank() || l.summaryFa.isBlank() || l.cautionFa.isBlank()) {
        warnings.add("lessons.json[${l.lessonId}]: فیلد متنی فارسی ضروری خالی است.")
      }
      if (l.learningObjectivesFa.isEmpty() || l.learningObjectivesFa.any { it.isBlank() }) {
        warnings.add("lessons.json[${l.lessonId}]: اهداف یادگیری خالی یا ناقص است.")
      }
      if (l.sections.isEmpty() || l.sections.any { it.headingFa.isBlank() || it.bodyFa.isBlank() }) {
        warnings.add("lessons.json[${l.lessonId}]: بخش‌های درس خالی یا ناقص است.")
      }
      if (l.keyTakeawaysFa.isEmpty() || l.keyTakeawaysFa.any { it.isBlank() }) {
        warnings.add("lessons.json[${l.lessonId}]: نکات کلیدی خالی است.")
      }
    }

    glossary.forEach { g ->
      checkRefs(
        "glossary.json[${g.termId}]",
        relatedConcepts = g.relatedConceptIds,
        relatedLessons = g.relatedLessonIds,
        sourceIds = g.sourceIds,
      )
      if (g.termFa.isBlank() || g.termEn.isBlank() || g.categoryFa.isBlank() || g.definitionFa.isBlank()) {
        warnings.add("glossary.json[${g.termId}]: فیلد ضروری واژه خالی است.")
      }
    }

    checklists.forEach { cl ->
      checkRefs("checklists.json[${cl.checklistId}]", relatedLessons = cl.relatedLessonIds, sourceIds = cl.sourceIds)
      if (cl.titleFa.isBlank() || cl.stageFa.isBlank() || cl.descriptionFa.isBlank() || cl.disclaimerFa.isBlank()) {
        warnings.add("checklists.json[${cl.checklistId}]: فیلد ضروری چک‌لیست خالی است.")
      }
      if (cl.items.isEmpty()) {
        warnings.add("checklists.json[${cl.checklistId}]: لیست گزینه‌ها خالی است.")
      }
      val itemIds = mutableSetOf<String>()
      cl.items.forEach { item ->
        if (item.itemId.isBlank() || !itemIds.add(item.itemId)) {
          val msg = "checklists.json[${cl.checklistId}]: شناسه آیتم تکراری یا خالی (${item.itemId})"
          duplicateIds.add(msg)
          warnings.add(msg)
        }
        if (item.textFa.isBlank() || item.completionRule.isBlank()) {
          warnings.add("checklists.json[${cl.checklistId}/${item.itemId}]: متن یا قاعده آیتم خالی است.")
        }
      }
    }

    caseStudies.forEach { cs ->
      checkRefs(
        "case_studies.json[${cs.caseId}]",
        relatedConcepts = cs.relatedConceptIds,
        relatedLessons = cs.relatedLessonIds,
        sourceIds = cs.sourceIds,
      )
      if (cs.titleFa.isBlank() || cs.topicFa.isBlank() || cs.storyFa.isBlank() || cs.analysisFa.isBlank() || cs.recommendedProcessFa.isBlank()) {
        warnings.add("case_studies.json[${cs.caseId}]: فیلد فارسی پرونده خالی است.")
      }
      val hasFictionalLabel = cs.caseType.contains("فرضی") || cs.caseType.contains("آموزشی")
      val hasFictionalDisclaimer = cs.disclaimerFa.contains("ساختگی") || cs.disclaimerFa.contains("فرضی") || cs.disclaimerFa.contains("آموزشی")
      if (!hasFictionalLabel || !hasFictionalDisclaimer) {
        warnings.add("case_studies.json[${cs.caseId}]: برچسب یا سلب‌مسئولیت فرضی/آموزشی کامل نیست.")
      }
    }

    dailyExercises.forEach { ex ->
      checkRefs(
        "daily_exercises.json[${ex.exerciseId}]",
        relatedConcepts = ex.relatedConceptIds,
        relatedLessons = ex.relatedLessonIds,
        sourceIds = ex.sourceIds,
      )
      if (ex.titleFa.isBlank() || ex.goalFa.isBlank() || ex.completionCriteriaFa.isBlank() || ex.disclaimerFa.isBlank()) {
        warnings.add("daily_exercises.json[${ex.exerciseId}]: فیلد ضروری تمرین خالی است.")
      }
      if (ex.instructionsFa.isEmpty() || ex.reflectionQuestionsFa.isEmpty()) {
        warnings.add("daily_exercises.json[${ex.exerciseId}]: دستورالعمل یا پرسش بازاندیشی خالی است.")
      }
    }

    riskGuides.forEach { rg ->
      checkRefs("risk_guides.json[${rg.guideId}]", sourceIds = rg.sourceIds)
      if (rg.titleFa.isBlank() || rg.overviewFa.isBlank() || rg.formulaOrMethodFa.isBlank() || rg.workedExampleFa.isBlank()) {
        warnings.add("risk_guides.json[${rg.guideId}]: فیلد فارسی راهنمای ریسک خالی است.")
      }
      if (rg.limitationsFa.isBlank() || rg.disclaimerFa.isBlank()) {
        warnings.add("risk_guides.json[${rg.guideId}]: محدودیت‌ها یا سلب‌مسئولیت مفروضات خالی است.")
      }
    }

    if (manifest == null) {
      warnings.add("manifest.json: مانیفست بسته محتوا بارگذاری نشد.")
      return false
    }

    val expectedCounts =
      mapOf(
        "lessons.json" to lessons.size,
        "glossary.json" to glossary.size,
        "checklists.json" to checklists.size,
        "case_studies.json" to caseStudies.size,
        "daily_exercises.json" to dailyExercises.size,
        "risk_guides.json" to riskGuides.size,
        "sources_additions.json" to additionsSources.size,
      )

    var allCountsMatch = true
    expectedCounts.forEach { (fileName, actual) ->
      val spec = manifest.files[fileName]
      if (spec == null || spec.count != actual) {
        allCountsMatch = false
        warnings.add("manifest.json[$fileName]: مغایرت تعداد (مانیفست=${spec?.count}, واقعی=$actual)")
      }
    }
    return allCountsMatch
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

  fun getManifest(): ContentPackManifest? {
    ensureLoaded()
    return cachedManifest
  }

  fun getConcepts(): List<ConceptItem> {
    ensureLoaded()
    return cachedConcepts.orEmpty()
  }

  fun getAllConcepts(): List<ConceptItem> = getConcepts()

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

  fun getActiveScenarios(): List<ScenarioItem> = getScenarios()

  fun getScenarioById(scenarioId: String): ScenarioItem? =
    getScenarios().firstOrNull { it.scenarioId == scenarioId }

  fun getScenariosForConcept(conceptId: String): List<ScenarioItem> =
    getScenarios().filter { it.conceptId == conceptId }

  fun getScenarioDifficulties(): List<String> =
    getScenarios().map { it.difficulty.trim() }.filter { it.isNotEmpty() }.distinct()

  fun getScenarioMarketContexts(): List<String> =
    getScenarios().map { it.marketContext.trim() }.filter { it.isNotEmpty() }.distinct()

  fun getRandomScenarios(
    count: Int,
    conceptId: String? = null,
    difficulty: String? = null,
    marketContext: String? = null,
    seed: Long? = null,
  ): List<ScenarioItem> =
    com.example.domain.engines.ScenarioSelectionEngine()
      .selectBalancedScenarios(
        allScenarios = getActiveScenarios(),
        requestedCount = count,
        criteria =
          com.example.domain.engines.ScenarioFilterCriteria(
            conceptId = conceptId,
            difficulty = difficulty,
            marketContext = marketContext,
          ),
        seed = seed,
      )
      .selectedScenarios

  fun getBaseSources(): List<SourceReference> {
    ensureLoaded()
    return cachedBaseSources.orEmpty()
  }

  fun getAdditionalSources(): List<SourceReference> {
    ensureLoaded()
    return cachedAdditionalSources.orEmpty()
  }

  fun getAllSources(): List<SourceReference> {
    ensureLoaded()
    return cachedMergedSources.orEmpty()
  }

  fun getSources(): List<SourceReference> = getAllSources()

  fun getSourcesByIds(ids: List<String>): List<SourceReference> {
    if (ids.isEmpty()) return emptyList()
    val map = getAllSources().associateBy { it.sourceId }
    return ids.distinct().mapNotNull { map[it] }
  }

  fun getScoringRules(): ScoringRulesPack {
    ensureLoaded()
    return cachedScoringRules ?: defaultScoringFallback()
  }

  // --- New Content Pack Getters & Helpers ---

  fun getLessons(): List<LessonItem> {
    ensureLoaded()
    return cachedLessons.orEmpty()
  }

  fun getLessonById(lessonId: String): LessonItem? =
    getLessons().firstOrNull { it.lessonId == lessonId }

  fun getLessonModules(): List<String> =
    getLessons().map { it.moduleFa }.distinct()

  fun searchLessons(
    query: String = "",
    difficulty: String? = null,
    maxMinutes: Int? = null,
    moduleFa: String? = null,
  ): List<LessonItem> {
    val q = PersianUtils.toLatinDigits(query).trim()
    return getLessons().filter { lesson ->
      val matchesQuery =
        q.isEmpty() ||
          lesson.titleFa.contains(q, ignoreCase = true) ||
          lesson.titleEn.contains(q, ignoreCase = true) ||
          lesson.summaryFa.contains(q, ignoreCase = true) ||
          lesson.moduleFa.contains(q, ignoreCase = true)
      val matchesDiff = difficulty.isNullOrBlank() || lesson.difficulty == difficulty
      val matchesTime = maxMinutes == null || lesson.estimatedMinutes <= maxMinutes
      val matchesModule = moduleFa.isNullOrBlank() || lesson.moduleFa == moduleFa
      matchesQuery && matchesDiff && matchesTime && matchesModule
    }
  }

  fun getGlossaryEntries(): List<GlossaryEntry> {
    ensureLoaded()
    return cachedGlossary.orEmpty()
  }

  fun getGlossaryEntryById(termId: String): GlossaryEntry? =
    getGlossaryEntries().firstOrNull { it.termId == termId }

  fun getGlossaryCategories(): List<String> =
    getGlossaryEntries().map { it.categoryFa }.distinct()

  fun searchGlossary(query: String = "", categoryFa: String? = null): List<GlossaryEntry> {
    val q = PersianUtils.toLatinDigits(query).trim()
    return getGlossaryEntries().filter { entry ->
      val matchesQuery =
        q.isEmpty() ||
          entry.termFa.contains(q, ignoreCase = true) ||
          entry.termEn.contains(q, ignoreCase = true) ||
          entry.definitionFa.contains(q, ignoreCase = true)
      val matchesCat = categoryFa.isNullOrBlank() || entry.categoryFa == categoryFa
      matchesQuery && matchesCat
    }
  }

  fun getChecklists(): List<ChecklistSpec> {
    ensureLoaded()
    return cachedChecklists.orEmpty()
  }

  fun getChecklistById(checklistId: String): ChecklistSpec? =
    getChecklists().firstOrNull { it.checklistId == checklistId }

  fun getCaseStudies(): List<CaseStudyItem> {
    ensureLoaded()
    return cachedCaseStudies.orEmpty()
  }

  fun getCaseStudyById(caseId: String): CaseStudyItem? =
    getCaseStudies().firstOrNull { it.caseId == caseId }

  fun getCaseStudyTopics(): List<String> =
    getCaseStudies().map { it.topicFa }.distinct()

  fun getCaseStudyMarketContexts(): List<String> =
    getCaseStudies().map { it.marketContext }.distinct()

  fun filterCaseStudies(
    query: String = "",
    topicFa: String? = null,
    marketContext: String? = null,
  ): List<CaseStudyItem> {
    val q = PersianUtils.toLatinDigits(query).trim()
    return getCaseStudies().filter { cs ->
      val matchesQuery =
        q.isEmpty() ||
          cs.titleFa.contains(q, ignoreCase = true) ||
          cs.topicFa.contains(q, ignoreCase = true) ||
          cs.storyFa.contains(q, ignoreCase = true)
      val matchesTopic = topicFa.isNullOrBlank() || cs.topicFa == topicFa
      val matchesMarket = marketContext.isNullOrBlank() || cs.marketContext == marketContext
      matchesQuery && matchesTopic && matchesMarket
    }
  }

  fun getDailyExercises(): List<DailyExerciseItem> {
    ensureLoaded()
    return cachedDailyExercises.orEmpty()
  }

  fun getDailyExerciseById(exerciseId: String): DailyExerciseItem? =
    getDailyExercises().firstOrNull { it.exerciseId == exerciseId }

  fun getDailyExerciseForDate(
    localDateKey: String = PersianUtils.todayLocalDateKey(),
  ): DailyExerciseItem? = selectDailyExerciseForDate(localDateKey, getDailyExercises())

  fun getRiskGuides(): List<RiskGuideItem> {
    ensureLoaded()
    return cachedRiskGuides.orEmpty()
  }

  fun getRiskGuideById(guideId: String): RiskGuideItem? =
    getRiskGuides().firstOrNull { it.guideId == guideId }

  // --- Existing Concept Helpers ---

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

  companion object {
    fun mergeScenarios(
      baseScenarios: List<ScenarioItem>,
      additionalScenarios: List<ScenarioItem>,
      warnings: MutableList<String> = mutableListOf(),
      duplicateIds: MutableList<String> = mutableListOf(),
      duplicateCounter: IntArray = intArrayOf(0),
    ): List<ScenarioItem> {
      val merged = mutableListOf<ScenarioItem>()
      val seen = mutableSetOf<String>()
      baseScenarios.forEach { sc ->
        if (sc.scenarioId.isBlank()) {
          warnings.add("scenarios.json: شناسه سناریو خالی است.")
        } else if (seen.add(sc.scenarioId)) {
          merged.add(sc)
        } else {
          duplicateCounter[0]++
          val msg = "scenarios.json: شناسه سناریو تکراری (${sc.scenarioId}) رد شد."
          duplicateIds.add(msg)
          warnings.add(msg)
        }
      }
      additionalScenarios.forEach { sc ->
        if (sc.scenarioId.isBlank()) {
          warnings.add("scenarios_expanded_v2.json: شناسه سناریو خالی است.")
        } else if (seen.add(sc.scenarioId)) {
          merged.add(sc)
        } else {
          duplicateCounter[0]++
          val msg = "scenarios_expanded_v2.json: شناسه سناریو تکراری (${sc.scenarioId}) با سناریوهای موجود تداخل دارد و جایگزین نشد."
          duplicateIds.add(msg)
          warnings.add(msg)
        }
      }
      return merged
    }

    fun mergeSources(
      baseSources: List<SourceReference>,
      additions: List<SourceReference>,
      warnings: MutableList<String> = mutableListOf(),
      duplicateIds: MutableList<String> = mutableListOf(),
    ): List<SourceReference> {
      val merged = mutableListOf<SourceReference>()
      val seen = mutableSetOf<String>()
      baseSources.forEach { src ->
        if (src.sourceId.isBlank()) {
          warnings.add("sources.json: شناسه منبع خالی است.")
        } else if (seen.add(src.sourceId)) {
          merged.add(src)
        } else {
          val msg = "sources.json: شناسه منبع تکراری (${src.sourceId}) رد شد."
          duplicateIds.add(msg)
          warnings.add(msg)
        }
      }
      additions.forEach { src ->
        if (src.sourceId.isBlank()) {
          warnings.add("sources_additions.json: شناسه منبع خالی است.")
        } else if (seen.add(src.sourceId)) {
          merged.add(src)
        } else {
          val msg = "sources_additions.json: شناسه منبع تکراری (${src.sourceId}) با منابع موجود تداخل دارد و جایگزین نشد."
          duplicateIds.add(msg)
          warnings.add(msg)
        }
      }
      return merged
    }

    fun selectDailyExerciseForDate(
      localDateKey: String,
      exercises: List<DailyExerciseItem>,
    ): DailyExerciseItem? {
      if (exercises.isEmpty()) return null
      val epochMillis = PersianUtils.localDateKeyToEpochNoon(localDateKey)
      val index =
        if (epochMillis != null) {
          val dayIndex = (epochMillis / 86_400_000L).toInt()
          ((dayIndex % exercises.size) + exercises.size) % exercises.size
        } else {
          val hash = localDateKey.lowercase(Locale.US).fold(0) { acc, c -> acc * 31 + c.code }
          ((hash % exercises.size) + exercises.size) % exercises.size
        }
      return exercises[index]
    }
  }
}
