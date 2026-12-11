package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.content.ContentRepository
import com.example.core.content.LessonProgressStatus
import com.example.core.content.SourceReference
import com.example.core.database.TradePauseDatabase
import com.example.core.datastore.AppPreferencesState
import com.example.core.datastore.UserPreferencesRepository
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.data.entities.ChecklistItemState
import com.example.data.repository.TradePauseRepository
import com.example.domain.engines.BackupManager
import com.example.features.knowledge.KnowledgeScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdditionalContentIntegrationTest {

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
  fun additionalPack_deserializesMatchesManifestAndHasValidCrossReferences() {
    val report = contentRepo.getValidationReport()
    assertTrue("Validation warnings: ${report.warnings}", report.isValid)
    assertTrue(report.manifestMatches)
    assertTrue(report.duplicateIds.isEmpty())
    assertTrue(report.orphanReferences.isEmpty())

    assertEquals(30, report.lessonCount)
    assertEquals(120, report.glossaryCount)
    assertEquals(15, report.checklistCount)
    assertEquals(20, report.caseStudyCount)
    assertEquals(30, report.dailyExerciseCount)
    assertEquals(10, report.riskGuideCount)
    assertEquals(14, report.baseSourceCount)
    assertEquals(12, report.additionalSourceCount)
    assertEquals(26, report.sourceCount)

    // Verify polymorphic practical_checks_fa parsed cleanly for both array (TP-RG001) and string (TP-RG005)
    val rg1 = contentRepo.getRiskGuideById("TP-RG001")
    val rg5 = contentRepo.getRiskGuideById("TP-RG005")
    assertNotNull(rg1)
    assertNotNull(rg5)
    assertEquals(3, rg1!!.practicalChecksFa.size)
    assertEquals(1, rg5!!.practicalChecksFa.size)
    assertTrue(rg5.practicalChecksFa.first().contains("equity"))
  }

  @Test
  fun sourcesMerge_preservesR01ToR14AppendsR15ToR26AndRejectsDuplicates() {
    val allSources = contentRepo.getAllSources()
    assertEquals(26, allSources.size)
    assertEquals("R01", allSources.first().sourceId)
    assertEquals("R14", allSources[13].sourceId)
    assertEquals("R15", allSources[14].sourceId)
    assertEquals("R26", allSources.last().sourceId)

    val base = listOf(
      SourceReference("R01", "کتاب", "Original", 2011, "Base Title", "Details", "Scope"),
    )
    val additionsWithDuplicate = listOf(
      SourceReference("R01", "کتاب", "AttackerOverwrite", 2025, "Bad Overwrite", "Details", "Scope"),
      SourceReference("R15", "مقاله", "Author15", 2019, "New Source", "Details", "Scope"),
    )
    val warnings = mutableListOf<String>()
    val duplicates = mutableListOf<String>()
    val merged = ContentRepository.mergeSources(base, additionsWithDuplicate, warnings, duplicates)

    assertEquals(2, merged.size)
    assertEquals("Original", merged.first().authors)
    assertEquals("R15", merged[1].sourceId)
    assertEquals(1, duplicates.size)
    assertFalse(warnings.isEmpty())
  }

  @Test
  fun contentRepository_searchFilterAndDeterministicDailyExerciseWorkOffline() {
    val fomoGlossary = contentRepo.searchGlossary(query = "FOMO")
    assertTrue(fomoGlossary.isNotEmpty())
    val persianGlossary = contentRepo.searchGlossary(query = "زیان‌گریزی")
    assertTrue(persianGlossary.isNotEmpty())

    val filteredLessons = contentRepo.searchLessons(difficulty = "مقدماتی", maxMinutes = 6)
    assertTrue(filteredLessons.isNotEmpty())
    assertTrue(filteredLessons.all { it.difficulty == "مقدماتی" && it.estimatedMinutes <= 6 })

    val cryptoCases = contentRepo.filterCaseStudies(marketContext = "کریپتو")
    assertTrue(cryptoCases.isNotEmpty())
    assertTrue(cryptoCases.all { it.marketContext == "کریپتو" })

    val day1First = contentRepo.getDailyExerciseForDate("2026-12-10")
    val day1Second = contentRepo.getDailyExerciseForDate("2026-12-10")
    val day2 = contentRepo.getDailyExerciseForDate("2026-12-11")
    assertNotNull(day1First)
    assertEquals(day1First?.exerciseId, day1Second?.exerciseId)
    assertTrue(day1First?.exerciseId != day2?.exerciseId)
  }

  @Test
  fun roomPersistence_lessonsGlossaryCaseStudiesExercisesAndThreeStateChecklists(): Unit = runBlocking {
    // 1. Lesson progress
    repository.saveLessonStatus("TP-L001", LessonProgressStatus.IN_PROGRESS, nowMillis = 1000L)
    var progress = repository.learningProgressFlow.first()
    assertEquals(50, progress.first { it.id == "LESSON:TP-L001" }.progress)
    assertFalse(progress.first { it.id == "LESSON:TP-L001" }.completed)

    repository.saveLessonStatus("TP-L001", LessonProgressStatus.COMPLETED, nowMillis = 2000L)
    progress = repository.learningProgressFlow.first()
    assertTrue(progress.first { it.id == "LESSON:TP-L001" }.completed)

    // 2. Glossary bookmarking
    repository.toggleBookmark("TP-G-001", "GLOSSARY")
    var bookmarks = repository.bookmarksFlow.first()
    assertTrue(bookmarks.any { it.id == "GLOSSARY:TP-G-001" })
    repository.toggleBookmark("TP-G-001", "GLOSSARY")
    bookmarks = repository.bookmarksFlow.first()
    assertFalse(bookmarks.any { it.id == "GLOSSARY:TP-G-001" })

    // 3. Case study reflection
    repository.saveCaseStudyReflection("TP-CS001", "حجم را نباید پس از برد بالا برد.", nowMillis = 3000L)
    progress = repository.learningProgressFlow.first()
    assertEquals("حجم را نباید پس از برد بالا برد.", progress.first { it.id == "CASE_STUDY:TP-CS001" }.reflectionNote)

    // 4. Daily exercise draft & completion
    repository.saveDailyExerciseProgress("TP-EX001", completed = false, reflectionNote = "یادداشت اولیه", nowMillis = 4000L)
    progress = repository.learningProgressFlow.first()
    assertFalse(progress.first { it.id == "DAILY_EXERCISE:TP-EX001" }.completed)
    repository.saveDailyExerciseProgress("TP-EX001", completed = true, reflectionNote = "یادداشت نهایی", nowMillis = 5000L)
    progress = repository.learningProgressFlow.first()
    assertTrue(progress.first { it.id == "DAILY_EXERCISE:TP-EX001" }.completed)
    assertEquals("یادداشت نهایی", progress.first { it.id == "DAILY_EXERCISE:TP-EX001" }.reflectionNote)

    // 5. Three-state checklist persistence (DONE / NOT_DONE / NOT_APPLICABLE)
    val checklist = contentRepo.getChecklistById("TP-CL001")!!
    val states = mapOf(
      "I01" to ChecklistItemState.DONE,
      "I02" to ChecklistItemState.DONE,
      "I03" to ChecklistItemState.NOT_APPLICABLE,
      "I04" to ChecklistItemState.NOT_DONE,
      // I05..I07 omitted intentionally -> must default to NOT_DONE, never DONE
    )
    val run = repository.saveChecklistRun(checklist, states, notes = "بررسی پیش از ورود", nowMillis = 6000L)
    assertEquals(2, run.doneCount)
    assertEquals(1, run.notApplicableCount)
    assertEquals(4, run.notDoneCount)
    assertEquals(7, run.totalItems)

    val savedRuns = repository.observeChecklistRuns("TP-CL001").first()
    assertEquals(1, savedRuns.size)
    val parsedAnswers = repository.parseChecklistRunAnswers(savedRuns.first())
    assertEquals(ChecklistItemState.NOT_APPLICABLE.name, parsedAnswers.first { it.itemId == "I03" }.state)
    assertEquals(ChecklistItemState.NOT_DONE.name, parsedAnswers.first { it.itemId == "I05" }.state)
  }

  @Test
  fun migration4To5_preservesExistingUserRecordsAndCreatesChecklistRuns(): Unit = runBlocking {
    val dbName = "migration_4_5_test_${System.currentTimeMillis()}.db"
    val sqlite = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `local_user_profile` (`id` TEXT NOT NULL, `experienceLevel` TEXT NOT NULL, `preferredMarkets` TEXT NOT NULL, `tradingStyle` TEXT NOT NULL, `baseCurrency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `legal_acceptance` (`documentType` TEXT NOT NULL, `documentVersion` TEXT NOT NULL, `accepted` INTEGER NOT NULL, `acceptedAt` INTEGER NOT NULL, PRIMARY KEY(`documentType`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trading_rules` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `ruleType` TEXT NOT NULL, `ruleValue` REAL, `ruleTextValue` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `priority` INTEGER NOT NULL, `version` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `behavioral_assessments` (`id` TEXT NOT NULL, `assessmentType` TEXT NOT NULL, `topicConceptId` TEXT, `targetQuestionIdsJson` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER, `status` TEXT NOT NULL, `totalScore` REAL, `riskSignalPercent` REAL, `contentVersion` TEXT NOT NULL, PRIMARY KEY(`id`))")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `assessment_answers` (`id` TEXT NOT NULL, `assessmentId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `conceptId` TEXT NOT NULL, `selectedOptionLabel` TEXT NOT NULL, `answerValue` INTEGER NOT NULL, `answeredAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`assessmentId`) REFERENCES `behavioral_assessments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `behavioral_indicators` (`id` TEXT NOT NULL, `assessmentId` TEXT NOT NULL, `conceptId` TEXT NOT NULL, `score` REAL NOT NULL, `evidenceCount` INTEGER NOT NULL, `bandLabel` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`assessmentId`) REFERENCES `behavioral_assessments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `trades` (`id` TEXT NOT NULL, `market` TEXT NOT NULL, `asset` TEXT NOT NULL, `symbol` TEXT NOT NULL, `direction` TEXT NOT NULL, `strategy` TEXT NOT NULL, `entryPrice` REAL, `exitPrice` REAL, `stopLoss` REAL, `takeProfit` REAL, `positionSize` REAL, `leverage` REAL NOT NULL, `fees` REAL NOT NULL, `netResult` REAL, `balanceBefore` REAL, `balanceAfter` REAL, `riskPercentage` REAL, `entryDate` INTEGER NOT NULL, `exitDate` INTEGER, `emotionalState` TEXT NOT NULL, `entryRationale` TEXT NOT NULL, `exitRationale` TEXT NOT NULL, `mistakes` TEXT NOT NULL, `lessons` TEXT NOT NULL, `ruleAdherence` INTEGER NOT NULL, `violatedRulesSummary` TEXT NOT NULL, `stopLossStatus` TEXT NOT NULL DEFAULT 'UNKNOWN', `baseCurrency` TEXT NOT NULL DEFAULT '', `isDraft` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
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
    sqlite.execSQL("INSERT INTO `trades` VALUES ('t_v4', 'رمزارز', 'BTC', 'BTCUSDT', 'LONG', 'Breakout', 100.0, 110.0, 95.0, 115.0, 1.0, 1.0, 0.0, 10.0, 1000.0, 1010.0, 1.0, 1000, 2000, 'آرام و متمرکز', 'Reason', '', '', '', 1, '', 'STOP_LOSS_DEFINED', 'USDT', 0, 1000, 2000)")
    sqlite.execSQL("INSERT INTO `learning_progress` VALUES ('CONCEPT:TP-C001', 'TP-C001', 'CONCEPT', 100, 1, 0, NULL, '', 1000)")
    sqlite.version = 4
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

    assertNotNull(migratedDb.tradeDao().getTradeById("t_v4"))
    assertEquals(1, migratedDb.learningDao().getAllProgressOnce().size)
    assertTrue(migratedDb.learningDao().getAllChecklistRunsOnce().isEmpty())
    migratedDb.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun backupManager_roundTripsChecklistRunsAndRestoresLegacySchemaV1Backups(): Unit = runBlocking {
    val checklist = contentRepo.getChecklistById("TP-CL002")!!
    repository.saveChecklistRun(
      checklist = checklist,
      itemStates = mapOf("I01" to ChecklistItemState.DONE, "I02" to ChecklistItemState.NOT_APPLICABLE),
      notes = "بکاپ تست",
      nowMillis = 7000L,
    )
    val backupJson = repository.createBackupJsonString("1.0")
    val bm = BackupManager(context)
    val validation = bm.validateBackupJson(backupJson)
    assertTrue(validation.isValid)
    assertEquals(1, validation.payload?.checklistRuns?.size)

    // Simulate restoring into empty DB
    db.clearAllTables()
    assertTrue(db.learningDao().getAllChecklistRunsOnce().isEmpty())
    repository.restoreFromPayload(validation.payload!!)
    assertEquals(1, db.learningDao().getAllChecklistRunsOnce().size)

    // Verify legacy schema v1 backup JSON without checklistRuns field restores cleanly
    val legacyV1Json =
      bm.serializeBackup(
        appVersion = "1.0",
        contentVersion = "1.0.0-fa-draft",
        prefs = AppPreferencesState(onboardingCompleted = true),
        profile = null,
        legal = emptyList(),
        rules = emptyList(),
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
      ).replace("\"backupSchemaVersion\": ${BackupManager.CURRENT_BACKUP_SCHEMA_VERSION}", "\"backupSchemaVersion\": 1")
    val legacyValidation = bm.validateBackupJson(legacyV1Json)
    assertTrue(legacyValidation.isValid)
    assertTrue(legacyValidation.payload!!.checklistRuns.isEmpty())
  }

  @Test
  fun knowledgeScreen_tabsSwitchBetweenExistingConceptsAndNewSections() {
    val container = AppContainer(context)
    composeTestRule.setContent {
      TradePauseTheme {
        KnowledgeScreen(
          container = container,
          onOpenConcept = {},
          onOpenDecisionLab = {},
          onOpenLesson = {},
          onOpenGlossaryEntry = {},
          onOpenChecklist = {},
          onOpenCaseStudy = {},
          onOpenDailyExercise = {},
          onOpenRiskGuide = {},
          onOpenRiskLab = {},
          onOpenSources = {},
          onOpenSettings = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_decision_lab_button").assertExists()

    composeTestRule.onNodeWithTag("knowledge_tab_academy").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("آکادمی معامله‌گری رفتاری").assertExists()

    composeTestRule.onNodeWithTag("knowledge_tab_glossary").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("واژه‌نامه تخصصی تریدپاز").assertExists()

    composeTestRule.onNodeWithTag("knowledge_tab_checklists").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("چک‌لیست‌های اجرایی معامله‌گر").assertExists()

    composeTestRule.onNodeWithTag("knowledge_tab_cases").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("مطالعات موردی فرضی و آموزشی").assertExists()

    composeTestRule.onNodeWithTag("knowledge_tab_exercises").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("today_daily_exercise_card").assertExists()

    composeTestRule.onNodeWithTag("knowledge_tab_risk_guides").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("راهنماهای عملی مدیریت ریسک").assertExists()
  }
}
