package com.example.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(tableName = "local_user_profile")
data class LocalUserProfileEntity(
  @PrimaryKey val id: String = "local_primary",
  val experienceLevel: String,
  val preferredMarkets: String,
  val tradingStyle: String,
  val baseCurrency: String,
  val createdAt: Long,
  val updatedAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "legal_acceptance")
data class LegalAcceptanceEntity(
  @PrimaryKey val documentType: String, // TERMS, PRIVACY, DISCLAIMER
  val documentVersion: String,
  val accepted: Boolean,
  val acceptedAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "trading_rules",
  indices = [Index("enabled"), Index("priority"), Index("ruleType")],
)
data class TradingRuleEntity(
  @PrimaryKey val id: String,
  val name: String,
  val description: String,
  val ruleType: String, // MAX_RISK_PCT, MAX_DAILY_LOSS_PCT, MAX_DAILY_TRADES, MIN_RR, MAX_CONSECUTIVE_LOSSES, REQUIRE_STOP_LOSS, REQUIRE_PRE_TRADE, PROHIBITED_PERIOD, COOLDOWN_CONDITION, CUSTOM
  val ruleValue: Double?,
  val ruleTextValue: String = "",
  val enabled: Boolean = true,
  val priority: Int = 1,
  val version: Int = 1,
  val createdAt: Long,
  val updatedAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "behavioral_assessments",
  indices = [Index("status"), Index("startedAt")],
)
data class BehavioralAssessmentEntity(
  @PrimaryKey val id: String,
  val assessmentType: String, // SHORT, STANDARD, COMPREHENSIVE, PERIODIC, TOPIC_SPECIFIC
  val topicConceptId: String? = null,
  val targetQuestionIdsJson: String, // JSON list of ordered question IDs for session resume
  val startedAt: Long,
  val completedAt: Long? = null,
  val status: String, // IN_PROGRESS, COMPLETED
  val totalScore: Double? = null, // 0..100 discipline-inverted or risk signal percent
  val riskSignalPercent: Double? = null,
  val contentVersion: String,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "assessment_answers",
  foreignKeys = [
    ForeignKey(
      entity = BehavioralAssessmentEntity::class,
      parentColumns = ["id"],
      childColumns = ["assessmentId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("assessmentId"), Index("questionId"), Index("conceptId")],
)
data class AssessmentAnswerEntity(
  @PrimaryKey val id: String,
  val assessmentId: String,
  val questionId: String,
  val conceptId: String,
  val selectedOptionLabel: String,
  val answerValue: Int, // 0..4
  val answeredAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "behavioral_indicators",
  foreignKeys = [
    ForeignKey(
      entity = BehavioralAssessmentEntity::class,
      parentColumns = ["id"],
      childColumns = ["assessmentId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("assessmentId"), Index("conceptId")],
)
data class BehavioralIndicatorEntity(
  @PrimaryKey val id: String,
  val assessmentId: String,
  val conceptId: String,
  val score: Double, // 0..100 normalized percent
  val evidenceCount: Int,
  val bandLabel: String,
  val createdAt: Long,
)

enum class StopLossStatus(val labelFa: String) {
  STOP_LOSS_DEFINED("حد ضرر تعیین شده"),
  NO_STOP_LOSS("بدون حد ضرر وارد شدم"),
  UNKNOWN("نامشخص / ثبت‌نشده"),
}

enum class RuleAdherenceStatus(val labelFa: String) {
  ADHERED("منطبق با قوانین"),
  VIOLATED("نقض قانون"),
  UNKNOWN("نامشخص / ثبت‌نشده"),
}

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "trades",
  indices = [Index("entryDate"), Index("market"), Index("isDraft"), Index("emotionalState")],
)
data class TradeEntity(
  @PrimaryKey val id: String,
  val market: String,
  val asset: String,
  val symbol: String,
  val direction: String, // LONG, SHORT
  val strategy: String,
  val entryPrice: Double?,
  val exitPrice: Double?,
  val stopLoss: Double?,
  val takeProfit: Double?,
  val positionSize: Double?,
  val leverage: Double = 1.0,
  val fees: Double = 0.0,
  val netResult: Double?,
  val balanceBefore: Double? = null,
  val balanceAfter: Double? = null,
  val riskPercentage: Double?,
  val entryDate: Long,
  val exitDate: Long? = null,
  val emotionalState: String,
  val entryRationale: String,
  val exitRationale: String = "",
  val mistakes: String = "",
  val lessons: String = "",
  val ruleAdherence: Boolean = false,
  val ruleAdherenceStatus: String = RuleAdherenceStatus.UNKNOWN.name,
  val violatedRulesSummary: String = "",
  val stopLossStatus: String = StopLossStatus.UNKNOWN.name,
  val baseCurrency: String = "",
  val isDraft: Boolean = false,
  val createdAt: Long,
  val updatedAt: Long,
) {
  fun resolvedRuleAdherenceStatus(): RuleAdherenceStatus =
    runCatching { RuleAdherenceStatus.valueOf(ruleAdherenceStatus) }
      .getOrDefault(RuleAdherenceStatus.UNKNOWN)
}

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "trade_plans",
  foreignKeys = [
    ForeignKey(
      entity = TradeEntity::class,
      parentColumns = ["id"],
      childColumns = ["tradeId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("tradeId")],
)
data class TradePlanEntity(
  @PrimaryKey val id: String,
  val tradeId: String?,
  val symbol: String,
  val market: String,
  val direction: String,
  val originalHypothesis: String,
  val whySucceed: String,
  val whyFail: String,
  val opposingEvidence: String,
  val invalidationCriteria: String,
  val worstPlausibleOutcome: String,
  val plannedEntryPrice: Double?,
  val plannedStopLoss: Double?,
  val plannedTargetPrice: Double?,
  val plannedRisk: Double?,
  val plannedPositionSize: Double?,
  val strategy: String,
  val expectedDuration: String,
  val behavioralCondition: String,
  val readinessResult: String, // آمادگی مناسب, نیازمند بررسی بیشتر, هشدار رفتاری, مغایرت با قوانین شخصی
  val readinessReasons: String,
  val checklistAnswersJson: String,
  val ruleSnapshotJson: String, // Immutable snapshot of active rule versions at decision time
  val createdAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "trade_attachments",
  foreignKeys = [
    ForeignKey(
      entity = TradeEntity::class,
      parentColumns = ["id"],
      childColumns = ["tradeId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("tradeId")],
)
data class TradeAttachmentEntity(
  @PrimaryKey val id: String,
  val tradeId: String,
  val localUri: String,
  val fileName: String,
  val createdAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "cooldown_records",
  indices = [Index("status"), Index("startedAt")],
)
data class CooldownRecordEntity(
  @PrimaryKey val id: String,
  val startedAt: Long,
  val targetEndAt: Long,
  val endedAt: Long? = null,
  val durationMinutes: Int,
  val trigger: String,
  val whatHappened: String = "",
  val triggerReaction: String = "",
  val ruleViolated: String = "",
  val improvementPlan: String = "",
  val status: String, // ACTIVE, COMPLETED, CANCELLED
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "learning_progress",
  indices = [Index("contentType"), Index("lastViewedAt")],
)
data class LearningProgressEntity(
  @PrimaryKey val id: String, // e.g., "CONCEPT:TP-C001" or "SCENARIO:TP-S001"
  val contentId: String,
  val contentType: String, // CONCEPT, SCENARIO
  val progress: Int, // 0..100
  val completed: Boolean,
  val exerciseCompleted: Boolean = false,
  val selectedOptionId: String? = null,
  val reflectionNote: String = "",
  val lastViewedAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "bookmarks",
  indices = [Index("contentType"), Index("createdAt")],
)
data class BookmarkEntity(
  @PrimaryKey val id: String, // e.g., "CONCEPT:TP-C001"
  val contentId: String,
  val contentType: String,
  val createdAt: Long,
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "activity_records",
  indices = [Index("timestamp"), Index("activityType")],
)
data class ActivityRecordEntity(
  @PrimaryKey val id: String,
  val activityType: String, // ASSESSMENT_COMPLETED, TRADE_CREATED, TRADE_GUARD_CHECK, COOLDOWN_STARTED, COOLDOWN_FINISHED, LEARNING_COMPLETED, RULE_UPDATED, BACKUP_ACTION
  val relatedEntityId: String,
  val titleFa: String,
  val metadata: String,
  val timestamp: Long,
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "daily_equity_snapshots")
data class DailyEquitySnapshotEntity(
  @PrimaryKey val tradingDate: String, // YYYY-MM-DD local calendar date
  val startingEquity: Double,
  val baseCurrency: String,
  val isConfirmed: Boolean = true,
  val createdAt: Long,
  val updatedAt: Long,
)

enum class ChecklistItemState(val labelFa: String) {
  DONE("انجام شده"),
  NOT_DONE("انجام نشده"),
  NOT_APPLICABLE("نامرتبط (N/A)"),
}

@JsonClass(generateAdapter = true)
data class ChecklistRunItemAnswer(
  val itemId: String,
  val state: String, // ChecklistItemState.name: DONE, NOT_DONE, NOT_APPLICABLE
)

@JsonClass(generateAdapter = true)
@Entity(
  tableName = "checklist_runs",
  indices = [Index("checklistId"), Index("completedAt")],
)
data class ChecklistRunEntity(
  @PrimaryKey val id: String,
  val checklistId: String,
  val checklistTitleFa: String,
  val stageFa: String,
  val itemStatesJson: String,
  val doneCount: Int,
  val notDoneCount: Int,
  val notApplicableCount: Int,
  val totalItems: Int,
  val notes: String = "",
  val completedAt: Long,
)
