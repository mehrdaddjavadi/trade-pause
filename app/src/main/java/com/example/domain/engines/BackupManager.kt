package com.example.domain.engines

import android.content.Context
import android.util.Base64
import com.example.core.datastore.AppPreferencesState
import com.example.core.designsystem.TradePauseThemeMode
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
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
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.util.UUID

@JsonClass(generateAdapter = true)
data class BackupPreferencesDto(
  val onboardingCompleted: Boolean = false,
  val onboardingCompletedAt: Long? = null,
  val onboardingVersion: Int = 1,
  val themeMode: String = "DARK",
  val numeralStyle: String = "PERSIAN",
  val calendarPreference: String = "SHAMSI",
  val baseCurrency: String = "USDT",
  val defaultBalance: Double? = null,
  val defaultRiskPercent: Double = 1.0,
  val dailyMaxLossPercent: Double = 3.0,
  val maxDailyTrades: Int = 3,
  val defaultCooldownMinutes: Int = 30,
  val maxConsecutiveLossesAlert: Int = 2,
  val preferredMarket: String = "رمزارز",
  val experienceLevel: String = "متوسط",
  val tradingStyle: String = "معامله روزانه (Day Trading)",
  val dailyReflectionReminder: Boolean = false,
  val weeklyReviewReminder: Boolean = false,
  val learningReminder: Boolean = false,
  val disciplineReminder: Boolean = false,
  val lastViewedConceptId: String? = null,
  val lastViewedScenarioId: String? = null,
  val supportEmail: String = "",
)

@JsonClass(generateAdapter = true)
data class BackupAttachmentDto(
  val attachment: TradeAttachmentEntity,
  val imageBase64: String? = null,
)

@JsonClass(generateAdapter = true)
data class BackupPayload(
  val backupSchemaVersion: Int = 1,
  val appVersion: String = "1.0",
  val contentVersion: String = "1.0.0-fa-draft",
  val exportedAt: Long,
  val preferences: BackupPreferencesDto,
  val profile: LocalUserProfileEntity? = null,
  val legalAcceptances: List<LegalAcceptanceEntity> = emptyList(),
  val tradingRules: List<TradingRuleEntity> = emptyList(),
  val assessments: List<BehavioralAssessmentEntity> = emptyList(),
  val assessmentAnswers: List<AssessmentAnswerEntity> = emptyList(),
  val behavioralIndicators: List<BehavioralIndicatorEntity> = emptyList(),
  val trades: List<TradeEntity> = emptyList(),
  val tradePlans: List<TradePlanEntity> = emptyList(),
  val attachments: List<BackupAttachmentDto> = emptyList(),
  val cooldowns: List<CooldownRecordEntity> = emptyList(),
  val learningProgress: List<LearningProgressEntity> = emptyList(),
  val bookmarks: List<BookmarkEntity> = emptyList(),
  val activities: List<ActivityRecordEntity> = emptyList(),
  val dailyEquitySnapshots: List<DailyEquitySnapshotEntity> = emptyList(),
  val checklistRuns: List<ChecklistRunEntity> = emptyList(),
)

data class BackupValidationResult(
  val isValid: Boolean,
  val payload: BackupPayload? = null,
  val errors: List<String> = emptyList(),
  val warnings: List<String> = emptyList(),
  val summaryText: String = "",
)

class BackupManager(private val context: Context) {

  companion object {
    const val CURRENT_BACKUP_SCHEMA_VERSION = 3
    const val MAX_ATTACHMENT_BYTES = 10L * 1024L * 1024L
    const val MAX_ATTACHMENT_BASE64_LENGTH = ((MAX_ATTACHMENT_BYTES * 4L) / 3L) + 64L
  }

  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val adapter = moshi.adapter(BackupPayload::class.java).indent("  ")

  fun serializeBackup(
    appVersion: String,
    contentVersion: String,
    prefs: AppPreferencesState,
    profile: LocalUserProfileEntity?,
    legal: List<LegalAcceptanceEntity>,
    rules: List<TradingRuleEntity>,
    assessments: List<BehavioralAssessmentEntity>,
    answers: List<AssessmentAnswerEntity>,
    indicators: List<BehavioralIndicatorEntity>,
    trades: List<TradeEntity>,
    plans: List<TradePlanEntity>,
    attachments: List<TradeAttachmentEntity>,
    cooldowns: List<CooldownRecordEntity>,
    learningProgress: List<LearningProgressEntity>,
    bookmarks: List<BookmarkEntity>,
    activities: List<ActivityRecordEntity>,
    dailyEquitySnapshots: List<DailyEquitySnapshotEntity> = emptyList(),
    checklistRuns: List<ChecklistRunEntity> = emptyList(),
  ): String {
    val attachmentDtos =
      attachments.map { att ->
        val base64 =
          runCatching {
            val file = File(att.localUri)
            if (file.exists() && file.length() in 1L..MAX_ATTACHMENT_BYTES) {
              Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            } else {
              null
            }
          }.getOrNull()
        BackupAttachmentDto(attachment = att, imageBase64 = base64)
      }

    val payload =
      BackupPayload(
        backupSchemaVersion = CURRENT_BACKUP_SCHEMA_VERSION,
        appVersion = appVersion,
        contentVersion = contentVersion,
        exportedAt = System.currentTimeMillis(),
        preferences =
          BackupPreferencesDto(
            onboardingCompleted = prefs.onboardingCompleted,
            onboardingCompletedAt = prefs.onboardingCompletedAt,
            onboardingVersion = prefs.onboardingVersion,
            themeMode = prefs.themeMode.name,
            numeralStyle = prefs.numeralStyle.name,
            calendarPreference = prefs.calendarPreference.name,
            baseCurrency = prefs.baseCurrency,
            defaultBalance = prefs.defaultBalance,
            defaultRiskPercent = prefs.defaultRiskPercent,
            dailyMaxLossPercent = prefs.dailyMaxLossPercent,
            maxDailyTrades = prefs.maxDailyTrades,
            defaultCooldownMinutes = prefs.defaultCooldownMinutes,
            maxConsecutiveLossesAlert = prefs.maxConsecutiveLossesAlert,
            preferredMarket = prefs.preferredMarket,
            experienceLevel = prefs.experienceLevel,
            tradingStyle = prefs.tradingStyle,
            dailyReflectionReminder = prefs.dailyReflectionReminder,
            weeklyReviewReminder = prefs.weeklyReviewReminder,
            learningReminder = prefs.learningReminder,
            disciplineReminder = prefs.disciplineReminder,
            lastViewedConceptId = prefs.lastViewedConceptId,
            lastViewedScenarioId = prefs.lastViewedScenarioId,
            supportEmail = prefs.supportEmail,
          ),
        profile = profile,
        legalAcceptances = legal,
        tradingRules = rules,
        assessments = assessments,
        assessmentAnswers = answers,
        behavioralIndicators = indicators,
        trades = trades,
        tradePlans = plans,
        attachments = attachmentDtos,
        cooldowns = cooldowns,
        learningProgress = learningProgress,
        bookmarks = bookmarks,
        activities = activities,
        dailyEquitySnapshots = dailyEquitySnapshots,
        checklistRuns = checklistRuns,
      )
    return adapter.toJson(payload)
  }

  fun validateBackupJson(rawJson: String): BackupValidationResult {
    if (rawJson.isBlank()) {
      return BackupValidationResult(
        isValid = false,
        errors = listOf("فایل پشتیبان خالی است."),
      )
    }

    val parsed =
      runCatching { adapter.fromJson(rawJson) }.getOrNull()
        ?: return BackupValidationResult(
          isValid = false,
          errors = listOf("ساختار JSON فایل پشتیبان نامعتبر یا آسیب‌دیده است."),
        )

    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()

    if (parsed.backupSchemaVersion !in 1..CURRENT_BACKUP_SCHEMA_VERSION) {
      errors.add("نسخه طرح پشتیبان (${parsed.backupSchemaVersion}) توسط این نسخه پشتیبانی نمی‌شود.")
    }
    if (parsed.exportedAt <= 0L) {
      errors.add("برچسب زمانی خروجی پشتیبان نامعتبر است.")
    }

    val tradeIds = parsed.trades.map { it.id }.toSet()
    val malformedTrades = parsed.trades.count { it.id.isBlank() || it.symbol.isBlank() }
    if (malformedTrades > 0) {
      warnings.add("$malformedTrades رکورد معامله دارای شناسه یا نماد ناقص است و نادیده گرفته می‌شود.")
    }

    val orphanAttachments = parsed.attachments.count { it.attachment.tradeId !in tradeIds }
    if (orphanAttachments > 0) {
      warnings.add("$orphanAttachments پیوست تصویر بدون معامله متناظر یافت شد.")
    }

    val missingImages = parsed.attachments.count { it.imageBase64.isNullOrBlank() }
    if (missingImages > 0) {
      warnings.add("$missingImages پیوست فاقد داده تصویر درون‌فایلی است و هنگام بازیابی نادیده گرفته می‌شود.")
    }

    val oversizedImages =
      parsed.attachments.count { !it.imageBase64.isNullOrBlank() && it.imageBase64.length > MAX_ATTACHMENT_BASE64_LENGTH }
    if (oversizedImages > 0) {
      warnings.add("$oversizedImages پیوست بیش از سقف مجاز ۱۰ مگابایت است و بازیابی نخواهد شد.")
    }

    val summary =
      buildString {
        appendLine("• نسخه پشتیبان: ${parsed.backupSchemaVersion} (نسخه محتوا: ${parsed.contentVersion})")
        appendLine("• معاملات: ${parsed.trades.size} مورد")
        appendLine("• قوانین شخصی: ${parsed.tradingRules.size} مورد")
        appendLine("• ارزیابی‌های رفتاری: ${parsed.assessments.size} مورد")
        appendLine("• پیشرفت یادگیری: ${parsed.learningProgress.size} مورد")
        appendLine("• تصاویر پیوست‌شده: ${parsed.attachments.count { !it.imageBase64.isNullOrBlank() }} مورد")
        appendLine("• اسنپ‌شات سرمایه روزانه: ${parsed.dailyEquitySnapshots.size} مورد")
        appendLine("• اجرای چک‌لیست‌ها: ${parsed.checklistRuns.size} مورد")
      }

    return BackupValidationResult(
      isValid = errors.isEmpty(),
      payload = if (errors.isEmpty()) parsed else null,
      errors = errors,
      warnings = warnings,
      summaryText = summary,
    )
  }

  fun dtoToPreferencesState(dto: BackupPreferencesDto): AppPreferencesState {
    return AppPreferencesState(
      onboardingCompleted = dto.onboardingCompleted,
      onboardingCompletedAt = dto.onboardingCompletedAt,
      onboardingVersion = dto.onboardingVersion,
      themeMode =
        runCatching { TradePauseThemeMode.valueOf(dto.themeMode) }.getOrDefault(TradePauseThemeMode.DARK),
      numeralStyle =
        runCatching { NumeralStyle.valueOf(dto.numeralStyle) }.getOrDefault(NumeralStyle.PERSIAN),
      calendarPreference =
        runCatching { CalendarPreference.valueOf(dto.calendarPreference) }
          .getOrDefault(CalendarPreference.SHAMSI),
      baseCurrency = dto.baseCurrency,
      defaultBalance = dto.defaultBalance,
      defaultRiskPercent = dto.defaultRiskPercent,
      dailyMaxLossPercent = dto.dailyMaxLossPercent,
      maxDailyTrades = dto.maxDailyTrades,
      defaultCooldownMinutes = dto.defaultCooldownMinutes,
      maxConsecutiveLossesAlert = dto.maxConsecutiveLossesAlert,
      preferredMarket = dto.preferredMarket,
      experienceLevel = dto.experienceLevel,
      tradingStyle = dto.tradingStyle,
      dailyReflectionReminder = dto.dailyReflectionReminder,
      weeklyReviewReminder = dto.weeklyReviewReminder,
      learningReminder = dto.learningReminder,
      disciplineReminder = dto.disciplineReminder,
      lastViewedConceptId = dto.lastViewedConceptId,
      lastViewedScenarioId = dto.lastViewedScenarioId,
      supportEmail = dto.supportEmail,
    )
  }

  fun isWithinBase64SizeBound(base64Data: String?): Boolean {
    if (base64Data.isNullOrBlank()) return false
    return base64Data.length.toLong() <= MAX_ATTACHMENT_BASE64_LENGTH
  }

  fun restoreAttachmentImageFileToDir(
    targetDir: File,
    attachmentId: String,
    fileName: String,
    base64Data: String?,
  ): File? {
    if (!isWithinBase64SizeBound(base64Data)) return null
    val raw = base64Data ?: return null
    return runCatching {
      if (!targetDir.exists()) targetDir.mkdirs()
      val safeId =
        attachmentId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64).ifBlank {
          UUID.randomUUID().toString()
        }
      val safeExt =
        fileName.substringAfterLast('.', "jpg")
          .replace(Regex("[^A-Za-z0-9]"), "")
          .take(5)
          .ifBlank { "jpg" }
      val bytes = Base64.decode(raw, Base64.DEFAULT)
      if (bytes.isEmpty() || bytes.size.toLong() > MAX_ATTACHMENT_BYTES) {
        return@runCatching null
      }
      val outFile = File(targetDir, "chart_${safeId}.$safeExt")
      outFile.writeBytes(bytes)
      if (outFile.exists() && outFile.length() > 0L) outFile else null
    }.getOrNull()
  }

  fun restoreAttachmentImageFile(attachmentId: String, fileName: String, base64Data: String?): String? {
    val dir = File(context.filesDir, "trade_charts").apply { mkdirs() }
    return restoreAttachmentImageFileToDir(dir, attachmentId, fileName, base64Data)?.absolutePath
  }
}
