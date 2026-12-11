package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.core.content.ChecklistSpec
import com.example.core.content.ContentRepository
import com.example.core.content.LessonProgressStatus
import com.example.core.database.TradePauseDatabase
import com.example.core.datastore.AppPreferencesState
import com.example.core.datastore.UserPreferencesRepository
import com.example.core.notifications.ReminderScheduler
import com.example.data.entities.ActivityRecordEntity
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.BehavioralIndicatorEntity
import com.example.data.entities.BookmarkEntity
import com.example.data.entities.ChecklistItemState
import com.example.data.entities.ChecklistRunEntity
import com.example.data.entities.ChecklistRunItemAnswer
import com.example.data.entities.CooldownRecordEntity
import com.example.data.entities.DailyEquitySnapshotEntity
import com.example.data.entities.LearningProgressEntity
import com.example.data.entities.LegalAcceptanceEntity
import com.example.data.entities.LocalUserProfileEntity
import com.example.data.entities.RuleAdherenceStatus
import com.example.data.entities.StopLossStatus
import com.example.data.entities.TradeAttachmentEntity
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradePlanEntity
import com.example.data.entities.TradingRuleEntity
import com.example.domain.engines.BackupManager
import com.example.domain.engines.BackupPayload
import com.example.domain.engines.DecisionLabSessionState
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class StorageUsageStats(
  val databaseBytes: Long,
  val attachmentsBytes: Long,
  val attachmentCount: Int,
  val tradesCount: Int,
  val assessmentsCount: Int,
  val rulesCount: Int,
)

data class BackupRestoreOutcome(
  val restoredAttachmentsCount: Int,
  val skippedAttachmentsCount: Int,
)

class TradePauseRepository(
  private val context: Context,
  private val db: TradePauseDatabase,
  val prefsRepo: UserPreferencesRepository,
  val contentRepo: ContentRepository,
  val backupManager: BackupManager,
  val reminderScheduler: ReminderScheduler? = null,
) {
  private val profileDao = db.profileAndLegalDao()
  private val ruleDao = db.tradingRuleDao()
  private val assessmentDao = db.assessmentDao()
  private val tradeDao = db.tradeDao()
  private val cooldownActivityDao = db.cooldownAndActivityDao()
  private val learningDao = db.learningDao()
  private val dailyEquityDao = db.dailyEquityDao()

  val preferencesFlow: Flow<AppPreferencesState> = prefsRepo.preferencesFlow
  val profileFlow: Flow<LocalUserProfileEntity?> = profileDao.observeProfile()
  val legalAcceptancesFlow: Flow<List<LegalAcceptanceEntity>> = profileDao.observeLegalAcceptances()
  val rulesFlow: Flow<List<TradingRuleEntity>> = ruleDao.observeAllRules()
  val assessmentsFlow: Flow<List<BehavioralAssessmentEntity>> = assessmentDao.observeAssessments()
  val activeAssessmentFlow: Flow<BehavioralAssessmentEntity?> = assessmentDao.observeActiveAssessment()
  val allAnswersFlow: Flow<List<AssessmentAnswerEntity>> = assessmentDao.observeAllAnswers()
  val allIndicatorsFlow: Flow<List<BehavioralIndicatorEntity>> = assessmentDao.observeAllIndicators()
  val tradesFlow: Flow<List<TradeEntity>> = tradeDao.observeAllTrades()
  val plansFlow: Flow<List<TradePlanEntity>> = tradeDao.observeAllPlans()
  val attachmentsFlow: Flow<List<TradeAttachmentEntity>> = tradeDao.observeAllAttachments()
  val cooldownsFlow: Flow<List<CooldownRecordEntity>> = cooldownActivityDao.observeAllCooldowns()
  val activeCooldownFlow: Flow<CooldownRecordEntity?> = cooldownActivityDao.observeActiveCooldown()
  val activitiesFlow: Flow<List<ActivityRecordEntity>> = cooldownActivityDao.observeRecentActivities()
  val learningProgressFlow: Flow<List<LearningProgressEntity>> = learningDao.observeAllProgress()
  val bookmarksFlow: Flow<List<BookmarkEntity>> = learningDao.observeBookmarks()
  val checklistRunsFlow: Flow<List<ChecklistRunEntity>> = learningDao.observeAllChecklistRuns()
  val dailyEquitySnapshotsFlow: Flow<List<DailyEquitySnapshotEntity>> = dailyEquityDao.observeAllSnapshots()

  private val checklistAnswerMoshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val checklistAnswerListType =
    Types.newParameterizedType(List::class.java, ChecklistRunItemAnswer::class.java)
  private val checklistAnswerAdapter =
    checklistAnswerMoshi.adapter<List<ChecklistRunItemAnswer>>(checklistAnswerListType)

  fun observeChecklistRuns(checklistId: String): Flow<List<ChecklistRunEntity>> =
    learningDao.observeChecklistRunsForChecklist(checklistId)

  fun observeDailyEquitySnapshot(tradingDate: String): Flow<DailyEquitySnapshotEntity?> =
    dailyEquityDao.observeSnapshotForDate(tradingDate)

  fun observeTrade(tradeId: String): Flow<TradeEntity?> = tradeDao.observeTrade(tradeId)
  fun observePlanForTrade(tradeId: String): Flow<TradePlanEntity?> = tradeDao.observePlanForTrade(tradeId)
  fun observeAttachmentsForTrade(tradeId: String): Flow<List<TradeAttachmentEntity>> =
    tradeDao.observeAttachmentsForTrade(tradeId)

  suspend fun completeOnboardingAndSeedDefaults(
    market: String,
    experience: String,
    style: String,
    baseCurrency: String,
    defaultBalance: Double?,
    defaultRiskPercent: Double,
    dailyMaxLossPercent: Double,
    maxDailyTrades: Int,
    dailyReflectionReminder: Boolean,
    weeklyReviewReminder: Boolean,
    learningReminder: Boolean,
    disciplineReminder: Boolean,
  ) {
    val now = System.currentTimeMillis()
    prefsRepo.completeOnboarding(
      market = market,
      experience = experience,
      style = style,
      baseCurrency = baseCurrency,
      defaultBalance = defaultBalance,
      defaultRiskPercent = defaultRiskPercent,
      dailyMaxLossPercent = dailyMaxLossPercent,
      maxDailyTrades = maxDailyTrades,
      dailyReflectionReminder = dailyReflectionReminder,
      weeklyReviewReminder = weeklyReviewReminder,
      learningReminder = learningReminder,
      disciplineReminder = disciplineReminder,
    )

    db.withTransaction {
      profileDao.upsertProfile(
        LocalUserProfileEntity(
          id = "local_primary",
          experienceLevel = experience,
          preferredMarkets = market,
          tradingStyle = style,
          baseCurrency = baseCurrency,
          createdAt = now,
          updatedAt = now,
        )
      )
      profileDao.upsertLegalAcceptances(
        listOf(
          LegalAcceptanceEntity("TERMS", "1.0", true, now),
          LegalAcceptanceEntity("PRIVACY", "1.0", true, now),
          LegalAcceptanceEntity("DISCLAIMER", "1.0", true, now),
        )
      )

      if (ruleDao.getAllRulesOnce().isEmpty()) {
        val defaultRules =
          listOf(
            TradingRuleEntity(
              id = "rule_max_risk",
              name = "سقف ریسک در هر معامله",
              description = "حداکثر درصد مجاز سرمایه که در یک معامله در معرض ریسک قرار می‌گیرد.",
              ruleType = "MAX_RISK_PCT",
              ruleValue = defaultRiskPercent,
              enabled = true,
              priority = 1,
              version = 1,
              createdAt = now,
              updatedAt = now,
            ),
            TradingRuleEntity(
              id = "rule_stop_loss",
              name = "الزام به تعیین حد ضرر",
              description = "هیچ معامله‌ای بدون تعیین دقیق حد ضرر پیش از ورود مجاز نیست.",
              ruleType = "REQUIRE_STOP_LOSS",
              ruleValue = null,
              enabled = true,
              priority = 2,
              version = 1,
              createdAt = now,
              updatedAt = now,
            ),
            TradingRuleEntity(
              id = "rule_daily_max_loss",
              name = "سقف زیان روزانه",
              description = "در صورت رسیدن زیان روزانه به این درصد، معامله جدید تا روز بعد متوقف شود.",
              ruleType = "MAX_DAILY_LOSS_PCT",
              ruleValue = dailyMaxLossPercent,
              enabled = true,
              priority = 3,
              version = 1,
              createdAt = now,
              updatedAt = now,
            ),
            TradingRuleEntity(
              id = "rule_daily_max_trades",
              name = "حداکثر تعداد معاملات روزانه",
              description = "برای جلوگیری از بیش‌معامله‌گری و خستگی تصمیم.",
              ruleType = "MAX_DAILY_TRADES",
              ruleValue = maxDailyTrades.toDouble(),
              enabled = true,
              priority = 4,
              version = 1,
              createdAt = now,
              updatedAt = now,
            ),
            TradingRuleEntity(
              id = "rule_min_rr",
              name = "حداقل نسبت ریسک به ریوارد",
              description = "معامله باید حداقل نسبت پاداش به ریسک قابل‌قبول داشته باشد.",
              ruleType = "MIN_RR",
              ruleValue = 1.5,
              enabled = true,
              priority = 5,
              version = 1,
              createdAt = now,
              updatedAt = now,
            ),
            TradingRuleEntity(
              id = "rule_consecutive_losses",
              name = "توقف پس از ضررهای پیاپی",
              description = "پس از ۲ ضرر پیاپی، وارد دوره مکث و بازبینی شوید.",
              ruleType = "MAX_CONSECUTIVE_LOSSES",
              ruleValue = 2.0,
              enabled = true,
              priority = 6,
              version = 1,
              createdAt = now,
              updatedAt = now,
            ),
          )
        ruleDao.insertAll(defaultRules)
      }

      cooldownActivityDao.insertActivity(
        ActivityRecordEntity(
          id = UUID.randomUUID().toString(),
          activityType = "ONBOARDING",
          relatedEntityId = "local_primary",
          titleFa = "راه‌اندازی اولیه پروفایل آفلاین",
          metadata = "قوانین پایه معامله‌گر شخصی تنظیم شد.",
          timestamp = now,
        )
      )
    }

    reminderScheduler?.syncReminders(prefsRepo.getCurrent())
  }

  suspend fun logActivity(type: String, entityId: String, titleFa: String, metadata: String = "") {
    cooldownActivityDao.insertActivity(
      ActivityRecordEntity(
        id = UUID.randomUUID().toString(),
        activityType = type,
        relatedEntityId = entityId,
        titleFa = titleFa,
        metadata = metadata,
        timestamp = System.currentTimeMillis(),
      )
    )
  }

  suspend fun upsertRule(rule: TradingRuleEntity, isEdit: Boolean) {
    val updated =
      if (isEdit) {
        rule.copy(version = rule.version + 1, updatedAt = System.currentTimeMillis())
      } else {
        rule
      }
    ruleDao.upsertRule(updated)
    logActivity(
      type = "RULE_UPDATED",
      entityId = updated.id,
      titleFa = if (isEdit) "به‌روزرسانی قانون: ${updated.name}" else "افزودن قانون: ${updated.name}",
      metadata = "نسخه ${updated.version}",
    )
  }

  suspend fun deleteRule(ruleId: String, ruleName: String) {
    ruleDao.deleteRule(ruleId)
    logActivity("RULE_DELETED", ruleId, "حذف قانون شخصی: $ruleName")
  }

  suspend fun saveAssessmentSession(assessment: BehavioralAssessmentEntity) {
    assessmentDao.upsertAssessment(assessment)
  }

  suspend fun saveAssessmentAnswer(answer: AssessmentAnswerEntity) {
    assessmentDao.upsertAnswer(answer)
  }

  suspend fun completeAssessment(
    assessment: BehavioralAssessmentEntity,
    indicators: List<BehavioralIndicatorEntity>,
  ) {
    db.withTransaction {
      assessmentDao.upsertAssessment(assessment)
      if (indicators.isNotEmpty()) {
        assessmentDao.insertIndicators(indicators)
      }
      cooldownActivityDao.insertActivity(
        ActivityRecordEntity(
          id = UUID.randomUUID().toString(),
          activityType = "ASSESSMENT_COMPLETED",
          relatedEntityId = assessment.id,
          titleFa = "تکمیل ارزیابی رفتاری",
          metadata = "امتیاز انضباط: ${assessment.totalScore?.toInt() ?: 0}٪",
          timestamp = assessment.completedAt ?: System.currentTimeMillis(),
        )
      )
    }
  }

  suspend fun saveTradeWithOptionalPlan(
    trade: TradeEntity,
    plan: TradePlanEntity? = null,
    isNew: Boolean = true,
  ) {
    db.withTransaction {
      tradeDao.upsertTrade(trade)
      if (plan != null) {
        tradeDao.upsertPlan(plan.copy(tradeId = trade.id))
      }
      cooldownActivityDao.insertActivity(
        ActivityRecordEntity(
          id = UUID.randomUUID().toString(),
          activityType = if (isNew) "TRADE_CREATED" else "TRADE_UPDATED",
          relatedEntityId = trade.id,
          titleFa =
            when {
              trade.isDraft -> "ذخیره پیش‌نویس معامله ${trade.symbol}"
              isNew -> "ثبت معامله ${trade.symbol}"
              else -> "ویرایش معامله ${trade.symbol}"
            },
          metadata = trade.resolvedRuleAdherenceStatus().labelFa,
          timestamp = System.currentTimeMillis(),
        )
      )
    }
  }

  suspend fun saveStandaloneTradePlan(plan: TradePlanEntity) {
    db.withTransaction {
      tradeDao.upsertPlan(plan)
      cooldownActivityDao.insertActivity(
        ActivityRecordEntity(
          id = UUID.randomUUID().toString(),
          activityType = "TRADE_GUARD_CHECK",
          relatedEntityId = plan.id,
          titleFa = "ارزیابی محافظ معامله: ${plan.symbol}",
          metadata = plan.readinessResult,
          timestamp = plan.createdAt,
        )
      )
    }
  }

  suspend fun confirmDailyStartingEquity(
    tradingDate: String,
    startingEquity: Double,
    baseCurrency: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): DailyEquitySnapshotEntity {
    require(startingEquity.isFinite() && startingEquity > 0.0) {
      "Starting equity must be finite and positive."
    }
    val existing = dailyEquityDao.getSnapshotForDateOnce(tradingDate)
    val snapshot =
      DailyEquitySnapshotEntity(
        tradingDate = tradingDate,
        startingEquity = startingEquity,
        baseCurrency = baseCurrency,
        isConfirmed = true,
        createdAt = existing?.createdAt ?: nowMillis,
        updatedAt = nowMillis,
      )
    dailyEquityDao.upsertSnapshot(snapshot)
    logActivity(
      type = "DAILY_EQUITY_CONFIRMED",
      entityId = tradingDate,
      titleFa = "تأیید سرمایه شروع روز ($tradingDate)",
      metadata = "$startingEquity $baseCurrency",
    )
    return snapshot
  }

  suspend fun getDailyStartingEquitySnapshot(tradingDate: String): DailyEquitySnapshotEntity? =
    dailyEquityDao.getSnapshotForDateOnce(tradingDate)

  suspend fun deleteTrade(tradeId: String, symbol: String) {
    val attachments = tradeDao.getAllAttachmentsOnce().filter { it.tradeId == tradeId }
    withContext(Dispatchers.IO) {
      attachments.forEach { att ->
        runCatching { File(att.localUri).delete() }
      }
    }
    tradeDao.deleteTrade(tradeId)
    logActivity("TRADE_DELETED", tradeId, "حذف معامله $symbol")
  }

  suspend fun attachImageFromUri(tradeId: String, sourceUri: Uri): TradeAttachmentEntity? =
    withContext(Dispatchers.IO) {
      runCatching {
        val dir = File(context.filesDir, "trade_charts").apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val fileName = "chart_${System.currentTimeMillis()}.jpg"
        val destFile = File(dir, "${id}_$fileName")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          destFile.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext null
        val entity =
          TradeAttachmentEntity(
            id = id,
            tradeId = tradeId,
            localUri = destFile.absolutePath,
            fileName = fileName,
            createdAt = System.currentTimeMillis(),
          )
        tradeDao.upsertAttachment(entity)
        entity
      }.getOrNull()
    }

  suspend fun removeAttachment(attachment: TradeAttachmentEntity) {
    withContext(Dispatchers.IO) { runCatching { File(attachment.localUri).delete() } }
    tradeDao.deleteAttachment(attachment.id)
  }

  suspend fun upsertCooldown(record: CooldownRecordEntity, activityTitle: String? = null) {
    cooldownActivityDao.upsertCooldown(record)
    if (activityTitle != null) {
      logActivity("COOLDOWN", record.id, activityTitle, record.trigger)
    }
  }

  suspend fun recordConceptViewed(conceptId: String, completed: Boolean = false) {
    val now = System.currentTimeMillis()
    val existing = learningDao.getAllProgressOnce().firstOrNull { it.id == "CONCEPT:$conceptId" }
    val updated =
      LearningProgressEntity(
        id = "CONCEPT:$conceptId",
        contentId = conceptId,
        contentType = "CONCEPT",
        progress = if (completed || existing?.completed == true) 100 else 50,
        completed = completed || (existing?.completed == true),
        exerciseCompleted = existing?.exerciseCompleted ?: false,
        selectedOptionId = existing?.selectedOptionId,
        reflectionNote = existing?.reflectionNote ?: "",
        lastViewedAt = now,
      )
    learningDao.upsertProgress(updated)
    prefsRepo.setLastViewedConcept(conceptId)
  }

  suspend fun recordScenarioAttempt(
    scenarioId: String,
    selectedOptionId: String,
    reflectionNote: String,
  ) {
    val now = System.currentTimeMillis()
    learningDao.upsertProgress(
      LearningProgressEntity(
        id = "SCENARIO:$scenarioId",
        contentId = scenarioId,
        contentType = "SCENARIO",
        progress = 100,
        completed = true,
        exerciseCompleted = true,
        selectedOptionId = selectedOptionId,
        reflectionNote = reflectionNote,
        lastViewedAt = now,
      )
    )
    prefsRepo.setLastViewedScenario(scenarioId)
    logActivity("LEARNING_COMPLETED", scenarioId, "تکمیل سناریوی آزمایشگاه تصمیم")
  }

  private val decisionLabSessionAdapter by lazy {
    checklistAnswerMoshi.adapter(DecisionLabSessionState::class.java)
  }

  suspend fun saveDecisionLabSession(session: DecisionLabSessionState?) {
    val json = session?.let { decisionLabSessionAdapter.toJson(it) }
    prefsRepo.setActiveDecisionLabSessionJson(json)
  }

  fun parseDecisionLabSession(json: String?): DecisionLabSessionState? {
    if (json.isNullOrBlank()) return null
    return runCatching { decisionLabSessionAdapter.fromJson(json) }.getOrNull()
  }

  suspend fun toggleBookmark(contentId: String, contentType: String) {
    val id = "$contentType:$contentId"
    val existing = learningDao.getAllBookmarksOnce().any { it.id == id }
    if (existing) {
      learningDao.deleteBookmark(id)
    } else {
      learningDao.upsertBookmark(
        BookmarkEntity(
          id = id,
          contentId = contentId,
          contentType = contentType,
          createdAt = System.currentTimeMillis(),
        )
      )
    }
  }

  suspend fun saveLessonStatus(
    lessonId: String,
    status: LessonProgressStatus,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    val existing = learningDao.getAllProgressOnce().firstOrNull { it.id == "LESSON:$lessonId" }
    val progressVal =
      when (status) {
        LessonProgressStatus.NOT_STARTED -> 0
        LessonProgressStatus.IN_PROGRESS -> 50
        LessonProgressStatus.COMPLETED -> 100
      }
    learningDao.upsertProgress(
      LearningProgressEntity(
        id = "LESSON:$lessonId",
        contentId = lessonId,
        contentType = "LESSON",
        progress = progressVal,
        completed = status == LessonProgressStatus.COMPLETED,
        exerciseCompleted = existing?.exerciseCompleted ?: false,
        selectedOptionId = status.name,
        reflectionNote = existing?.reflectionNote ?: "",
        lastViewedAt = nowMillis,
      )
    )
    if (status == LessonProgressStatus.COMPLETED) {
      logActivity("LEARNING_COMPLETED", lessonId, "تکمیل درس آکادمی $lessonId")
    }
  }

  suspend fun saveCaseStudyReflection(
    caseId: String,
    reflectionNote: String,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    val trimmed = reflectionNote.trim()
    learningDao.upsertProgress(
      LearningProgressEntity(
        id = "CASE_STUDY:$caseId",
        contentId = caseId,
        contentType = "CASE_STUDY",
        progress = if (trimmed.isNotEmpty()) 100 else 50,
        completed = trimmed.isNotEmpty(),
        exerciseCompleted = trimmed.isNotEmpty(),
        selectedOptionId = null,
        reflectionNote = reflectionNote,
        lastViewedAt = nowMillis,
      )
    )
    if (trimmed.isNotEmpty()) {
      logActivity("CASE_STUDY_REFLECTION", caseId, "ثبت بازاندیشی پرونده فرضی $caseId")
    }
  }

  suspend fun saveDailyExerciseProgress(
    exerciseId: String,
    completed: Boolean,
    reflectionNote: String,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    learningDao.upsertProgress(
      LearningProgressEntity(
        id = "DAILY_EXERCISE:$exerciseId",
        contentId = exerciseId,
        contentType = "DAILY_EXERCISE",
        progress = if (completed) 100 else 50,
        completed = completed,
        exerciseCompleted = completed,
        selectedOptionId = if (completed) "COMPLETED" else "STARTED",
        reflectionNote = reflectionNote,
        lastViewedAt = nowMillis,
      )
    )
    if (completed) {
      logActivity("DAILY_EXERCISE_COMPLETED", exerciseId, "تکمیل تمرین روزانه $exerciseId")
    }
  }

  suspend fun saveChecklistRun(
    checklist: ChecklistSpec,
    itemStates: Map<String, ChecklistItemState>,
    notes: String = "",
    nowMillis: Long = System.currentTimeMillis(),
  ): ChecklistRunEntity {
    val answers =
      checklist.items.map { item ->
        val state = itemStates[item.itemId] ?: ChecklistItemState.NOT_DONE
        ChecklistRunItemAnswer(itemId = item.itemId, state = state.name)
      }
    val doneCount = answers.count { it.state == ChecklistItemState.DONE.name }
    val notDoneCount = answers.count { it.state == ChecklistItemState.NOT_DONE.name }
    val naCount = answers.count { it.state == ChecklistItemState.NOT_APPLICABLE.name }

    val run =
      ChecklistRunEntity(
        id = UUID.randomUUID().toString(),
        checklistId = checklist.checklistId,
        checklistTitleFa = checklist.titleFa,
        stageFa = checklist.stageFa,
        itemStatesJson = checklistAnswerAdapter.toJson(answers),
        doneCount = doneCount,
        notDoneCount = notDoneCount,
        notApplicableCount = naCount,
        totalItems = checklist.items.size,
        notes = notes.trim(),
        completedAt = nowMillis,
      )
    learningDao.insertChecklistRun(run)
    logActivity(
      type = "CHECKLIST_RUN_SAVED",
      entityId = checklist.checklistId,
      titleFa = "ثبت اجرای چک‌لیست: ${checklist.titleFa}",
      metadata = "انجام‌شده: $doneCount، انجام‌نشده: $notDoneCount، N/A: $naCount",
    )
    return run
  }

  fun parseChecklistRunAnswers(run: ChecklistRunEntity): List<ChecklistRunItemAnswer> {
    return runCatching { checklistAnswerAdapter.fromJson(run.itemStatesJson) }.getOrNull().orEmpty()
  }

  suspend fun createBackupJsonString(appVersion: String): String =
    withContext(Dispatchers.IO) {
      backupManager.serializeBackup(
        appVersion = appVersion,
        contentVersion = contentRepo.getContentVersion(),
        prefs = prefsRepo.getCurrent(),
        profile = profileDao.getProfileOnce(),
        legal = profileDao.getLegalAcceptancesOnce(),
        rules = ruleDao.getAllRulesOnce(),
        assessments = assessmentDao.getAllAssessmentsOnce(),
        answers = assessmentDao.getAllAnswersOnce(),
        indicators = assessmentDao.getAllIndicatorsOnce(),
        trades = tradeDao.getAllTradesOnce(),
        plans = tradeDao.getAllPlansOnce(),
        attachments = tradeDao.getAllAttachmentsOnce(),
        cooldowns = cooldownActivityDao.getAllCooldownsOnce(),
        learningProgress = learningDao.getAllProgressOnce(),
        bookmarks = learningDao.getAllBookmarksOnce(),
        activities = cooldownActivityDao.getAllActivitiesOnce(),
        dailyEquitySnapshots = dailyEquityDao.getAllSnapshotsOnce(),
        checklistRuns = learningDao.getAllChecklistRunsOnce(),
      )
    }

  suspend fun restoreFromPayload(payload: BackupPayload): BackupRestoreOutcome =
    withContext(Dispatchers.IO) {
      val tradeChartsDir = File(context.filesDir, "trade_charts")
      val stagingDir = File(context.filesDir, "trade_charts_staging_${UUID.randomUUID()}")
      val priorBackupDir = File(context.filesDir, "trade_charts_backup_${UUID.randomUUID()}")

      val validTrades =
        payload.trades
          .filter { it.id.isNotBlank() && it.symbol.isNotBlank() }
          .map { t ->
            val slStatus =
              if (t.stopLoss != null && t.stopLoss.isFinite() && t.stopLoss > 0.0 &&
                t.stopLossStatus == StopLossStatus.UNKNOWN.name
              ) {
                StopLossStatus.STOP_LOSS_DEFINED.name
              } else {
                t.stopLossStatus
              }
            val adherenceStatus =
              if (payload.backupSchemaVersion <= 2) {
                when {
                  !t.ruleAdherence -> RuleAdherenceStatus.VIOLATED
                  !t.isDraft && t.ruleAdherence -> RuleAdherenceStatus.ADHERED
                  else -> RuleAdherenceStatus.UNKNOWN
                }
              } else {
                runCatching { RuleAdherenceStatus.valueOf(t.ruleAdherenceStatus) }
                  .getOrDefault(
                    when {
                      !t.ruleAdherence -> RuleAdherenceStatus.VIOLATED
                      !t.isDraft && t.ruleAdherence -> RuleAdherenceStatus.ADHERED
                      else -> RuleAdherenceStatus.UNKNOWN
                    }
                  )
              }
            t.copy(
              stopLossStatus = slStatus,
              ruleAdherenceStatus = adherenceStatus.name,
              ruleAdherence = adherenceStatus == RuleAdherenceStatus.ADHERED,
            )
          }
      val validTradeIds = validTrades.map { it.id }.toSet()

      stagingDir.mkdirs()
      var skippedAttachments = 0
      val restoredAttachments = mutableListOf<TradeAttachmentEntity>()

      try {
        for (dto in payload.attachments) {
          val att = dto.attachment
          if (att.tradeId !in validTradeIds) {
            continue
          }
          val stagedFile =
            backupManager.restoreAttachmentImageFileToDir(
              targetDir = stagingDir,
              attachmentId = att.id,
              fileName = att.fileName,
              base64Data = dto.imageBase64,
            )
          if (stagedFile != null && stagedFile.exists() && stagedFile.length() > 0L) {
            val finalPath = File(tradeChartsDir, stagedFile.name).absolutePath
            restoredAttachments.add(att.copy(localUri = finalPath))
          } else {
            skippedAttachments++
          }
        }

        db.withTransaction {
          db.clearAllTables()
          payload.profile?.let { profileDao.upsertProfile(it) }
          if (payload.legalAcceptances.isNotEmpty()) {
            profileDao.upsertLegalAcceptances(payload.legalAcceptances)
          }
          if (payload.tradingRules.isNotEmpty()) {
            ruleDao.insertAll(payload.tradingRules)
          }
          if (payload.assessments.isNotEmpty()) {
            assessmentDao.insertAssessments(payload.assessments)
          }
          if (payload.assessmentAnswers.isNotEmpty()) {
            assessmentDao.insertAnswers(payload.assessmentAnswers)
          }
          if (payload.behavioralIndicators.isNotEmpty()) {
            assessmentDao.insertIndicators(payload.behavioralIndicators)
          }
          if (validTrades.isNotEmpty()) {
            tradeDao.insertTrades(validTrades)
          }
          val validPlans =
            payload.tradePlans.filter { it.tradeId == null || it.tradeId in validTradeIds }
          if (validPlans.isNotEmpty()) {
            tradeDao.insertPlans(validPlans)
          }
          if (restoredAttachments.isNotEmpty()) {
            tradeDao.insertAttachments(restoredAttachments)
          }
          if (payload.cooldowns.isNotEmpty()) {
            cooldownActivityDao.insertCooldowns(payload.cooldowns)
          }
          if (payload.learningProgress.isNotEmpty()) {
            learningDao.insertAllProgress(payload.learningProgress)
          }
          if (payload.bookmarks.isNotEmpty()) {
            learningDao.insertBookmarks(payload.bookmarks)
          }
          if (payload.activities.isNotEmpty()) {
            cooldownActivityDao.insertActivities(payload.activities)
          }
          val validSnapshots =
            payload.dailyEquitySnapshots.filter {
              it.tradingDate.isNotBlank() && it.startingEquity.isFinite() && it.startingEquity > 0.0
            }
          if (validSnapshots.isNotEmpty()) {
            dailyEquityDao.insertAll(validSnapshots)
          }
          val validChecklistRuns =
            payload.checklistRuns.filter { it.id.isNotBlank() && it.checklistId.isNotBlank() }
          if (validChecklistRuns.isNotEmpty()) {
            learningDao.insertAllChecklistRuns(validChecklistRuns)
          }
        }

        // DB transaction committed successfully -> atomically swap attachment directories
        if (tradeChartsDir.exists()) {
          if (!tradeChartsDir.renameTo(priorBackupDir)) {
            tradeChartsDir.copyRecursively(priorBackupDir, overwrite = true)
            tradeChartsDir.deleteRecursively()
          }
        }
        if (!stagingDir.renameTo(tradeChartsDir)) {
          tradeChartsDir.mkdirs()
          stagingDir.listFiles()?.forEach { f ->
            f.copyTo(File(tradeChartsDir, f.name), overwrite = true)
          }
          stagingDir.deleteRecursively()
        }
        priorBackupDir.deleteRecursively()
      } catch (t: Throwable) {
        stagingDir.deleteRecursively()
        if (!tradeChartsDir.exists() && priorBackupDir.exists()) {
          priorBackupDir.renameTo(tradeChartsDir)
        }
        throw t
      }

      val restoredPrefs = backupManager.dtoToPreferencesState(payload.preferences)
      prefsRepo.restoreFromState(restoredPrefs)
      reminderScheduler?.syncReminders(restoredPrefs)
      logActivity("BACKUP_RESTORED", "backup", "بازیابی اطلاعات از فایل پشتیبان")
      BackupRestoreOutcome(
        restoredAttachmentsCount = restoredAttachments.size,
        skippedAttachmentsCount = skippedAttachments,
      )
    }

  suspend fun resetAllUserData() =
    withContext(Dispatchers.IO) {
      reminderScheduler?.cancelAllReminders()
      File(context.filesDir, "trade_charts").deleteRecursively()
      db.clearAllTables()
      prefsRepo.clearAll()
    }

  suspend fun getStorageUsageStats(): StorageUsageStats =
    withContext(Dispatchers.IO) {
      val dbFile = context.getDatabasePath("tradepause.db")
      val dbBytes = if (dbFile.exists()) dbFile.length() else 0L
      val chartsDir = File(context.filesDir, "trade_charts")
      val chartFiles = chartsDir.listFiles()?.toList().orEmpty()
      val chartBytes = chartFiles.sumOf { it.length() }
      StorageUsageStats(
        databaseBytes = dbBytes,
        attachmentsBytes = chartBytes,
        attachmentCount = chartFiles.size,
        tradesCount = tradeDao.getAllTradesOnce().size,
        assessmentsCount = assessmentDao.getAllAssessmentsOnce().size,
        rulesCount = ruleDao.getAllRulesOnce().size,
      )
    }
}
