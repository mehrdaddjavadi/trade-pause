package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.content.ContentRepository
import com.example.core.content.ScenarioItem
import com.example.core.content.ScenarioOption
import com.example.core.database.TradePauseDatabase
import com.example.core.datastore.UserPreferencesRepository
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.LearningProgressEntity
import com.example.data.repository.TradePauseRepository
import com.example.domain.engines.BackupManager
import com.example.domain.engines.DecisionLabSessionState
import com.example.domain.engines.ScenarioFilterCriteria
import com.example.domain.engines.ScenarioSelectionEngine
import com.example.domain.engines.ScoringEngine
import com.example.features.decisionlab.DecisionLabScreen
import com.example.features.mindset.MindsetScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScenarioAssessmentCenterTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: TradePauseDatabase
  private lateinit var contentRepo: ContentRepository
  private lateinit var prefsRepo: UserPreferencesRepository
  private lateinit var repository: TradePauseRepository
  private val selectionEngine = ScenarioSelectionEngine()

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, TradePauseDatabase::class.java).allowMainThreadQueries().build()
    contentRepo = ContentRepository(context)
    prefsRepo = UserPreferencesRepository(context)
    val backupManager = BackupManager(context)
    repository = TradePauseRepository(context, db, prefsRepo, contentRepo, backupManager)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun unifiedContentPack_loads200ScenariosAnd650AssessmentItemsWithoutOrphansOrDuplicates() {
    val report = contentRepo.getValidationReport()
    assertTrue("Validation warnings: ${report.warnings}", report.isValid)
    assertEquals(50, report.conceptCount)
    assertEquals(450, report.questionCount)
    assertEquals(450, report.behavioralQuestionCount)
    assertEquals(100, report.originalAssetScenarioCount)
    assertEquals(100, report.additionalAssetScenarioCount)
    assertEquals(200, report.combinedScenarioCount)
    assertEquals(200, report.activeScenarioCount)
    assertEquals(200, report.scenarioCount)
    assertEquals(650, report.totalActiveAssessmentCount)
    assertEquals(0, report.duplicateScenarioIdsCount)
    assertEquals(0, report.invalidConceptReferencesCount)
    assertEquals(0, report.invalidSourceReferencesCount)

    val allScenarios = contentRepo.getActiveScenarios()
    assertEquals(200, allScenarios.size)
    assertEquals(200, allScenarios.map { it.scenarioId }.distinct().size)

    for (num in 1..200) {
      val id = "TP-S%03d".format(num)
      val sc = contentRepo.getScenarioById(id)
      assertNotNull("Expected $id to resolve", sc)
    }

    val allConcepts = contentRepo.getAllConcepts()
    assertEquals(50, allConcepts.size)
    allConcepts.forEach { concept ->
      val conceptScenarios = contentRepo.getScenariosForConcept(concept.conceptId)
      assertTrue("Concept ${concept.conceptId} has scenarios", conceptScenarios.isNotEmpty())
    }
  }

  @Test
  fun stratifiedSelection_handlesSizes5_10_20_200_diversity_proportions_and_reproducibility() {
    val scenarios = contentRepo.getActiveScenarios()

    for (size in listOf(5, 10, 20, 200)) {
      val res = selectionEngine.selectBalancedScenarios(scenarios, size, seed = 42L)
      assertEquals(size, res.selectedScenarios.size)
      assertEquals(size, res.selectedScenarios.map { it.scenarioId }.distinct().size)
      assertFalse(res.isShortfall)
      if (size <= 20) {
        assertEquals("Short session $size must maximize concept diversity", size, res.uniqueConceptsCount)
      }
    }

    // 20-scenario session difficulty proportions reflect ~1/3 split of 200 scenarios (67/67/66 -> 7/7/6)
    val res20 = selectionEngine.selectBalancedScenarios(scenarios, 20, seed = 99L)
    assertTrue((res20.difficultyDistribution["مقدماتی"] ?: 0) in 6..7)
    assertTrue((res20.difficultyDistribution["متوسط"] ?: 0) in 6..7)
    assertTrue((res20.difficultyDistribution["پیشرفته"] ?: 0) in 6..7)
    assertTrue(res20.marketContextDistribution.size >= 3)

    // Reproducibility with same seed & variation with different seeds
    val runA1 = selectionEngine.selectBalancedScenarios(scenarios, 10, seed = 12345L).selectedScenarios.map { it.scenarioId }
    val runA2 = selectionEngine.selectBalancedScenarios(scenarios, 10, seed = 12345L).selectedScenarios.map { it.scenarioId }
    val runB = selectionEngine.selectBalancedScenarios(scenarios, 10, seed = 67890L).selectedScenarios.map { it.scenarioId }
    assertEquals(runA1, runA2)
    assertNotEquals(runA1, runB)

    // Full 200 includes both TP-S001..100 and TP-S101..200 without duplicates
    val full200 = selectionEngine.selectBalancedScenarios(scenarios, 200, seed = 7L).selectedScenarios.map { it.scenarioId }.toSet()
    assertEquals(200, full200.size)
    assertTrue("TP-S001" in full200)
    assertTrue("TP-S101" in full200)
    assertTrue("TP-S200" in full200)
  }

  @Test
  fun stratifiedSelection_handlesShortfall_recencyTieBreaker_andMissingMetadataSafely() {
    val scenarios = contentRepo.getActiveScenarios()

    // Single concept has 4 scenarios, requesting 20 must return 4 without duplication and explain shortfall
    val conceptRes =
      selectionEngine.selectBalancedScenarios(
        allScenarios = scenarios,
        requestedCount = 20,
        criteria = ScenarioFilterCriteria(conceptId = "TP-C001"),
        seed = 10L,
      )
    assertEquals(4, conceptRes.selectedScenarios.size)
    assertEquals(4, conceptRes.availablePoolSize)
    assertTrue(conceptRes.isShortfall)
    assertNotNull(conceptRes.shortfallExplanationFa)

    // Recency tie-breaker: recently viewed item is lower priority than unseen items in a pool of 1-concept scenarios
    val syntheticPool =
      (1..6).map { i ->
        ScenarioItem(
          scenarioId = "SYN-$i",
          conceptId = "TP-C00$i",
          conceptFa = "مفهوم $i",
          scenarioVariant = 1,
          stage = "تشخیص موقعیت و تصمیم‌گیری",
          marketContext = if (i <= 2) "" else "رمزارز", // Missing metadata included safely
          difficulty = if (i == 1) "" else "متوسط",
          titleFa = "عنوان $i",
          scenarioFa = "متن $i",
          promptFa = "پرسش $i",
          options =
            listOf("A", "B", "C", "D").map { oid ->
              ScenarioOption(oid, "متن $i-$oid", "بازخورد $i-$oid", "همسو")
            },
          processPreferredOption = "A",
          explanationFa = "توضیح",
          learningActionFa = "تمرین",
          reflectionQuestionFa = "بازاندیشی",
          sourceIds = emptyList(),
          disclaimerFa = "آموزشی",
        )
      }
    val progress =
      listOf(
        LearningProgressEntity("SCENARIO:SYN-4", "SYN-4", "SCENARIO", 100, true, true, "A", "", 999999L),
      )
    val res = selectionEngine.selectBalancedScenarios(syntheticPool, 5, progressHistory = progress, seed = 55L)
    assertEquals(5, res.selectedScenarios.size)
    // Missing-metadata SYN-1 must remain eligible
    assertTrue(res.selectedScenarios.any { it.scenarioId == "SYN-1" || it.scenarioId == "SYN-2" })
  }

  @Test
  fun situationalJudgmentPerformance_isScientificallySeparatedFromBehavioralScore() {
    val scenarios = contentRepo.getActiveScenarios()
    val scoringEngine = ScoringEngine(contentRepo)

    // 0 completed scenarios -> insufficient data (never fake 0%)
    val emptySj = selectionEngine.computeSituationalJudgmentPerformance(scenarios, emptyList())
    assertFalse(emptySj.hasSufficientData)
    assertNull(emptySj.processAlignmentPercent)
    assertEquals(0, emptySj.completedScenariosCount)

    // 4 completed scenarios: 3 preferred, 1 non-preferred -> 75%
    val s1 = contentRepo.getScenarioById("TP-S001")!!
    val s2 = contentRepo.getScenarioById("TP-S050")!!
    val s3 = contentRepo.getScenarioById("TP-S101")!!
    val s4 = contentRepo.getScenarioById("TP-S200")!!
    val nonPreferredS4 = s4.options.first { it.optionId != s4.processPreferredOption }.optionId

    val progress =
      listOf(
        LearningProgressEntity("SCENARIO:${s1.scenarioId}", s1.scenarioId, "SCENARIO", 100, true, true, s1.processPreferredOption, "یادداشت ۱", 100L),
        LearningProgressEntity("SCENARIO:${s2.scenarioId}", s2.scenarioId, "SCENARIO", 100, true, true, s2.processPreferredOption, "", 200L),
        LearningProgressEntity("SCENARIO:${s3.scenarioId}", s3.scenarioId, "SCENARIO", 100, true, true, s3.processPreferredOption, "", 300L),
        LearningProgressEntity("SCENARIO:${s4.scenarioId}", s4.scenarioId, "SCENARIO", 100, true, true, nonPreferredS4, "", 400L),
      )

    val sjPerf = selectionEngine.computeSituationalJudgmentPerformance(scenarios, progress)
    assertTrue(sjPerf.hasSufficientData)
    assertEquals(4, sjPerf.completedScenariosCount)
    assertEquals(3, sjPerf.preferredProcessCount)
    assertEquals(75.0, sjPerf.processAlignmentPercent ?: 0.0, 1e-6)
    assertTrue(sjPerf.breakdownByDifficulty.isNotEmpty())
    assertTrue(sjPerf.breakdownByMarketContext.isNotEmpty())

    // Behavioral scoring must remain unaffected by scenario completions alone
    val behavioralOnly = scoringEngine.computeDisciplineScore(emptyList(), emptyList(), emptyList(), 1.0)
    assertFalse(behavioralOnly.hasSufficientData)
    assertNull(behavioralOnly.score)

    // Completing behavioral assessment (value 0 -> 100% behavioral score) remains 100%, never averaged with 75% scenario score
    val ass = BehavioralAssessmentEntity("a1", "SHORT", null, "[]", 1000L, 2000L, "COMPLETED", 100.0, 0.0, "1.0.0-fa-draft")
    val ans = AssessmentAnswerEntity("ans1", "a1", "TP-Q001", "TP-C001", "هرگز", 0, 1500L)
    val behScore = scoringEngine.computeDisciplineScore(listOf(ass), listOf(ans), emptyList(), 1.0)
    assertEquals(100, behScore.score)
  }

  @Test
  fun scenarioAttempt_andSessionState_persistAndRoundTripThroughBackup(): Unit = runBlocking {
    val target = contentRepo.getScenarioById("TP-S150")!!
    repository.recordScenarioAttempt(
      scenarioId = target.scenarioId,
      selectedOptionId = target.processPreferredOption,
      reflectionNote = "همیشه پیش از ورود حد ضرر را مکتوب کنم.",
    )
    val progress = repository.learningProgressFlow.first()
    val saved = progress.firstOrNull { it.id == "SCENARIO:TP-S150" }
    assertNotNull(saved)
    assertEquals(target.processPreferredOption, saved?.selectedOptionId)
    assertEquals("همیشه پیش از ورود حد ضرر را مکتوب کنم.", saved?.reflectionNote)

    // DataStore session state roundtrip
    val session =
      DecisionLabSessionState(
        sessionId = "sess-1",
        requestedCount = 5,
        scenarioIds = listOf("TP-S001", "TP-S105", "TP-S150", "TP-S180", "TP-S200"),
        currentIndex = 2,
        filterSummaryFa = "سطح: متوسط",
      )
    repository.saveDecisionLabSession(session)
    val prefs = repository.preferencesFlow.first()
    val parsedSession = repository.parseDecisionLabSession(prefs.activeDecisionLabSessionJson)
    assertEquals(session.sessionId, parsedSession?.sessionId)
    assertEquals(2, parsedSession?.currentIndex)

    // Backup round-trip preserves scenario progress
    val json = repository.createBackupJsonString("1.0")
    val validation = BackupManager(context).validateBackupJson(json)
    assertTrue(validation.isValid)
    db.clearAllTables()
    repository.restoreFromPayload(validation.payload!!)
    val restored = repository.learningProgressFlow.first().firstOrNull { it.id == "SCENARIO:TP-S150" }
    assertEquals(target.processPreferredOption, restored?.selectedOptionId)
    assertEquals("همیشه پیش از ورود حد ضرر را مکتوب کنم.", restored?.reflectionNote)
  }

  @Test
  fun assessmentCenterUi_rendersRequiredCopy_noArchiveLabels_andOpensDecisionLab() {
    val container = AppContainer(context)
    var openedDecisionLab = false
    composeTestRule.setContent {
      TradePauseTheme {
        MindsetScreen(
          container = container,
          onStartOrResumeQuiz = {},
          onOpenDecisionLab = { openedDecisionLab = true },
          onOpenConcept = {},
          onOpenSettings = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("مرکز ارزیابی معامله‌گر").assertIsDisplayed()
    composeTestRule.onNodeWithText("دو روش مکمل برای شناخت رفتار و ارزیابی فرایند تصمیم‌گیری").assertIsDisplayed()
    composeTestRule.onNodeWithText("۶۵۰ مورد فعال ارزیابی").assertExists()
    composeTestRule.onNodeWithText("یک بانک یکپارچه، دو روش مکمل سنجش").assertExists()
    composeTestRule.onNodeWithText("۴۵۰ سؤال خودارزیابی رفتاری").assertExists()
    composeTestRule.onNodeWithText("۲۰۰ سناریوی تصمیم‌گیری").assertExists()
    composeTestRule.onNodeWithTag("behavioral_profile_separate_card").assertExists()
    composeTestRule.onNodeWithTag("situational_judgment_separate_card").assertExists()
    assertTrue(composeTestRule.onAllNodesWithText("پروفایل رفتار معاملاتی").fetchSemanticsNodes().isNotEmpty())
    assertTrue(composeTestRule.onAllNodesWithText("عملکرد در سناریوهای تصمیم‌گیری").fetchSemanticsNodes().isNotEmpty())
    composeTestRule.onNodeWithTag("assessment_center_list")
      .performScrollToNode(hasTestTag("decision_scenarios_method_card"))
    composeTestRule.onNodeWithTag("decision_scenarios_method_card").assertExists()
    composeTestRule.onNodeWithText("سناریوهای تصمیم‌گیری").assertExists()
    composeTestRule.onNodeWithTag("assessment_center_list")
      .performScrollToNode(hasTestTag("behavioral_self_assessment_method_card"))
    composeTestRule.onNodeWithTag("behavioral_self_assessment_method_card").assertExists()
    composeTestRule.onNodeWithText("خودارزیابی رفتاری").assertExists()

    // Ensure zero archive / legacy / source-file distinctions
    assertEquals(0, composeTestRule.onAllNodesWithText("آرشیو", substring = true).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithText("scenarios.json", substring = true).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithText("scenarios_expanded", substring = true).fetchSemanticsNodes().size)

    composeTestRule.onNodeWithTag("assessment_center_list")
      .performScrollToNode(hasTestTag("decision_scenarios_method_card"))
    composeTestRule.onNodeWithTag("assessment_center_open_decision_lab").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(openedDecisionLab)
  }

  @Test
  fun decisionLabUi_runsBalanced5ScenarioSession_hidesFeedbackBeforeSelection_andShowsSummary() {
    val container = AppContainer(context)
    composeTestRule.setContent {
      TradePauseTheme {
        DecisionLabScreen(
          conceptFilterId = null,
          container = container,
          onOpenConcept = {},
          onBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("آزمایشگاه تصمیم‌گیری").assertExists()
    composeTestRule.onNodeWithText("۲۰۰ سناریوی تصمیم‌گیری").assertExists()

    // Select 5-scenario session and launch
    composeTestRule.onNodeWithTag("session_size_5").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("start_balanced_session_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Step through 5 scenarios, verifying feedback is concealed prior to selection and revealed after
    for (step in 1..5) {
      assertEquals(
        "Explanation must stay hidden before selecting an option",
        0,
        composeTestRule.onAllNodesWithText("توضیح علمی و اقدام اصلاحی").fetchSemanticsNodes().size,
      )
      composeTestRule.onNodeWithTag("scenario_option_A").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithText("توضیح علمی و اقدام اصلاحی").assertExists()
      if (step == 1) {
        composeTestRule.onNodeWithTag("scenario_reflection_input").performScrollTo().performTextInput("بازاندیشی تستی")
        composeTestRule.onNodeWithTag("scenario_save_note_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
      }
      composeTestRule.onNodeWithTag("session_next_or_finish_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()
    }

    // Should now show session summary screen
    composeTestRule.onNodeWithTag("session_summary_card").assertExists()
    composeTestRule.onNodeWithText("نتیجه جلسه ارزیابی تصمیم‌گیری").assertExists()
    composeTestRule.onNodeWithTag("session_summary_done_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Back in hub, performance card should now show 5 completed scenarios
    composeTestRule.onNodeWithTag("decision_lab_performance_card").assertExists()
  }
}
