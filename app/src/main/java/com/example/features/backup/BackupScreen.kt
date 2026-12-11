package com.example.features.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.repository.StorageUsageStats
import com.example.domain.engines.BackupValidationResult
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupScreen(
  container: AppContainer,
  onResetCompleted: () -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val scope = rememberCoroutineScope()

  var storageStats by remember { mutableStateOf<StorageUsageStats?>(null) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var pendingValidation by remember { mutableStateOf<BackupValidationResult?>(null) }
  var showResetDialog by remember { mutableStateOf(false) }

  suspend fun refreshStats() {
    storageStats = container.repository.getStorageUsageStats()
  }

  LaunchedEffect(Unit) { refreshStats() }

  // SAF Export Launcher
  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        scope.launch {
          runCatching {
            val json = container.repository.createBackupJsonString(BuildConfig.VERSION_NAME)
            withContext(Dispatchers.IO) {
              context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(json)
              }
            }
          }.onSuccess {
            errorMessage = null
            statusMessage = "فایل پشتیبان کامل (شامل سوابق، قوانین و تصاویر پیوست) با موفقیت ذخیره شد."
          }.onFailure { err ->
            errorMessage = "خطا در ذخیره فایل پشتیبان: ${err.localizedMessage ?: "خطای ناشناخته"}"
          }
        }
      }
    }

  // SAF Import Launcher
  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch {
          val raw =
            withContext(Dispatchers.IO) {
              runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                  it.readText()
                }
              }.getOrNull()
            }
          if (raw == null) {
            errorMessage = "امکان خواندن فایل انتخاب‌شده وجود ندارد."
            return@launch
          }
          val validation = container.backupManager.validateBackupJson(raw)
          if (!validation.isValid || validation.payload == null) {
            errorMessage = validation.errors.joinToString("\n")
            pendingValidation = null
          } else {
            errorMessage = null
            pendingValidation = validation
          }
        }
      }
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "مدیریت داده‌ها و پشتیبان‌گیری",
        subtitle = "کنترل کامل داده‌های محلی",
        onBackClick = onBack,
      )
    }
  ) { padding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Storage usage
      TradePauseCard {
        Text("فضای ذخیره‌سازی محلی", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        val stats = storageStats
        if (stats != null) {
          val dbKb = PersianUtils.formatNumber(stats.databaseBytes / 1024.0, 1, numeralStyle)
          val imgKb = PersianUtils.formatNumber(stats.attachmentsBytes / 1024.0, 1, numeralStyle)
          Text("حجم پایگاه داده: $dbKb کیلوبایت", style = MaterialTheme.typography.bodySmall)
          Text(
            "حجم تصاویر نمودار (${PersianUtils.formatInt(stats.attachmentCount, numeralStyle)} فایل): $imgKb کیلوبایت",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            "رکوردها: ${PersianUtils.formatInt(stats.tradesCount, numeralStyle)} معامله • ${
              PersianUtils.formatInt(stats.assessmentsCount, numeralStyle)
            } آزمون • ${PersianUtils.formatInt(stats.rulesCount, numeralStyle)} قانون",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        }
      }

      // Export & Import
      TradePauseCard {
        Text("پشتیبان‌گیری و بازیابی (JSON)", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          "از طریق Storage Access Framework اندروید می‌توانید مسیر دلخواه خود را انتخاب کنید. تصاویر پیوست‌شده نیز درون فایل پشتیبان ذخیره و بازیابی می‌شوند.",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = {
            val fileName = "tradepause_backup_${System.currentTimeMillis()}.json"
            exportLauncher.launch(fileName)
          },
          modifier = Modifier.fillMaxWidth().testTag("export_backup_button"),
        ) {
          Text("تهیه نسخه پشتیبان کامل (خروجی JSON)")
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
          modifier = Modifier.fillMaxWidth().testTag("import_backup_button"),
        ) {
          Text("انتخاب و بازیابی فایل پشتیبان")
        }
      }

      statusMessage?.let { msg ->
        TradePauseCard(borderColor = TradePauseTheme.colors.success) {
          Text(msg, style = MaterialTheme.typography.bodyMedium, color = TradePauseTheme.colors.success)
        }
      }
      errorMessage?.let { err ->
        TradePauseCard(borderColor = TradePauseTheme.colors.danger) {
          Text(err, style = MaterialTheme.typography.bodyMedium, color = TradePauseTheme.colors.danger)
        }
      }

      // Reset all data
      TradePauseCard(borderColor = TradePauseTheme.colors.danger) {
        Text("بازنشانی کامل اطلاعات برنامه", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.danger)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          "با این اقدام تمام معاملات، آزمون‌ها، قوانین شخصی، پیشرفت آموزشی و تصاویر محلی به‌صورت دائمی پاک می‌شوند و در صورت نداشتن فایل پشتیبان قابل بازیابی نخواهند بود.",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = { showResetDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = TradePauseTheme.colors.danger, contentColor = Color.White),
          modifier = Modifier.fillMaxWidth().testTag("reset_all_data_button"),
        ) {
          Text("حذف کامل تمام داده‌های محلی")
        }
      }
    }
  }

  pendingValidation?.let { valRes ->
    val warnText =
      if (valRes.warnings.isNotEmpty()) "\n\nهشدارها:\n" + valRes.warnings.joinToString("\n") else ""
    ConfirmActionDialog(
      title = "تأیید بازیابی فایل پشتیبان",
      message =
        "فایل معتبر است. محتوای قابل بازیابی:\n${valRes.summaryText}\nتوجه: تمام اطلاعات فعلی این دستگاه با داده‌های این فایل جایگزین می‌شوند.$warnText",
      confirmLabel = "جایگزینی و بازیابی",
      isDestructive = true,
      onConfirm = {
        val payload = valRes.payload ?: return@ConfirmActionDialog
        scope.launch {
          runCatching { container.repository.restoreFromPayload(payload) }
            .onSuccess { outcome ->
              pendingValidation = null
              refreshStats()
              errorMessage = null
              statusMessage =
                if (outcome.skippedAttachmentsCount > 0) {
                  "بازیابی داده‌ها انجام شد (${outcome.skippedAttachmentsCount} تصویر فاقد داده معتبر یا بیش از حد مجاز نادیده گرفته شد)."
                } else {
                  "بازیابی داده‌ها و تصاویر پیوست با موفقیت انجام شد."
                }
            }
            .onFailure { err ->
              pendingValidation = null
              errorMessage = "بازیابی ناموفق بود و داده‌های فعلی حفظ شدند: ${err.localizedMessage ?: "خطای ناشناخته"}"
            }
        }
      },
      onDismiss = { pendingValidation = null },
    )
  }

  if (showResetDialog) {
    ConfirmActionDialog(
      title = "هشدار نهایی: حذف دائمی داده‌ها",
      message =
        "آیا مطمئن هستید؟ هیچ نسخه ابری از اطلاعات شما وجود ندارد و پس از پاک‌سازی، بازگرداندن اطلاعات بدون فایل پشتیبان غیرممکن است.",
      confirmLabel = "بله، همه اطلاعات پاک شود",
      isDestructive = true,
      onConfirm = {
        scope.launch {
          container.repository.resetAllUserData()
          showResetDialog = false
          onResetCompleted()
        }
      },
      onDismiss = { showResetDialog = false },
    )
  }
}
