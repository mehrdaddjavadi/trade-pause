package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.entities.ActivityRecordEntity
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.BehavioralIndicatorEntity
import com.example.data.entities.BookmarkEntity
import com.example.data.entities.ChecklistRunEntity
import com.example.data.entities.CooldownRecordEntity
import com.example.data.entities.DailyEquitySnapshotEntity
import com.example.data.entities.LearningProgressEntity
import com.example.data.entities.LegalAcceptanceEntity
import com.example.data.entities.LocalUserProfileEntity
import com.example.data.entities.TradeAttachmentEntity
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradePlanEntity
import com.example.data.entities.TradingRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileAndLegalDao {
  @Query("SELECT * FROM local_user_profile LIMIT 1")
  fun observeProfile(): Flow<LocalUserProfileEntity?>

  @Query("SELECT * FROM local_user_profile LIMIT 1")
  suspend fun getProfileOnce(): LocalUserProfileEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfile(profile: LocalUserProfileEntity)

  @Query("SELECT * FROM legal_acceptance ORDER BY acceptedAt DESC")
  fun observeLegalAcceptances(): Flow<List<LegalAcceptanceEntity>>

  @Query("SELECT * FROM legal_acceptance")
  suspend fun getLegalAcceptancesOnce(): List<LegalAcceptanceEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLegalAcceptances(items: List<LegalAcceptanceEntity>)
}

@Dao
interface TradingRuleDao {
  @Query("SELECT * FROM trading_rules ORDER BY priority ASC, createdAt ASC")
  fun observeAllRules(): Flow<List<TradingRuleEntity>>

  @Query("SELECT * FROM trading_rules ORDER BY priority ASC, createdAt ASC")
  suspend fun getAllRulesOnce(): List<TradingRuleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRule(rule: TradingRuleEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(rules: List<TradingRuleEntity>)

  @Query("DELETE FROM trading_rules WHERE id = :ruleId")
  suspend fun deleteRule(ruleId: String)

  @Query("DELETE FROM trading_rules")
  suspend fun clearAll()
}

@Dao
interface AssessmentDao {
  @Query("SELECT * FROM behavioral_assessments ORDER BY startedAt DESC")
  fun observeAssessments(): Flow<List<BehavioralAssessmentEntity>>

  @Query("SELECT * FROM behavioral_assessments ORDER BY startedAt DESC")
  suspend fun getAllAssessmentsOnce(): List<BehavioralAssessmentEntity>

  @Query("SELECT * FROM behavioral_assessments WHERE status = 'IN_PROGRESS' ORDER BY startedAt DESC LIMIT 1")
  fun observeActiveAssessment(): Flow<BehavioralAssessmentEntity?>

  @Query("SELECT * FROM behavioral_assessments WHERE id = :id")
  suspend fun getAssessmentById(id: String): BehavioralAssessmentEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAssessment(item: BehavioralAssessmentEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAssessments(items: List<BehavioralAssessmentEntity>)

  @Query("SELECT * FROM assessment_answers WHERE assessmentId = :assessmentId ORDER BY answeredAt ASC")
  fun observeAnswersForAssessment(assessmentId: String): Flow<List<AssessmentAnswerEntity>>

  @Query("SELECT * FROM assessment_answers ORDER BY answeredAt DESC")
  fun observeAllAnswers(): Flow<List<AssessmentAnswerEntity>>

  @Query("SELECT * FROM assessment_answers")
  suspend fun getAllAnswersOnce(): List<AssessmentAnswerEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAnswer(answer: AssessmentAnswerEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAnswers(answers: List<AssessmentAnswerEntity>)

  @Query("SELECT * FROM behavioral_indicators ORDER BY createdAt DESC")
  fun observeAllIndicators(): Flow<List<BehavioralIndicatorEntity>>

  @Query("SELECT * FROM behavioral_indicators WHERE assessmentId = :assessmentId")
  suspend fun getIndicatorsForAssessment(assessmentId: String): List<BehavioralIndicatorEntity>

  @Query("SELECT * FROM behavioral_indicators")
  suspend fun getAllIndicatorsOnce(): List<BehavioralIndicatorEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertIndicators(indicators: List<BehavioralIndicatorEntity>)
}

@Dao
interface TradeDao {
  @Query("SELECT * FROM trades ORDER BY entryDate DESC")
  fun observeAllTrades(): Flow<List<TradeEntity>>

  @Query("SELECT * FROM trades ORDER BY entryDate DESC")
  suspend fun getAllTradesOnce(): List<TradeEntity>

  @Query("SELECT * FROM trades WHERE id = :tradeId")
  fun observeTrade(tradeId: String): Flow<TradeEntity?>

  @Query("SELECT * FROM trades WHERE id = :tradeId")
  suspend fun getTradeById(tradeId: String): TradeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTrade(trade: TradeEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTrades(trades: List<TradeEntity>)

  @Query("DELETE FROM trades WHERE id = :tradeId")
  suspend fun deleteTrade(tradeId: String)

  @Query("SELECT * FROM trade_plans ORDER BY createdAt DESC")
  fun observeAllPlans(): Flow<List<TradePlanEntity>>

  @Query("SELECT * FROM trade_plans WHERE tradeId = :tradeId LIMIT 1")
  fun observePlanForTrade(tradeId: String): Flow<TradePlanEntity?>

  @Query("SELECT * FROM trade_plans WHERE tradeId = :tradeId LIMIT 1")
  suspend fun getPlanForTradeOnce(tradeId: String): TradePlanEntity?

  @Query("SELECT * FROM trade_plans ORDER BY createdAt DESC")
  suspend fun getAllPlansOnce(): List<TradePlanEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPlan(plan: TradePlanEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlans(plans: List<TradePlanEntity>)

  @Query("SELECT * FROM trade_attachments WHERE tradeId = :tradeId ORDER BY createdAt ASC")
  fun observeAttachmentsForTrade(tradeId: String): Flow<List<TradeAttachmentEntity>>

  @Query("SELECT * FROM trade_attachments")
  fun observeAllAttachments(): Flow<List<TradeAttachmentEntity>>

  @Query("SELECT * FROM trade_attachments")
  suspend fun getAllAttachmentsOnce(): List<TradeAttachmentEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAttachment(attachment: TradeAttachmentEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAttachments(attachments: List<TradeAttachmentEntity>)

  @Query("DELETE FROM trade_attachments WHERE id = :attachmentId")
  suspend fun deleteAttachment(attachmentId: String)
}

@Dao
interface CooldownAndActivityDao {
  @Query("SELECT * FROM cooldown_records ORDER BY startedAt DESC")
  fun observeAllCooldowns(): Flow<List<CooldownRecordEntity>>

  @Query("SELECT * FROM cooldown_records WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
  fun observeActiveCooldown(): Flow<CooldownRecordEntity?>

  @Query("SELECT * FROM cooldown_records")
  suspend fun getAllCooldownsOnce(): List<CooldownRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCooldown(record: CooldownRecordEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCooldowns(records: List<CooldownRecordEntity>)

  @Query("SELECT * FROM activity_records ORDER BY timestamp DESC LIMIT 100")
  fun observeRecentActivities(): Flow<List<ActivityRecordEntity>>

  @Query("SELECT * FROM activity_records ORDER BY timestamp DESC")
  suspend fun getAllActivitiesOnce(): List<ActivityRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertActivity(activity: ActivityRecordEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertActivities(activities: List<ActivityRecordEntity>)
}

@Dao
interface LearningDao {
  @Query("SELECT * FROM learning_progress ORDER BY lastViewedAt DESC")
  fun observeAllProgress(): Flow<List<LearningProgressEntity>>

  @Query("SELECT * FROM learning_progress")
  suspend fun getAllProgressOnce(): List<LearningProgressEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProgress(progress: LearningProgressEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAllProgress(items: List<LearningProgressEntity>)

  @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
  fun observeBookmarks(): Flow<List<BookmarkEntity>>

  @Query("SELECT * FROM bookmarks")
  suspend fun getAllBookmarksOnce(): List<BookmarkEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBookmark(bookmark: BookmarkEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBookmarks(bookmarks: List<BookmarkEntity>)

  @Query("DELETE FROM bookmarks WHERE id = :id")
  suspend fun deleteBookmark(id: String)

  @Query("SELECT * FROM checklist_runs ORDER BY completedAt DESC")
  fun observeAllChecklistRuns(): Flow<List<ChecklistRunEntity>>

  @Query("SELECT * FROM checklist_runs WHERE checklistId = :checklistId ORDER BY completedAt DESC")
  fun observeChecklistRunsForChecklist(checklistId: String): Flow<List<ChecklistRunEntity>>

  @Query("SELECT * FROM checklist_runs ORDER BY completedAt DESC")
  suspend fun getAllChecklistRunsOnce(): List<ChecklistRunEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertChecklistRun(run: ChecklistRunEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAllChecklistRuns(runs: List<ChecklistRunEntity>)
}

@Dao
interface DailyEquityDao {
  @Query("SELECT * FROM daily_equity_snapshots ORDER BY tradingDate DESC")
  fun observeAllSnapshots(): Flow<List<DailyEquitySnapshotEntity>>

  @Query("SELECT * FROM daily_equity_snapshots WHERE tradingDate = :tradingDate LIMIT 1")
  fun observeSnapshotForDate(tradingDate: String): Flow<DailyEquitySnapshotEntity?>

  @Query("SELECT * FROM daily_equity_snapshots WHERE tradingDate = :tradingDate LIMIT 1")
  suspend fun getSnapshotForDateOnce(tradingDate: String): DailyEquitySnapshotEntity?

  @Query("SELECT * FROM daily_equity_snapshots ORDER BY tradingDate DESC")
  suspend fun getAllSnapshotsOnce(): List<DailyEquitySnapshotEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSnapshot(snapshot: DailyEquitySnapshotEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(snapshots: List<DailyEquitySnapshotEntity>)
}
