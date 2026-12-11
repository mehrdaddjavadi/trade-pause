package com.example.features.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.designsystem.TradePauseTheme
import com.example.core.designsystem.TradePauseThemeMode
import com.example.core.di.AppContainer
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.core.notifications.ReminderKind
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  container: AppContainer,
  onOpenBackup: () -> Unit,
  onOpenAbout: () -> Unit,
  onOpenPrivacy: () -> Unit,
  onOpenTerms: () -> Unit,
  onOpenDisclaimer: () -> Unit,
  onOpenSources: () -> Unit,
  onOpenFaq: () -> Unit,
  onOpenSupport: () -> Unit,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val p = prefs ?: return

  var balanceStr by remember(p.defaultBalance) { mutableStateOf(p.defaultBalance?.toString() ?: "") }
  var riskPctStr by remember(p.defaultRiskPercent) { mutableStateOf(p.defaultRiskPercent.toString()) }
  var dailyLossStr by remember(p.dailyMaxLossPercent) { mutableStateOf(p.dailyMaxLossPercent.toString()) }
  var maxDailyTradesStr by remember(p.maxDailyTrades) { mutableStateOf(p.maxDailyTrades.toString()) }
  var cooldownMinStr by remember(p.defaultCooldownMinutes) { mutableStateOf(p.defaultCooldownMinutes.toString()) }
  var consecLossStr by remember(p.maxConsecutiveLossesAlert) { mutableStateOf(p.maxConsecutiveLossesAlert.toString()) }
  var savedMessage by remember { mutableStateOf<String?>(null) }
  var configError by remember { mutableStateOf<String?>(null) }
  var reminderStatusMessage by remember { mutableStateOf<String?>(null) }
  var pendingReminderKind by remember { mutableStateOf<ReminderKind?>(null) }

  fun applyReminderUpdate(
    daily: Boolean = p.dailyReflectionReminder,
    weekly: Boolean = p.weeklyReviewReminder,
    learning: Boolean = p.learningReminder,
    discipline: Boolean = p.disciplineReminder,
  ) {
    scope.launch {
      container.repository.prefsRepo.updateNotificationPreferences(daily, weekly, learning, discipline)
      val updated = container.repository.prefsRepo.getCurrent()
      container.reminderScheduler.syncReminders(updated)
      reminderStatusMessage =
        if (daily || weekly || learning || discipline) {
          "یادآورهای محلی انتخاب‌شده روی این دستگاه زمان‌بندی شدند."
        } else {
          "همه یادآورهای محلی غیرفعال شدند."
        }
    }
  }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val pending = pendingReminderKind
      pendingReminderKind = null
      if (granted && pending != null) {
        when (pending) {
          ReminderKind.DAILY_REFLECTION -> applyReminderUpdate(daily = true)
          ReminderKind.WEEKLY_REVIEW -> applyReminderUpdate(weekly = true)
          ReminderKind.LEARNING -> applyReminderUpdate(learning = true)
          ReminderKind.DISCIPLINE -> applyReminderUpdate(discipline = true)
        }
      } else if (!granted) {
        reminderStatusMessage =
          "مجوز ارسال اعلان اندروید تأیید نشد؛ بدون مجوز اعلان، یادآورهای محلی فعال نمی‌شوند."
      }
    }

  fun onToggleReminder(kind: ReminderKind, enabled: Boolean) {
    if (!enabled) {
      when (kind) {
        ReminderKind.DAILY_REFLECTION -> applyReminderUpdate(daily = false)
        ReminderKind.WEEKLY_REVIEW -> applyReminderUpdate(weekly = false)
        ReminderKind.LEARNING -> applyReminderUpdate(learning = false)
        ReminderKind.DISCIPLINE -> applyReminderUpdate(discipline = false)
      }
      return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        pendingReminderKind = kind
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        return
      }
    }
    when (kind) {
      ReminderKind.DAILY_REFLECTION -> applyReminderUpdate(daily = true)
      ReminderKind.WEEKLY_REVIEW -> applyReminderUpdate(weekly = true)
      ReminderKind.LEARNING -> applyReminderUpdate(learning = true)
      ReminderKind.DISCIPLINE -> applyReminderUpdate(discipline = true)
    }
  }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "تنظیمات و شخصی‌سازی",
        subtitle = "ظاهر، تقویم، ریسک و اسناد قانونی",
        onBackClick = onBack,
      )
    }
  ) { padding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // 17.1 Appearance
      TradePauseCard {
        Text("ظاهر برنامه (حالت تیره پیش‌فرض تریدپاز)", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(
            TradePauseThemeMode.DARK to "تیره (پیش‌فرض)",
            TradePauseThemeMode.LIGHT to "روشن",
            TradePauseThemeMode.SYSTEM to "پیروی از سیستم",
          ).forEach { (mode, lbl) ->
            FilterChip(
              selected = p.themeMode == mode,
              onClick = { scope.launch { container.repository.prefsRepo.updateAppearance(mode) } },
              label = { Text(lbl) },
            )
          }
        }
      }

      // 17.2 & 17.3 Language & Regional Settings
      TradePauseCard {
        Text("زبان، تقویم و ارقام", style = MaterialTheme.typography.titleMedium)
        Text(
          "زبان فعلی: فارسی (RTL) — ساختار برای افزودن زبان انگلیسی در نسخه‌های آینده آماده است.",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text("تقویم نمایش تاریخ:", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = p.calendarPreference == CalendarPreference.SHAMSI,
            onClick = {
              scope.launch {
                container.repository.prefsRepo.updateRegionalSettings(p.numeralStyle, CalendarPreference.SHAMSI, p.baseCurrency)
              }
            },
            label = { Text("شمسی (جلالی)") },
          )
          FilterChip(
            selected = p.calendarPreference == CalendarPreference.GREGORIAN,
            onClick = {
              scope.launch {
                container.repository.prefsRepo.updateRegionalSettings(p.numeralStyle, CalendarPreference.GREGORIAN, p.baseCurrency)
              }
            },
            label = { Text("میلادی") },
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text("نمایش اعداد:", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = p.numeralStyle == NumeralStyle.PERSIAN,
            onClick = {
              scope.launch {
                container.repository.prefsRepo.updateRegionalSettings(NumeralStyle.PERSIAN, p.calendarPreference, p.baseCurrency)
              }
            },
            label = { Text("ارقام فارسی (۱۲۳)") },
          )
          FilterChip(
            selected = p.numeralStyle == NumeralStyle.LATIN,
            onClick = {
              scope.launch {
                container.repository.prefsRepo.updateRegionalSettings(NumeralStyle.LATIN, p.calendarPreference, p.baseCurrency)
              }
            },
            label = { Text("ارقام لاتین (123)") },
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text("ارز پایه:", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("USDT", "USD", "IRT", "EUR").forEach { curr ->
            FilterChip(
              selected = p.baseCurrency == curr,
              onClick = {
                scope.launch {
                  container.repository.prefsRepo.updateRegionalSettings(p.numeralStyle, p.calendarPreference, curr)
                }
              },
              label = { Text(curr) },
            )
          }
        }
      }

      // Trading Config
      TradePauseCard {
        Text("تنظیمات پیش‌فرض مدیریت ریسک و مکث", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = balanceStr,
            onValueChange = { balanceStr = it },
            label = { Text("موجودی پیش‌فرض") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = riskPctStr,
            onValueChange = { riskPctStr = it },
            label = { Text("ریسک پایه (٪)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = dailyLossStr,
            onValueChange = { dailyLossStr = it },
            label = { Text("سقف زیان روزانه (٪)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = maxDailyTradesStr,
            onValueChange = { maxDailyTradesStr = it },
            label = { Text("سقف معامله روزانه") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = cooldownMinStr,
            onValueChange = { cooldownMinStr = it },
            label = { Text("زمان مکث (دقیقه)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = consecLossStr,
            onValueChange = { consecLossStr = it },
            label = { Text("هشدار ضرر پیاپی") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = {
            val parsedBalance =
              if (balanceStr.isBlank()) null else PersianUtils.parseLocalizedDouble(balanceStr)
            val parsedRisk = PersianUtils.parseLocalizedDouble(riskPctStr)
            val parsedDailyLoss = PersianUtils.parseLocalizedDouble(dailyLossStr)
            val parsedMaxTrades = PersianUtils.parseLocalizedInt(maxDailyTradesStr)
            val parsedCooldown = PersianUtils.parseLocalizedInt(cooldownMinStr)
            val parsedConsec = PersianUtils.parseLocalizedInt(consecLossStr)

            val err =
              when {
                balanceStr.isNotBlank() && (parsedBalance == null || !parsedBalance.isFinite() || parsedBalance <= 0.0) ->
                  "موجودی پیش‌فرض در صورت وارد شدن باید عددی متناهی و بزرگ‌تر از صفر باشد."
                parsedRisk == null || !parsedRisk.isFinite() || parsedRisk < 0.1 || parsedRisk > 20.0 ->
                  "درصد ریسک پایه باید بین ۰.۱ تا ۲۰ درصد باشد."
                parsedDailyLoss == null || !parsedDailyLoss.isFinite() || parsedDailyLoss < 0.5 || parsedDailyLoss > 50.0 ->
                  "سقف زیان روزانه باید بین ۰.۵ تا ۵۰ درصد باشد."
                parsedMaxTrades == null || parsedMaxTrades !in 1..50 ->
                  "سقف تعداد معامله روزانه باید بین ۱ تا ۵۰ باشد."
                parsedCooldown == null || parsedCooldown !in 5..240 ->
                  "زمان مکث باید بین ۵ تا ۲۴۰ دقیقه باشد."
                parsedConsec == null || parsedConsec !in 1..10 ->
                  "آستانه هشدار ضرر پیاپی باید بین ۱ تا ۱۰ باشد."
                else -> null
              }

            if (err != null) {
              configError = err
              savedMessage = null
            } else {
              configError = null
              scope.launch {
                container.repository.prefsRepo.updateTradingConfig(
                  baseCurrency = p.baseCurrency,
                  defaultBalance = parsedBalance,
                  defaultRiskPercent = parsedRisk!!,
                  dailyMaxLossPercent = parsedDailyLoss!!,
                  maxDailyTrades = parsedMaxTrades!!,
                  defaultCooldownMinutes = parsedCooldown!!,
                  maxConsecutiveLossesAlert = parsedConsec!!,
                  preferredMarket = p.preferredMarket,
                  experienceLevel = p.experienceLevel,
                  tradingStyle = p.tradingStyle,
                )
                savedMessage = "تنظیمات با موفقیت ذخیره شد."
              }
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("settings_save_config_button"),
        ) {
          Text("ذخیره تنظیمات ریسک")
        }
        configError?.let { err ->
          Spacer(modifier = Modifier.height(4.dp))
          Text(err, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.danger)
        }
        savedMessage?.let {
          Spacer(modifier = Modifier.height(4.dp))
          Text(it, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.success)
        }
      }

      // 17.4 Local Notification Preferences (Offline AlarmManager, no push service)
      TradePauseCard {
        Text("یادآورهای محلی اختیاری (بدون اینترنت و سرویس پوش)", style = MaterialTheme.typography.titleMedium)
        ReminderSwitch("بازاندیشی روزانه", p.dailyReflectionReminder, testTag = "reminder_daily_switch") { v ->
          onToggleReminder(ReminderKind.DAILY_REFLECTION, v)
        }
        ReminderSwitch("مرور هفتگی عملکرد", p.weeklyReviewReminder, testTag = "reminder_weekly_switch") { v ->
          onToggleReminder(ReminderKind.WEEKLY_REVIEW, v)
        }
        ReminderSwitch("تمرین‌های آزمایشگاه یادگیری", p.learningReminder, testTag = "reminder_learning_switch") { v ->
          onToggleReminder(ReminderKind.LEARNING, v)
        }
        ReminderSwitch("یادآور انضباط شخصی", p.disciplineReminder, testTag = "reminder_discipline_switch") { v ->
          onToggleReminder(ReminderKind.DISCIPLINE, v)
        }
        reminderStatusMessage?.let { msg ->
          Spacer(modifier = Modifier.height(4.dp))
          Text(msg, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
        }
      }

      // Data & Backup
      TradePauseCard(onClick = onOpenBackup, modifier = Modifier.testTag("settings_backup_item")) {
        Text("مدیریت داده‌ها، پشتیبان‌گیری و بازیابی", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text("خروجی JSON (شامل تصاویر)، بازیابی و بازنشانی کامل", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
      }

      // Legal & Support Links
      TradePauseCard {
        Text("اسناد قانونی، علمی و پشتیبانی", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(onClick = onOpenSources, modifier = Modifier.fillMaxWidth()) { Text("منابع علمی و کتاب‌ها") }
          OutlinedButton(onClick = onOpenPrivacy, modifier = Modifier.fillMaxWidth()) { Text("سیاست حریم خصوصی") }
          OutlinedButton(onClick = onOpenTerms, modifier = Modifier.fillMaxWidth()) { Text("شرایط استفاده") }
          OutlinedButton(onClick = onOpenDisclaimer, modifier = Modifier.fillMaxWidth()) { Text("سلب مسئولیت مالی") }
          OutlinedButton(onClick = onOpenFaq, modifier = Modifier.fillMaxWidth()) { Text("پرسش‌های متداول (FAQ)") }
          OutlinedButton(onClick = onOpenSupport, modifier = Modifier.fillMaxWidth()) { Text("پشتیبانی و گزارش مشکل") }
          OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) { Text("درباره تریدپاز") }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun ReminderSwitch(
  label: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(testTag))
  }
}
