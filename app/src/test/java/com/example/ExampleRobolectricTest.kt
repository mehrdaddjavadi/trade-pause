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
    assertEquals(100, report.originalAssetScenarioCount)
    assertEquals(100, report.additionalAssetScenarioCount)
    assertEquals(200, report.combinedScenarioCount)
    assertEquals(200, report.scenarioCount)
    assertEquals(650, report.totalActiveAssessmentCount)
    assertEquals(14, report.baseSourceCount)
    assertEquals(12, report.additionalSourceCount)
    assertEquals(26, report.sourceCount)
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

  // Daily Loss Test 12: Historical starting equity preservation & Room migration 1 -> 2
  @Test
  fun dailyEquitySnapshot_historicalPreservationAndMigration1To2(): Unit = runBlocking {
    val snapDay1 = repository.confirmDailyStartingEquity("2026-12-09", 1000.0, "USDT", nowMillis = 1000L)
    val snapDay2 = repository.confirmDailyStartingEquity("2026-12-10", 1250.0, "USDT", nowMillis = 2000L)

    assertEquals(1000.0, snapDay1.startingEquity, 1e-6)
    assertEquals(1250.0, snapDay2.startingEquity, 1e-6)

    // Updating Day 2 should preserve Day 2 createdAt and leave Day 1 untouched
    val updatedDay2 = repository.confirmDailyStartingEquity("2026-12-10", 1300.0, "USDT", nowMillis = 3000L)
    assertEquals(2000L, updatedDay2.createdAt)
    assertEquals(3000L, updatedDay2.updatedAt)
    assertEquals(1300.0, updatedDay2.startingEquity, 1e-6)

    val allSnapshots = db.dailyEquityDao().getAllSnapshotsOnce()
    assertEquals(2, allSnapshots.size)
    assertEquals(1000.0, repository.getDailyStartingEquitySnapshot("2026-12-09")?.startingEquity ?: 0.0, 1e-6)

    // Backup roundtrip preserves snapshots
    val backupJson = repository.createBackupJsonString("1.0")
    val validation = BackupManager(context).validateBackupJson(backupJson)
    assertTrue(validation.isValid)
    assertEquals(2, validation.payload?.dailyEquitySnapshots?.size)

    // Verify MIGRATION_1_2 on an in-memory SQLite v1 database file
    val dbName = "migration_test_${System.currentTimeMillis()}.db"
    val sqlite = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `local_user_profile` (`id` TEXT NOT NULL, `experienceLevel` TEXT NOT NULL, `preferredMarkets` TEXT NOT NULL, `tradingStyle` TEXT NOT NULL, `baseCurrency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `legal_acceptance` (`documentType` TEXT NOT NULL, `documentVersion` TEXT NOT NULL, `accepted` INTEGER NOT NULL, `acceptedAt` INTEGER NOT NULL, PRIMARY KEY(`documentType`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trading_rules` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `ruleType` TEXT NOT NULL, `ruleValue` REAL, `ruleTextValue` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `priority` INTEGER NOT NULL, `version` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `behavioral_assessments` (`id` TEXT NOT NULL, `assessmentType` TEXT NOT NULL, `topicConceptId` TEXT, `targetQuestionIdsJson` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER, `status` TEXT NOT NULL, `totalScore` REAL, `riskSignalPercent` REAL, `contentVersion` TEXT NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `assessment_answers` (`id` TEXT NOT NULL, `assessmentId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `conceptId` TEXT NOT NULL, `selectedOptionLabel` TEXT NOT NULL, `answerValue` INTEGER NOT NULL, `answeredAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`assessmentId`) REFERENCES `behavioral_assessments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `behavioral_indicators` (`id` TEXT NOT NULL, `assessmentId` TEXT NOT NULL, `conceptId` TEXT NOT NULL, `score` REAL NOT NULL, `evidenceCount` INTEGER NOT NULL, `bandLabel` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`assessmentId`) REFERENCES `behavioral_assessments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trades` (`id` TEXT NOT NULL, `market` TEXT NOT NULL, `asset` TEXT NOT NULL, `symbol` TEXT NOT NULL, `direction` TEXT NOT NULL, `strategy` TEXT NOT NULL, `entryPrice` REAL, `exitPrice` REAL, `stopLoss` REAL, `takeProfit` REAL, `positionSize` REAL, `leverage` REAL NOT NULL, `fees` REAL NOT NULL, `netResult` REAL, `balanceBefore` REAL, `balanceAfter` REAL, `riskPercentage` REAL, `entryDate` INTEGER NOT NULL, `exitDate` INTEGER, `emotionalState` TEXT NOT NULL, `entryRationale` TEXT NOT NULL, `exitRationale` TEXT NOT NULL, `mistakes` TEXT NOT NULL, `lessons` TEXT NOT NULL, `ruleAdherence` INTEGER NOT NULL, `violatedRulesSummary` TEXT NOT NULL, `isDraft` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trade_plans` (`id` TEXT NOT NULL, `tradeId` TEXT, `symbol` TEXT NOT NULL, `market` TEXT NOT NULL, `direction` TEXT NOT NULL, `originalHypothesis` TEXT NOT NULL, `whySucceed` TEXT NOT NULL, `whyFail` TEXT NOT NULL, `opposingEvidence` TEXT NOT NULL, `invalidationCriteria` TEXT NOT NULL, `worstPlausibleOutcome` TEXT NOT NULL, `plannedEntryPrice` REAL, `plannedStopLoss` REAL, `plannedTargetPrice` REAL, `plannedRisk` REAL, `plannedPositionSize` REAL, `strategy` TEXT NOT NULL, `expectedDuration` TEXT NOT NULL, `behavioralCondition` TEXT NOT NULL, `readinessResult` TEXT NOT NULL, `readinessReasons` TEXT NOT NULL, `checklistAnswersJson` TEXT NOT NULL, `ruleSnapshotJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`tradeId`) REFERENCES `trades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trade_attachments` (`id` TEXT NOT NULL, `tradeId` TEXT NOT NULL, `localUri` TEXT NOT NULL, `fileName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`tradeId`) REFERENCES `trades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `cooldown_records` (`id` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `targetEndAt` INTEGER NOT NULL, `endedAt` INTEGER, `durationMinutes` INTEGER NOT NULL, `trigger` TEXT NOT NULL, `whatHappened` TEXT NOT NULL, `triggerReaction` TEXT NOT NULL, `ruleViolated` TEXT NOT NULL, `improvementPlan` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `learning_progress` (`id` TEXT NOT NULL, `contentId` TEXT NOT NULL, `contentType` TEXT NOT NULL, `progress` INTEGER NOT NULL, `completed` INTEGER NOT NULL, `exerciseCompleted` INTEGER NOT NULL, `selectedOptionId` TEXT, `reflectionNote` TEXT NOT NULL, `lastViewedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `bookmarks` (`id` TEXT NOT NULL, `contentId` TEXT NOT NULL, `contentType` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `activity_records` (`id` TEXT NOT NULL, `activityType` TEXT NOT NULL, `relatedEntityId` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `metadata` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trading_rules_enabled` ON `trading_rules` (`enabled`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trading_rules_priority` ON `trading_rules` (`priority`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trading_rules_ruleType` ON `trading_rules` (`ruleType`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_assessments_status` ON `behavioral_assessments` (`status`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_assessments_startedAt` ON `behavioral_assessments` (`startedAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_answers_assessmentId` ON `assessment_answers` (`assessmentId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_answers_questionId` ON `assessment_answers` (`questionId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_answers_conceptId` ON `assessment_answers` (`conceptId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_indicators_assessmentId` ON `behavioral_indicators` (`assessmentId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_indicators_conceptId` ON `behavioral_indicators` (`conceptId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_entryDate` ON `trades` (`entryDate`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_market` ON `trades` (`market`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_isDraft` ON `trades` (`isDraft`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_emotionalState` ON `trades` (`emotionalState`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trade_plans_tradeId` ON `trade_plans` (`tradeId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trade_attachments_tradeId` ON `trade_attachments` (`tradeId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_cooldown_records_status` ON `cooldown_records` (`status`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_cooldown_records_startedAt` ON `cooldown_records` (`startedAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_progress_contentType` ON `learning_progress` (`contentType`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_progress_lastViewedAt` ON `learning_progress` (`lastViewedAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_contentType` ON `bookmarks` (`contentType`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_createdAt` ON `bookmarks` (`createdAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_records_timestamp` ON `activity_records` (`timestamp`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_records_activityType` ON `activity_records` (`activityType`)")
    sqlite.version = 1
    sqlite.close()

    val migratedDb =
      Room.databaseBuilder(context, TradePauseDatabase::class.java, dbName)
        .addMigrations(
          TradePauseDatabase.MIGRATION_1_2,
          TradePauseDatabase.MIGRATION_2_3,
          TradePauseDatabase.MIGRATION_3_4,
          TradePauseDatabase.MIGRATION_4_5,
          TradePauseDatabase.MIGRATION_5_6,
        )
        .allowMainThreadQueries()
        .build()
    migratedDb.dailyEquityDao().upsertSnapshot(
      com.example.data.entities.DailyEquitySnapshotEntity(
        tradingDate = "2026-12-10",
        startingEquity = 2500.0,
        baseCurrency = "USDT",
        isConfirmed = true,
        createdAt = 100L,
        updatedAt = 100L,
      )
    )
    assertEquals(2500.0, migratedDb.dailyEquityDao().getSnapshotForDateOnce("2026-12-10")?.startingEquity ?: 0.0, 1e-6)
    migratedDb.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun tradeStopLossStatus_migration2To3PreservesNonNullAndLeavesNullUnknown(): Unit = runBlocking {
    val dbName = "migration_2_3_test_${System.currentTimeMillis()}.db"
    val sqlite = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `local_user_profile` (`id` TEXT NOT NULL, `experienceLevel` TEXT NOT NULL, `preferredMarkets` TEXT NOT NULL, `tradingStyle` TEXT NOT NULL, `baseCurrency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `legal_acceptance` (`documentType` TEXT NOT NULL, `documentVersion` TEXT NOT NULL, `accepted` INTEGER NOT NULL, `acceptedAt` INTEGER NOT NULL, PRIMARY KEY(`documentType`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trading_rules` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `ruleType` TEXT NOT NULL, `ruleValue` REAL, `ruleTextValue` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `priority` INTEGER NOT NULL, `version` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `behavioral_assessments` (`id` TEXT NOT NULL, `assessmentType` TEXT NOT NULL, `topicConceptId` TEXT, `targetQuestionIdsJson` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER, `status` TEXT NOT NULL, `totalScore` REAL, `riskSignalPercent` REAL, `contentVersion` TEXT NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `assessment_answers` (`id` TEXT NOT NULL, `assessmentId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `conceptId` TEXT NOT NULL, `selectedOptionLabel` TEXT NOT NULL, `answerValue` INTEGER NOT NULL, `answeredAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`assessmentId`) REFERENCES `behavioral_assessments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `behavioral_indicators` (`id` TEXT NOT NULL, `assessmentId` TEXT NOT NULL, `conceptId` TEXT NOT NULL, `score` REAL NOT NULL, `evidenceCount` INTEGER NOT NULL, `bandLabel` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`assessmentId`) REFERENCES `behavioral_assessments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trades` (`id` TEXT NOT NULL, `market` TEXT NOT NULL, `asset` TEXT NOT NULL, `symbol` TEXT NOT NULL, `direction` TEXT NOT NULL, `strategy` TEXT NOT NULL, `entryPrice` REAL, `exitPrice` REAL, `stopLoss` REAL, `takeProfit` REAL, `positionSize` REAL, `leverage` REAL NOT NULL, `fees` REAL NOT NULL, `netResult` REAL, `balanceBefore` REAL, `balanceAfter` REAL, `riskPercentage` REAL, `entryDate` INTEGER NOT NULL, `exitDate` INTEGER, `emotionalState` TEXT NOT NULL, `entryRationale` TEXT NOT NULL, `exitRationale` TEXT NOT NULL, `mistakes` TEXT NOT NULL, `lessons` TEXT NOT NULL, `ruleAdherence` INTEGER NOT NULL, `violatedRulesSummary` TEXT NOT NULL, `isDraft` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trade_plans` (`id` TEXT NOT NULL, `tradeId` TEXT, `symbol` TEXT NOT NULL, `market` TEXT NOT NULL, `direction` TEXT NOT NULL, `originalHypothesis` TEXT NOT NULL, `whySucceed` TEXT NOT NULL, `whyFail` TEXT NOT NULL, `opposingEvidence` TEXT NOT NULL, `invalidationCriteria` TEXT NOT NULL, `worstPlausibleOutcome` TEXT NOT NULL, `plannedEntryPrice` REAL, `plannedStopLoss` REAL, `plannedTargetPrice` REAL, `plannedRisk` REAL, `plannedPositionSize` REAL, `strategy` TEXT NOT NULL, `expectedDuration` TEXT NOT NULL, `behavioralCondition` TEXT NOT NULL, `readinessResult` TEXT NOT NULL, `readinessReasons` TEXT NOT NULL, `checklistAnswersJson` TEXT NOT NULL, `ruleSnapshotJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`tradeId`) REFERENCES `trades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trade_attachments` (`id` TEXT NOT NULL, `tradeId` TEXT NOT NULL, `localUri` TEXT NOT NULL, `fileName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`tradeId`) REFERENCES `trades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `cooldown_records` (`id` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `targetEndAt` INTEGER NOT NULL, `endedAt` INTEGER, `durationMinutes` INTEGER NOT NULL, `trigger` TEXT NOT NULL, `whatHappened` TEXT NOT NULL, `triggerReaction` TEXT NOT NULL, `ruleViolated` TEXT NOT NULL, `improvementPlan` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `learning_progress` (`id` TEXT NOT NULL, `contentId` TEXT NOT NULL, `contentType` TEXT NOT NULL, `progress` INTEGER NOT NULL, `completed` INTEGER NOT NULL, `exerciseCompleted` INTEGER NOT NULL, `selectedOptionId` TEXT, `reflectionNote` TEXT NOT NULL, `lastViewedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `bookmarks` (`id` TEXT NOT NULL, `contentId` TEXT NOT NULL, `contentType` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `activity_records` (`id` TEXT NOT NULL, `activityType` TEXT NOT NULL, `relatedEntityId` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `metadata` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `daily_equity_snapshots` (`tradingDate` TEXT NOT NULL, `startingEquity` REAL NOT NULL, `baseCurrency` TEXT NOT NULL, `isConfirmed` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`tradingDate`))")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trading_rules_enabled` ON `trading_rules` (`enabled`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trading_rules_priority` ON `trading_rules` (`priority`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trading_rules_ruleType` ON `trading_rules` (`ruleType`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_assessments_status` ON `behavioral_assessments` (`status`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_assessments_startedAt` ON `behavioral_assessments` (`startedAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_answers_assessmentId` ON `assessment_answers` (`assessmentId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_answers_questionId` ON `assessment_answers` (`questionId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_answers_conceptId` ON `assessment_answers` (`conceptId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_indicators_assessmentId` ON `behavioral_indicators` (`assessmentId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_behavioral_indicators_conceptId` ON `behavioral_indicators` (`conceptId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_entryDate` ON `trades` (`entryDate`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_market` ON `trades` (`market`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_isDraft` ON `trades` (`isDraft`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trades_emotionalState` ON `trades` (`emotionalState`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trade_plans_tradeId` ON `trade_plans` (`tradeId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_trade_attachments_tradeId` ON `trade_attachments` (`tradeId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_cooldown_records_status` ON `cooldown_records` (`status`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_cooldown_records_startedAt` ON `cooldown_records` (`startedAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_progress_contentType` ON `learning_progress` (`contentType`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_progress_lastViewedAt` ON `learning_progress` (`lastViewedAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_contentType` ON `bookmarks` (`contentType`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_createdAt` ON `bookmarks` (`createdAt`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_records_timestamp` ON `activity_records` (`timestamp`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_records_activityType` ON `activity_records` (`activityType`)")
    sqlite.execSQL("INSERT INTO `trades` VALUES ('t_with_sl', 'رمزارز', 'BTC', 'BTCUSDT', 'LONG', 'Breakout', 100.0, 110.0, 95.0, 115.0, 1.0, 1.0, 0.0, 10.0, 1000.0, 1010.0, 1.0, 1000, 2000, 'آرام و متمرکز', 'Reason', '', '', '', 1, '', 0, 1000, 2000)")
    sqlite.execSQL("INSERT INTO `trades` VALUES ('t_null_sl', 'رمزارز', 'ETH', 'ETHUSDT', 'LONG', 'Breakout', 100.0, 110.0, NULL, 115.0, 1.0, 1.0, 0.0, 10.0, 1000.0, 1010.0, NULL, 1000, 2000, 'آرام و متمرکز', 'Reason', '', '', '', 1, '', 0, 1000, 2000)")
    sqlite.version = 2
    sqlite.close()

    val migratedDb =
      Room.databaseBuilder(context, TradePauseDatabase::class.java, dbName)
        .addMigrations(
          TradePauseDatabase.MIGRATION_1_2,
          TradePauseDatabase.MIGRATION_2_3,
          TradePauseDatabase.MIGRATION_3_4,
          TradePauseDatabase.MIGRATION_4_5,
          TradePauseDatabase.MIGRATION_5_6,
        )
        .allowMainThreadQueries()
        .build()
    val withSl = migratedDb.tradeDao().getTradeById("t_with_sl")
    val nullSl = migratedDb.tradeDao().getTradeById("t_null_sl")
    assertEquals(com.example.data.entities.StopLossStatus.STOP_LOSS_DEFINED.name, withSl?.stopLossStatus)
    assertEquals(com.example.data.entities.StopLossStatus.UNKNOWN.name, nullSl?.stopLossStatus)
    assertEquals("", withSl?.baseCurrency)
    assertEquals("", nullSl?.baseCurrency)
    migratedDb.close()
    context.deleteDatabase(dbName)
  }
}
