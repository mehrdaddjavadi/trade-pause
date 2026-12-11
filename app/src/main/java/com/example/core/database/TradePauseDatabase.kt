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
  ],
  version = 4,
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

    fun getInstance(context: Context): TradePauseDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                TradePauseDatabase::class.java,
                "tradepause.db",
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
              .build()
              .also { instance = it }
        }
    }
  }
}
