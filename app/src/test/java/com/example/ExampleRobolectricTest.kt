package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.content.ContentRepository
import com.example.core.database.TradePauseDatabase
import com.example.core.datastore.AppPreferencesState
import com.example.core.datastore.UserPreferencesRepository
import com.example.core.designsystem.TradePauseTheme
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.TradingRuleEntity
import com.example.domain.engines.AdaptiveQuestionnaireEngine
import com.example.domain.engines.AssessmentType
import com.example.domain.engines.BackupManager
import com.example.domain.engines.ScoringEngine
import com.example.features.onboarding.OnboardingScreen
import com.example.data.repository.TradePauseRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: TradePauseDatabase
  private lateinit var contentRepo: ContentRepository
  private lateinit var prefsRepo: UserPreferencesRepository
  private lateinit var repository: TradePauseRepository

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
  fun appName_isPersianTradePause() {
    assertEquals("تریدپاز", context.getString(R.string.app_name))
  }

  @Test
  fun contentPack_loadsAllRecordsWithoutOrphans() {
    val report = contentRepo.getValidationReport()
    assertTrue(report.isValid)
    assertEquals(50, report.conceptCount)
    assertEquals(450, report.questionCount)
    assertEquals(100, report.scenarioCount)
    assertEquals(14, report.sourceCount)
    assertEquals(4, contentRepo.getScoringRules().assessmentDesign.scoring.suggestedBands.size)
  }

  @Test
  fun adaptiveEngine_selectsUniqueQuestionsAndFollowUp() {
    val engine = AdaptiveQuestionnaireEngine(contentRepo)
    val selected =
      engine.selectInitialQuestions(
        type = AssessmentType.STANDARD,
        preferredMarket = "رمزارز",
        experienceLevel = "متوسط",
        previousAnswers = emptyList(),
        observedIndicators = emptyList(),
      )
    assertEquals(12, selected.size)
    assertEquals(12, selected.map { it.questionId }.distinct().size)

    val followUp = engine.selectFollowUpQuestion(selected.first(), 4, selected.map { it.questionId })
    assertTrue(followUp != null)
    assertEquals(selected.first().conceptId, followUp!!.conceptId)
  }

  @Test
  fun scoringEngine_returnsNullWhenInsufficientData_andDeterministicScoreWithData() {
    val scoringEngine = ScoringEngine(contentRepo)
    val emptySummary = scoringEngine.computeDisciplineScore(emptyList(), emptyList(), emptyList(), 1.0)
    assertFalse(emptySummary.hasSufficientData)
    assertNull(emptySummary.score)
    assertEquals("برای ارزیابی دقیق‌تر، اطلاعات بیشتری ثبت کنید.", emptySummary.statusMessage)

    val ass =
      BehavioralAssessmentEntity("a1", "SHORT", null, "[]", 1000L, 2000L, "COMPLETED", 75.0, 25.0, "1.0.0-fa-draft")
    val ans = AssessmentAnswerEntity("ans1", "a1", "TP-Q001", "TP-C001", "به‌ندرت", 1, 1500L)
    val populated = scoringEngine.computeDisciplineScore(listOf(ass), listOf(ans), emptyList(), 1.0)
    assertTrue(populated.hasSufficientData)
    assertEquals(75, populated.score)
  }

  @Test
  fun roomAndBackupManager_roundTripAndRejectMalformedJson() = runBlocking {
    val now = System.currentTimeMillis()
    db.tradingRuleDao().upsertRule(
      TradingRuleEntity("r_test", "قانون تست", "توضیح", "MAX_RISK_PCT", 1.5, "", true, 1, 1, now, now)
    )
    val bm = BackupManager(context)
    val json =
      bm.serializeBackup(
        appVersion = "1.0",
        contentVersion = contentRepo.getContentVersion(),
        prefs = AppPreferencesState(onboardingCompleted = true),
        profile = null,
        legal = emptyList(),
        rules = db.tradingRuleDao().getAllRulesOnce(),
        assessments = emptyList(),
        answers = emptyList(),
        indicators = emptyList(),
        trades = emptyList(),
        plans = emptyList(),
        attachments = emptyList(),
        cooldowns = emptyList(),
        learningProgress = emptyList(),
        bookmarks = emptyList(),
        activities = emptyList(),
      )
    val valid = bm.validateBackupJson(json)
    assertTrue(valid.isValid)
    assertEquals(1, valid.payload?.tradingRules?.size)

    val invalid = bm.validateBackupJson("{not valid json")
    assertFalse(invalid.isValid)
  }

  @Test
  fun onboardingUi_legalCheckboxesGateProceedButton() {
    composeTestRule.setContent {
      TradePauseTheme {
        OnboardingScreen(repository = repository, onCompleted = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("onboarding_splash").performClick()
    composeTestRule.waitForIdle()

    // Step through slides 1..5 to legal screen (step 6)
    repeat(5) {
      composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
      composeTestRule.waitForIdle()
    }
    composeTestRule.onNodeWithText("شرایط استفاده و شفافیت قانونی").assertExists()
    // Button must be disabled when checkboxes are unchecked
    composeTestRule.onNodeWithTag("onboarding_next_button").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("legal_checkbox_terms").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("legal_checkbox_privacy").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("legal_checkbox_disclaimer").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("onboarding_next_button").assertIsEnabled()
    composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
    composeTestRule.waitForIdle()
    // Should now be on step 7 (Initial User Preferences)
    composeTestRule.onNodeWithText("تنظیم ترجیحات اولیه").assertExists()
  }
}
