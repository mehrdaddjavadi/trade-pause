package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.AssessmentDao
import com.example.data.dao.CooldownAndActivityDao
import com.example.data.dao.DailyEquityDao
import com.example.data.dao.LearningDao
import com.example.data.dao.ProfileAndLegalDao
import com.example.data.dao.TradeDao
import com.example.data.dao.TradingRuleDao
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

@Database(
  entities = [
    LocalUserProfileEntity::class,
    LegalAcceptanceEntity::class,
    TradingRuleEntity::class,
    BehavioralAssessmentEntity::class,
    AssessmentAnswerEntity::class,
    BehavioralIndicatorEntity::class,
    TradeEntity::class,
    TradePlanEntity::class,
    TradeAttachmentEntity::class,
    CooldownRecordEntity::class,
    LearningProgressEntity::class,
    BookmarkEntity::class,
    ActivityRecordEntity::class,
    DailyEquitySnapshotEntity::class,
    ChecklistRunEntity::class,
  ],
  version = 6,
  exportSchema = false,
)
abstract class TradePauseDatabase : RoomDatabase() {
  abstract fun profileAndLegalDao(): ProfileAndLegalDao
  abstract fun tradingRuleDao(): TradingRuleDao
  abstract fun assessmentDao(): AssessmentDao
  abstract fun tradeDao(): TradeDao
  abstract fun cooldownAndActivityDao(): CooldownAndActivityDao
  abstract fun learningDao(): LearningDao
  abstract fun dailyEquityDao(): DailyEquityDao

  companion object {
    @Volatile private var instance: TradePauseDatabase? = null

    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `daily_equity_snapshots` (
              `tradingDate` TEXT NOT NULL,
              `startingEquity` REAL NOT NULL,
              `baseCurrency` TEXT NOT NULL,
              `isConfirmed` INTEGER NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              PRIMARY KEY(`tradingDate`)
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `trades` ADD COLUMN `stopLossStatus` TEXT NOT NULL DEFAULT 'UNKNOWN'"
          )
          db.execSQL(
            "UPDATE `trades` SET `stopLossStatus` = 'STOP_LOSS_DEFINED' WHERE `stopLoss` IS NOT NULL AND `stopLoss` > 0"
          )
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `trades` ADD COLUMN `baseCurrency` TEXT NOT NULL DEFAULT ''"
          )
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `checklist_runs` (
              `id` TEXT NOT NULL,
              `checklistId` TEXT NOT NULL,
              `checklistTitleFa` TEXT NOT NULL,
              `stageFa` TEXT NOT NULL,
              `itemStatesJson` TEXT NOT NULL,
              `doneCount` INTEGER NOT NULL,
              `notDoneCount` INTEGER NOT NULL,
              `notApplicableCount` INTEGER NOT NULL,
              `totalItems` INTEGER NOT NULL,
              `notes` TEXT NOT NULL,
              `completedAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_checklist_runs_checklistId` ON `checklist_runs` (`checklistId`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_checklist_runs_completedAt` ON `checklist_runs` (`completedAt`)"
          )
        }
      }

    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `trades` ADD COLUMN `ruleAdherenceStatus` TEXT NOT NULL DEFAULT 'UNKNOWN'"
          )
          db.execSQL(
            """
            UPDATE `trades`
            SET `ruleAdherenceStatus` = CASE
              WHEN `ruleAdherence` = 0 THEN 'VIOLATED'
              WHEN `isDraft` = 0 AND `ruleAdherence` = 1 THEN 'ADHERED'
              ELSE 'UNKNOWN'
            END
            """.trimIndent()
          )
        }
      }

    fun getInstance(context: Context): TradePauseDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                TradePauseDatabase::class.java,
                "tradepause.db",
              )
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
              )
              .build()
              .also { instance = it }
        }
    }
  }
}
