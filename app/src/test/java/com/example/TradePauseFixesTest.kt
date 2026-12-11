package com.example

import android.content.Context
import android.content.pm.ApplicationInfo
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.content.BehavioralDimension
import com.example.core.content.ContentRepository
import com.example.core.database.TradePauseDatabase
import com.example.core.datastore.AppPreferencesState
import com.example.core.datastore.UserPreferencesRepository
import com.example.core.localization.PersianUtils
import com.example.core.notifications.ReminderKind
import com.example.core.notifications.ReminderScheduler
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.RuleAdherenceStatus
import com.example.data.entities.StopLossStatus
import com.example.data.entities.TradeAttachmentEntity
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradingRuleEntity
import com.example.data.repository.TradePauseRepository
import com.example.domain.engines.AnalyticsEngine
import com.example.domain.engines.AnalyticsPeriod
import com.example.domain.engines.BackupAttachmentDto
import com.example.domain.engines.BackupManager
import com.example.domain.engines.BackupPayload
import com.example.domain.engines.BackupPreferencesDto
import com.example.domain.engines.ChecklistResponse
import com.example.domain.engines.DrawdownDataStatus
import com.example.domain.engines.DrawdownMethod
import com.example.domain.engines.PreTradeChecklistInput
import com.example.domain.engines.ReadinessStatus
import com.example.domain.engines.RiskCalculationInput
import com.example.domain.engines.RiskCalculatorEngine
import com.example.domain.engines.RuleEvaluationEngine
import com.example.domain.engines.ScoringEngine
import com.example.domain.engines.TiltDetectorEngine
import com.example.domain.engines.TradeDirection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TradePauseFixesTest {

  private lateinit var context: Context
  private lateinit var db: TradePauseDatabase
  private lateinit var contentRepo: ContentRepository
  private lateinit var prefsRepo: UserPreferencesRepository
  private lateinit var backupManager: BackupManager
  private lateinit var reminderScheduler: ReminderScheduler
  private lateinit var repository: TradePauseRepository

  private val ruleEngine = RuleEvaluationEngine()
  private val scoringEngine = ScoringEngine()
  private val analyticsEngine = AnalyticsEngine()
  private val tiltEngine = TiltDetectorEngine()
  private val riskEngine = RiskCalculatorEngine()

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "trade_charts").deleteRecursively()
    db = Room.inMemoryDatabaseBuilder(context, TradePauseDatabase::class.java).allowMainThreadQueries().build()
    contentRepo = ContentRepository(context)
    prefsRepo = UserPreferencesRepository(context)
    backupManager = BackupManager(context)
    reminderScheduler = ReminderScheduler(context)
    repository = TradePauseRepository(context, db, prefsRepo, contentRepo, backupManager, reminderScheduler)
  }

  @After
  fun tearDown() {
    reminderScheduler.cancelAllReminders()
    File(context.filesDir, "trade_charts").deleteRecursively()
    db.close()
  }

  // 1. Trade Guard false-positive readiness & directional SL validation
  @Test
  fun tradeGuard_unansweredDefaults_neverReady_andEnforcesLongShortStopDirection() {
    val defaultInput = PreTradeChecklistInput()
    assertEquals(ChecklistResponse.UNKNOWN, defaultInput.chasingRecentMove)
    assertEquals(ChecklistResponse.UNKNOWN, defaultInput.hasDefinedStopLoss)
    assertEquals(ChecklistResponse.UNKNOWN, defaultInput.sizeMatchesCapital)
    assertEquals(ChecklistResponse.UNKNOWN, defaultInput.checkedOpposingEvidence)
    assertEquals(ChecklistResponse.UNKNOWN, defaultInput.alignsWithStrategy)
    assertEquals(ChecklistResponse.UNKNOWN, defaultInput.calmEmotionalState)

    val defaultEval =
      ruleEngine.evaluatePreTrade(
        input = defaultInput,
        activeRules = emptyList(),
        allTrades = emptyList(),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
      )
    assertEquals(ReadinessStatus.NEEDS_REVIEW, defaultEval.status)

    val fullyConfirmedBase =
      PreTradeChecklistInput(
        chasingRecentMove = ChecklistResponse.NO,
        recoveringPreviousLoss = ChecklistResponse.NO,
        hasDefinedStopLoss = ChecklistResponse.YES,
        sizeMatchesCapital = ChecklistResponse.YES,
        checkedOpposingEvidence = ChecklistResponse.YES,
        alignsWithStrategy = ChecklistResponse.YES,
        calmEmotionalState = ChecklistResponse.YES,
        outsideDailyPlan = ChecklistResponse.NO,
        direction = TradeDirection.LONG,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = 115.0,
        plannedRiskPercent = 1.0,
        whyFail = "Price loses support",
        opposingEvidence = "Overhead resistance",
        invalidationCriteria = "Close below 95",
      )

    // LONG with stop == entry or stop > entry must NOT be READY
    val longEqualStop =
      ruleEngine.evaluatePreTrade(
        input = fullyConfirmedBase.copy(direction = TradeDirection.LONG, entryPrice = 100.0, stopLossPrice = 100.0),
        activeRules = emptyList(),
        allTrades = emptyList(),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
      )
    assertEquals(ReadinessStatus.NEEDS_REVIEW, longEqualStop.status)

    val longInvertedStop =
      ruleEngine.evaluatePreTrade(
        input = fullyConfirmedBase.copy(direction = TradeDirection.LONG, entryPrice = 100.0, stopLossPrice = 105.0),
        activeRules = emptyList(),
        allTrades = emptyList(),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
      )
    assertEquals(ReadinessStatus.NEEDS_REVIEW, longInvertedStop.status)

    // SHORT with stop == entry or stop < entry must NOT be READY
    val shortEqualStop =
      ruleEngine.evaluatePreTrade(
        input = fullyConfirmedBase.copy(
          direction = TradeDirection.SHORT,
          entryPrice = 100.0,
          stopLossPrice = 100.0,
          targetPrice = 90.0,
        ),
        activeRules = emptyList(),
        allTrades = emptyList(),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
      )
    assertEquals(ReadinessStatus.NEEDS_REVIEW, shortEqualStop.status)

    val shortInvertedStop =
      ruleEngine.evaluatePreTrade(
        input = fullyConfirmedBase.copy(
          direction = TradeDirection.SHORT,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 90.0,
        ),
        activeRules = emptyList(),
        allTrades = emptyList(),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
      )
    assertEquals(ReadinessStatus.NEEDS_REVIEW, shortInvertedStop.status)

    // Valid SHORT (stop > entry, target < entry) -> READY
    val shortValid =
      ruleEngine.evaluatePreTrade(
        input = fullyConfirmedBase.copy(
          direction = TradeDirection.SHORT,
          entryPrice = 100.0,
          stopLossPrice = 105.0,
          targetPrice = 90.0,
        ),
        activeRules = emptyList(),
        allTrades = emptyList(),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
      )
    assertEquals(ReadinessStatus.READY, shortValid.status)
  }

  // 2. Behavioral scoring: 3-state RuleAdherenceStatus.UNKNOWN exclusion & LOSS_RESPONSE
  @Test
  fun scoringAnalyticsAndTilt_excludeUnknownRuleAdherenceAndMissingLossTransitions() {
    val t0 = 1_765_000_000_000L
    // 1 ADHERED, 1 VIOLATED, 3 UNKNOWN -> rule adherence must be 50% (1/2), NEVER 80% or 20%
    val trades =
      listOf(
        makeTrade("t1", net = 20.0, risk = 1.0, time = t0, adherence = RuleAdherenceStatus.ADHERED),
        makeTrade("t2", net = -15.0, risk = 1.0, time = t0 + 1000, adherence = RuleAdherenceStatus.VIOLATED),
        makeTrade("t3", net = 10.0, risk = 1.0, time = t0 + 2000, adherence = RuleAdherenceStatus.UNKNOWN),
        makeTrade("t4", net = 10.0, risk = 1.0, time = t0 + 3000, adherence = RuleAdherenceStatus.UNKNOWN),
        makeTrade("t5", net = 10.0, risk = 1.0, time = t0 + 4000, adherence = RuleAdherenceStatus.UNKNOWN),
      )

    val discipline = scoringEngine.computeDisciplineScore(emptyList(), emptyList(), trades, defaultRiskLimitPct = 1.0)
    assertEquals(50, discipline.ruleAdherenceSubscore)
    assertEquals(2, discipline.evaluatedRuleTrades)
    assertEquals(3, discipline.unknownRuleTrades)
    assertEquals(1, discipline.adheredRuleTrades)
    assertEquals(1, discipline.violatedRuleTrades)

    val report = analyticsEngine.computeReport(trades, "کل", 1.0, expectedBaseCurrency = "USDT")
    assertEquals(50.0, report.ruleAdherencePercent ?: -1.0, 1e-6)

    // Tilt detector must NOT treat UNKNOWN trades as repeated rule violations
    val unknownOnly =
      (1..5).map { idx ->
        makeTrade(
          id = "u$idx",
          net = 10.0,
          risk = 1.0,
          time = t0 + idx * 1000L,
          adherence = RuleAdherenceStatus.UNKNOWN,
        )
      }
    val tilt = tiltEngine.evaluateTilt(unknownOnly, maxConsecutiveLossesThreshold = 3, maxDailyTradesThreshold = 10, defaultCooldownMinutes = 30)
    assertFalse(tilt.signals.any { it.title.contains("نقض قوانین") })

    // LOSS_RESPONSE must skip transitions missing prevRisk, nextRisk, or with next.adherence == UNKNOWN
    val lossResponseTrades =
      listOf(
        // Transition 1 (VALID -> disciplined): prevRisk=1.0, nextRisk=1.0, next=ADHERED
        makeTrade("lr1", net = -20.0, risk = 1.0, time = t0 + 10_000, adherence = RuleAdherenceStatus.ADHERED),
        makeTrade("lr2", net = -15.0, risk = 1.0, time = t0 + 20_000, adherence = RuleAdherenceStatus.ADHERED),
        // Transition 2 (VALID -> undisciplined): prevRisk=1.0, nextRisk=2.0 (>1.25x), next=VIOLATED
        makeTrade("lr3", net = -30.0, risk = 2.0, time = t0 + 30_000, adherence = RuleAdherenceStatus.VIOLATED),
        // Transition 3 (INVALID/UNKNOWN -> skipped): prevRisk=2.0, nextRisk=null, next=UNKNOWN
        makeTrade("lr4", net = -10.0, risk = null, time = t0 + 40_000, adherence = RuleAdherenceStatus.UNKNOWN),
        // Transition 4 (INVALID -> skipped): prevRisk=null, nextRisk=1.0, next=ADHERED
        makeTrade("lr5", net = 15.0, risk = 1.0, time = t0 + 50_000, adherence = RuleAdherenceStatus.ADHERED),
      )
    val dims = scoringEngine.computeDimensionProfiles(emptyList(), lossResponseTrades, defaultRiskLimitPct = 1.0)
    val lossResponse = dims.first { it.dimension == BehavioralDimension.LOSS_RESPONSE }
    // 2 valid transitions (lr1->lr2 compliant, lr2->lr3 non-compliant) -> 50%, 2 skipped
    assertEquals(50, lossResponse.observedTradeScore)
    assertEquals(2, lossResponse.observedEvidenceCount)
  }

  // 3. Multi-currency safety across RuleEvaluationEngine, AnalyticsEngine, and WhatIfReport
  @Test
  fun multiCurrencyMismatchOrBlank_blocksMonetaryAggregationAcrossEngines() {
    val utc = TimeZone.getTimeZone("UTC")
    val entryTs = utcTimestamp(2026, 12, 10, 9, 0)
    val exitTs = utcTimestamp(2026, 12, 10, 11, 0)

    val usdtTrade =
      makeTrade("usdt1", net = -20.0, risk = 1.0, time = entryTs, currency = "USDT")
        .copy(exitDate = exitTs, balanceBefore = 1000.0, balanceAfter = 980.0)
    val eurTrade =
      makeTrade("eur1", net = -50.0, risk = 1.0, time = entryTs + 1000, currency = "EUR")
        .copy(exitDate = exitTs + 1000, balanceBefore = 980.0, balanceAfter = 930.0)
    val blankCurrencyTrade =
      makeTrade("blank1", net = -10.0, risk = 1.0, time = entryTs + 2000, currency = "")
        .copy(exitDate = exitTs + 2000)

    val confirmedChecklist =
      PreTradeChecklistInput(
        chasingRecentMove = ChecklistResponse.NO,
        recoveringPreviousLoss = ChecklistResponse.NO,
        hasDefinedStopLoss = ChecklistResponse.YES,
        sizeMatchesCapital = ChecklistResponse.YES,
        checkedOpposingEvidence = ChecklistResponse.YES,
        alignsWithStrategy = ChecklistResponse.YES,
        calmEmotionalState = ChecklistResponse.YES,
        outsideDailyPlan = ChecklistResponse.NO,
        direction = TradeDirection.LONG,
        entryPrice = 100.0,
        stopLossPrice = 95.0,
        targetPrice = 115.0,
        plannedRiskPercent = 1.0,
        whyFail = "Fail",
        opposingEvidence = "Opposing",
        invalidationCriteria = "Break 95",
      )

    // Mixed currencies in RuleEvaluationEngine -> NEEDS_REVIEW, null monetary sums
    val mixedEval =
      ruleEngine.evaluatePreTrade(
        input = confirmedChecklist,
        activeRules = emptyList(),
        allTrades = listOf(usdtTrade, eurTrade),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        baseCurrency = "USDT",
        timeZone = utc,
        snapshotBaseCurrency = "USDT",
      )
    assertFalse(mixedEval.dailyRisk.isCurrencyConsistent)
    assertNull(mixedEval.dailyRisk.realizedDailyNetPnL)
    assertNull(mixedEval.dailyRisk.projectedDayPnL)
    assertEquals(ReadinessStatus.NEEDS_REVIEW, mixedEval.status)

    // Snapshot currency conflict -> also rejected
    val snapshotConflictEval =
      ruleEngine.evaluatePreTrade(
        input = confirmedChecklist,
        activeRules = emptyList(),
        allTrades = listOf(usdtTrade),
        dayStartEquity = 1000.0,
        isStartingEquityConfirmed = true,
        targetDateKey = "2026-12-10",
        baseCurrency = "USDT",
        timeZone = utc,
        snapshotBaseCurrency = "IRT",
      )
    assertFalse(snapshotConflictEval.dailyRisk.isCurrencyConsistent)
    assertNull(snapshotConflictEval.dailyRisk.realizedDailyNetPnL)
    assertEquals(ReadinessStatus.NEEDS_REVIEW, snapshotConflictEval.status)

    // AnalyticsEngine mixed currencies & blank currency
    val mixedReport = analyticsEngine.computeReport(listOf(usdtTrade, eurTrade), "کل", 1.0, expectedBaseCurrency = "USDT")
    assertFalse(mixedReport.isCurrencyConsistent)
    assertNull(mixedReport.totalNetPnl)
    assertNull(mixedReport.maxDrawdownAmount)
    assertNull(mixedReport.maxDrawdownPercent)
    assertNull(mixedReport.cumulativePnlDrawdownAmount)
    assertEquals(DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY, mixedReport.drawdownDataStatus)
    assertEquals(DrawdownMethod.UNAVAILABLE, mixedReport.drawdownMethod)

    val blankReport = analyticsEngine.computeReport(listOf(usdtTrade, blankCurrencyTrade), "کل", 1.0, expectedBaseCurrency = "USDT")
    assertFalse(blankReport.isCurrencyConsistent)
    assertNull(blankReport.totalNetPnl)

    // WhatIf simulators must reject mixed currencies
    val w1 = analyticsEngine.simulateRespectStopLoss(listOf(usdtTrade, eurTrade), expectedBaseCurrency = "USDT")
    val w2 = analyticsEngine.simulateCapRiskToLimit(listOf(usdtTrade, eurTrade), 1.0, expectedBaseCurrency = "USDT")
    val w3 = analyticsEngine.simulateRespectDailyMaxTrades(listOf(usdtTrade, eurTrade), 2, expectedBaseCurrency = "USDT", timeZone = utc)
    listOf(w1, w2, w3).forEach { w ->
      assertFalse(w.isCalculable)
      assertNull(w.actualNetPnl)
      assertNull(w.hypotheticalNetPnl)
      assertNull(w.difference)
    }
  }

  // 4. Analytics DAILY local calendar boundary & simulateRespectDailyMaxTrades
  @Test
  fun analytics_dailyFilterUsesLocalCalendarDay_andWhatIfDailyMaxGroupsByEntryDate() {
    val tehran = TimeZone.getTimeZone("Asia/Tehran") // UTC+03:30
    // Local day 2026-12-11 in Tehran:
    // 2026-12-10 20:29:50 UTC == 2026-12-10 23:59:50 Tehran (YESTERDAY, even though < 1 hour earlier!)
    // 2026-12-10 20:30:05 UTC == 2026-12-11 00:00:05 Tehran (TODAY)
    // 2026-12-11 08:00:00 UTC == 2026-12-11 11:30:00 Tehran (NOW)
    val yesterdayLate = utcTimestamp(2026, 12, 10, 20, 29, 50)
    val todayEarly = utcTimestamp(2026, 12, 10, 20, 30, 5)
    val nowMillis = utcTimestamp(2026, 12, 11, 8, 0, 0)

    val tradeYesterday =
      makeTrade("y1", net = -30.0, risk = 1.0, time = yesterdayLate - 60_000).copy(exitDate = yesterdayLate)
    val tradeToday =
      makeTrade("t1", net = 50.0, risk = 1.0, time = todayEarly - 60_000).copy(exitDate = todayEarly)

    val dailyFiltered =
      analyticsEngine.filterByPeriod(
        trades = listOf(tradeYesterday, tradeToday),
        period = AnalyticsPeriod.DAILY,
        nowMillis = nowMillis,
        timeZone = tehran,
      )
    assertEquals(listOf("t1"), dailyFiltered.map { it.id })

    // simulateRespectDailyMaxTrades groups by entryDate in local timeZone, ignores drafts, rejects <= 0
    val day1Entry1 = utcTimestamp(2026, 12, 10, 6, 0)
    val day1Entry2 = utcTimestamp(2026, 12, 10, 10, 0)
    val day1Entry3Draft = utcTimestamp(2026, 12, 10, 12, 0)
    val day1Entry4 = utcTimestamp(2026, 12, 10, 14, 0)

    val d1t1 = makeTrade("d1t1", net = 40.0, risk = 1.0, time = day1Entry1).copy(exitDate = utcTimestamp(2026, 12, 10, 8, 0))
    val d1t2 = makeTrade("d1t2", net = 20.0, risk = 1.0, time = day1Entry2).copy(exitDate = utcTimestamp(2026, 12, 11, 8, 0))
    val d1Draft = makeTrade("d1draft", net = 999.0, risk = 1.0, time = day1Entry3Draft).copy(isDraft = true)
    val d1t3 = makeTrade("d1t3", net = -100.0, risk = 1.0, time = day1Entry4).copy(exitDate = utcTimestamp(2026, 12, 12, 8, 0))

    val whatIfMax2 =
      analyticsEngine.simulateRespectDailyMaxTrades(
        trades = listOf(d1t1, d1t2, d1Draft, d1t3),
        maxDailyTrades = 2,
        expectedBaseCurrency = "USDT",
        timeZone = tehran,
      )
    assertTrue(whatIfMax2.isCalculable)
    assertEquals(-40.0, whatIfMax2.actualNetPnl ?: Double.NaN, 1e-6)
    assertEquals(60.0, whatIfMax2.hypotheticalNetPnl ?: Double.NaN, 1e-6)
    assertEquals(1, whatIfMax2.affectedTradesCount) // Only d1t3 skipped; draft ignored

    val invalidMax = analyticsEngine.simulateRespectDailyMaxTrades(listOf(d1t1), maxDailyTrades = 0)
    assertFalse(invalidMax.isCalculable)
  }

  // 5. Safe backup restore, Base64 bounds, missing attachment omission, v2 adherence migration, rollback
  @Test
  fun backupRestore_validatesSize_migratesLegacyAdherence_omitsMissing_andPreservesPriorFilesOnRollback(): Unit = runBlocking {
    val oversizedBase64 = "A".repeat((BackupManager.MAX_ATTACHMENT_BASE64_LENGTH + 100L).toInt())
    assertFalse(backupManager.isWithinBase64SizeBound(oversizedBase64))

    val stagingTemp = File(context.filesDir, "test_staging_temp").apply { mkdirs() }
    assertNull(backupManager.restoreAttachmentImageFileToDir(stagingTemp, "att_big", "big.jpg", oversizedBase64))
    stagingTemp.deleteRecursively()

    val samplePngBytes = byteArrayOf(1, 2, 3, 4, 5, 6)
    val validBase64 = Base64.encodeToString(samplePngBytes, Base64.NO_WRAP)

    val v2Payload =
      BackupPayload(
        backupSchemaVersion = 2,
        appVersion = "1.0",
        contentVersion = "1.0.0",
        exportedAt = System.currentTimeMillis(),
        preferences = BackupPreferencesDto(onboardingCompleted = true),
        trades =
          listOf(
            // Legacy v2 trade: ruleAdherence = true, isDraft = false -> ADHERED
            makeTrade("v2_adhered", net = 10.0, risk = 1.0, time = 1000L, adherence = RuleAdherenceStatus.UNKNOWN)
              .copy(ruleAdherence = true, ruleAdherenceStatus = RuleAdherenceStatus.UNKNOWN.name, isDraft = false),
            // Legacy v2 trade: ruleAdherence = false, isDraft = false -> VIOLATED
            makeTrade("v2_violated", net = -10.0, risk = 1.0, time = 2000L, adherence = RuleAdherenceStatus.UNKNOWN)
              .copy(ruleAdherence = false, ruleAdherenceStatus = RuleAdherenceStatus.UNKNOWN.name, isDraft = false),
            // Legacy v2 draft: ruleAdherence = true, isDraft = true -> UNKNOWN
            makeTrade("v2_draft", net = 0.0, risk = 1.0, time = 3000L, adherence = RuleAdherenceStatus.UNKNOWN)
              .copy(ruleAdherence = true, ruleAdherenceStatus = RuleAdherenceStatus.UNKNOWN.name, isDraft = true),
          ),
        attachments =
          listOf(
            BackupAttachmentDto(
              attachment = TradeAttachmentEntity("att_valid", "v2_adhered", "/old/path/valid.jpg", "valid.jpg", 1000L),
              imageBase64 = validBase64,
            ),
            BackupAttachmentDto(
              attachment = TradeAttachmentEntity("att_missing", "v2_violated", "/old/path/missing.jpg", "missing.jpg", 2000L),
              imageBase64 = null,
            ),
          ),
      )

    val outcome = repository.restoreFromPayload(v2Payload)
    assertEquals(1, outcome.restoredAttachmentsCount)
    assertEquals(1, outcome.skippedAttachmentsCount)

    val restoredAdhered = db.tradeDao().getTradeById("v2_adhered")
    val restoredViolated = db.tradeDao().getTradeById("v2_violated")
    val restoredDraft = db.tradeDao().getTradeById("v2_draft")
    assertEquals(RuleAdherenceStatus.ADHERED, restoredAdhered?.resolvedRuleAdherenceStatus())
    assertEquals(RuleAdherenceStatus.VIOLATED, restoredViolated?.resolvedRuleAdherenceStatus())
    assertEquals(RuleAdherenceStatus.UNKNOWN, restoredDraft?.resolvedRuleAdherenceStatus())

    // Only att_valid should exist in DB and on disk; att_missing was omitted cleanly
    val restoredAttachments = db.tradeDao().getAllAttachmentsOnce()
    assertEquals(1, restoredAttachments.size)
    assertEquals("att_valid", restoredAttachments.first().id)
    val restoredFile = File(restoredAttachments.first().localUri)
    assertTrue(restoredFile.exists() && restoredFile.length() == samplePngBytes.size.toLong())

    // Now test atomic preservation / rollback if Room transaction fails
    val failingPayload =
      v2Payload.copy(
        backupSchemaVersion = BackupManager.CURRENT_BACKUP_SCHEMA_VERSION,
        // Foreign key violation: assessmentId "non_existent" does not exist in behavioral_assessments
        assessmentAnswers =
          listOf(
            AssessmentAnswerEntity(
              id = "bad_ans",
              assessmentId = "non_existent",
              questionId = "TP-Q001",
              conceptId = "TP-C001",
              selectedOptionLabel = "بله",
              answerValue = 1,
              answeredAt = 1000L,
            )
          ),
        attachments =
          listOf(
            BackupAttachmentDto(
              attachment = TradeAttachmentEntity("att_new", "v2_adhered", "/tmp/new.jpg", "new.jpg", 5000L),
              imageBase64 = validBase64,
            )
          ),
      )

    var threw = false
    try {
      repository.restoreFromPayload(failingPayload)
    } catch (_: Throwable) {
      threw = true
    }
    assertTrue("Expected Room constraint failure to abort restore", threw)
    // Existing attachment file must remain intact on disk and staging directories must be cleaned up
    assertTrue(restoredFile.exists())
    val tempDirs = context.filesDir.listFiles()?.filter { it.name.startsWith("trade_charts_staging_") }.orEmpty()
    assertTrue(tempDirs.isEmpty())
  }

  // 6. Room v5 -> v6 migration
  @Test
  fun roomMigration5To6_backfillsRuleAdherenceStatusSafely(): Unit = runBlocking {
    val dbName = "migration_5_6_test_${System.currentTimeMillis()}.db"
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
    sqlite.execSQL("CREATE TABLE IF NOT EXISTS `checklist_runs` (`id` TEXT NOT NULL, `checklistId` TEXT NOT NULL, `checklistTitleFa` TEXT NOT NULL, `stageFa` TEXT NOT NULL, `itemStatesJson` TEXT NOT NULL, `doneCount` INTEGER NOT NULL, `notDoneCount` INTEGER NOT NULL, `notApplicableCount` INTEGER NOT NULL, `totalItems` INTEGER NOT NULL, `notes` TEXT NOT NULL, `completedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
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
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_checklist_runs_checklistId` ON `checklist_runs` (`checklistId`)")
    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_checklist_runs_completedAt` ON `checklist_runs` (`completedAt`)")

    sqlite.execSQL("INSERT INTO `trades` VALUES ('t_adhered', 'رمزارز', 'BTC', 'BTCUSDT', 'LONG', 'Breakout', 100.0, 110.0, 95.0, 115.0, 1.0, 1.0, 0.0, 10.0, 1000.0, 1010.0, 1.0, 1000, 2000, 'آرام و متمرکز', 'Reason', '', '', '', 1, '', 'STOP_LOSS_DEFINED', 'USDT', 0, 1000, 2000)")
    sqlite.execSQL("INSERT INTO `trades` VALUES ('t_violated', 'رمزارز', 'BTC', 'BTCUSDT', 'LONG', 'Breakout', 100.0, 90.0, 95.0, 115.0, 1.0, 1.0, 0.0, -10.0, 1000.0, 990.0, 1.0, 1000, 2000, 'مضطرب', 'Reason', '', '', '', 0, 'Risk', 'STOP_LOSS_DEFINED', 'USDT', 0, 1000, 2000)")
    sqlite.execSQL("INSERT INTO `trades` VALUES ('t_draft', 'رمزارز', 'ETH', 'ETHUSDT', 'LONG', 'Breakout', 100.0, NULL, 95.0, 115.0, 1.0, 1.0, 0.0, NULL, NULL, NULL, 1.0, 1000, NULL, 'آرام و متمرکز', 'Reason', '', '', '', 1, '', 'STOP_LOSS_DEFINED', 'USDT', 1, 1000, 2000)")
    sqlite.version = 5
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

    assertEquals(RuleAdherenceStatus.ADHERED, migratedDb.tradeDao().getTradeById("t_adhered")?.resolvedRuleAdherenceStatus())
    assertEquals(RuleAdherenceStatus.VIOLATED, migratedDb.tradeDao().getTradeById("t_violated")?.resolvedRuleAdherenceStatus())
    assertEquals(RuleAdherenceStatus.UNKNOWN, migratedDb.tradeDao().getTradeById("t_draft")?.resolvedRuleAdherenceStatus())
    migratedDb.close()
    context.deleteDatabase(dbName)
  }

  // 7. Offline local notification scheduling & allowBackup=false verification
  @Test
  fun reminderScheduler_schedulesAndCancelsAlarms_andManifestDisablesAutoBackup(): Unit = runBlocking {
    (context.applicationContext as? com.example.core.di.TradePauseApplication)?.initialSyncJob?.join()
    assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)

    reminderScheduler.syncReminders(
      AppPreferencesState(
        dailyReflectionReminder = true,
        weeklyReviewReminder = true,
        learningReminder = false,
        disciplineReminder = false,
      )
    )
    assertTrue(reminderScheduler.isScheduled(ReminderKind.DAILY_REFLECTION))
    assertTrue(reminderScheduler.isScheduled(ReminderKind.WEEKLY_REVIEW))
    assertFalse(reminderScheduler.isScheduled(ReminderKind.LEARNING))
    assertFalse(reminderScheduler.isScheduled(ReminderKind.DISCIPLINE))

    reminderScheduler.syncReminders(
      AppPreferencesState(
        dailyReflectionReminder = false,
        weeklyReviewReminder = false,
        learningReminder = false,
        disciplineReminder = false,
      )
    )
    assertFalse(reminderScheduler.isScheduled(ReminderKind.DAILY_REFLECTION))
    assertFalse(reminderScheduler.isScheduled(ReminderKind.WEEKLY_REVIEW))
  }

  // 8. Strict numeric parsing & RiskCalculatorEngine cost bounds + 100 unique scenarios
  @Test
  fun strictNumericValidationAndUniqueScenarioOptions() {
    assertNull(PersianUtils.parseLocalizedDouble("NaN"))
    assertNull(PersianUtils.parseLocalizedDouble("Infinity"))
    assertNull(PersianUtils.parseLocalizedDouble("-Infinity"))
    assertNull(PersianUtils.parseLocalizedDouble("abc"))
    assertEquals(12.5, PersianUtils.parseLocalizedDouble("۱۲٫۵") ?: 0.0, 1e-6)

    val combinedCostExceeds100 =
      riskEngine.calculate(
        RiskCalculationInput(
          accountBalance = 1000.0,
          riskPercentage = 1.0,
          entryPrice = 100.0,
          stopLossPrice = 95.0,
          targetPrice = 115.0,
          feeRatePercent = 60.0,
          slippagePercent = 40.0,
        )
      )
    assertFalse(combinedCostExceeds100.isValid)
    assertNotNull(combinedCostExceeds100.errorMessage)

    val scenarios = contentRepo.getScenarios()
    assertEquals(200, scenarios.size)
    val expandedOnly = scenarios.filter { it.scenarioId.removePrefix("TP-S").toIntOrNull()?.let { n -> n >= 101 } == true }
    assertEquals(100, expandedOnly.size)

    for (s in scenarios) {
      assertEquals(4, s.options.size)
      assertTrue("Scenario ${s.scenarioId} missing preferred option", s.options.any { it.optionId == s.processPreferredOption })
      val texts = s.options.map { it.textFa.trim() }
      assertEquals("Duplicate option inside ${s.scenarioId}", 4, texts.toSet().size)
      assertTrue(texts.all { it.isNotEmpty() })
      assertTrue(s.options.all { it.feedbackFa.trim().isNotEmpty() })
    }

    val allOptionTexts = mutableSetOf<String>()
    val allFeedbackTexts = mutableSetOf<String>()
    val optionSets = mutableSetOf<Set<String>>()
    for (s in expandedOnly) {
      val texts = s.options.map { it.textFa.trim() }
      allOptionTexts.addAll(texts)
      allFeedbackTexts.addAll(s.options.map { it.feedbackFa.trim() })
      optionSets.add(texts.toSet())
    }
    assertEquals(400, allOptionTexts.size)
    assertEquals(400, allFeedbackTexts.size)
    assertEquals(100, optionSets.size)
  }

  private fun utcTimestamp(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long {
    val cal =
      Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, second)
        set(Calendar.MILLISECOND, 0)
      }
    return cal.timeInMillis
  }

  private fun makeTrade(
    id: String,
    net: Double?,
    risk: Double?,
    time: Long,
    adherence: RuleAdherenceStatus = RuleAdherenceStatus.ADHERED,
    currency: String = "USDT",
  ) =
    TradeEntity(
      id = id,
      market = "رمزارز",
      asset = "BTC",
      symbol = "BTCUSDT",
      direction = "LONG",
      strategy = "Breakout",
      entryPrice = 100.0,
      exitPrice = 110.0,
      stopLoss = 95.0,
      takeProfit = 115.0,
      positionSize = 1.0,
      netResult = net,
      balanceAfter = null,
      riskPercentage = risk,
      entryDate = time,
      emotionalState = "آرام و متمرکز",
      entryRationale = "Test",
      ruleAdherence = adherence == RuleAdherenceStatus.ADHERED,
      ruleAdherenceStatus = adherence.name,
      stopLossStatus = StopLossStatus.STOP_LOSS_DEFINED.name,
      baseCurrency = currency,
      isDraft = false,
      createdAt = time,
      updatedAt = time,
    )
}
