package com.example.features.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.designsystem.TradePausePalette
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.repository.TradePauseRepository
import com.example.features.legal.LegalDocumentTexts
import com.example.ui.components.TradePauseBrandLogo
import com.example.ui.components.TradePauseCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
  repository: TradePauseRepository,
  onCompleted: () -> Unit,
) {
  var step by remember { mutableIntStateOf(0) } // 0..9 (10 steps)
  val totalSteps = 10
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  // Legal checkboxes - explicitly unchecked by default
  var termsAccepted by remember { mutableStateOf(false) }
  var privacyAccepted by remember { mutableStateOf(false) }
  var disclaimerAccepted by remember { mutableStateOf(false) }
  var openLegalDialogTitle by remember { mutableStateOf<String?>(null) }
  var openLegalDialogBody by remember { mutableStateOf("") }

  // Step 8 preferences
  var selectedMarket by remember { mutableStateOf("رمزارز") }
  var selectedExperience by remember { mutableStateOf("متوسط") }
  var selectedStyle by remember { mutableStateOf("معامله روزانه (Day Trading)") }

  // Step 9 initial trading configuration
  var baseCurrency by remember { mutableStateOf("USDT") }
  var balanceInput by remember { mutableStateOf("") }
  var riskPctInput by remember { mutableStateOf("1.0") }
  var dailyLossInput by remember { mutableStateOf("3.0") }
  var maxDailyTradesInput by remember { mutableStateOf("3") }
  var dailyReminder by remember { mutableStateOf(false) }
  var disciplineReminder by remember { mutableStateOf(false) }
  var reminderPermissionNote by remember { mutableStateOf<String?>(null) }
  var pendingReminderType by remember { mutableStateOf<String?>(null) }
  var isSaving by remember { mutableStateOf(false) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val pending = pendingReminderType
      pendingReminderType = null
      if (granted) {
        reminderPermissionNote = null
        if (pending == "DAILY") dailyReminder = true
        if (pending == "DISCIPLINE") disciplineReminder = true
      } else {
        reminderPermissionNote =
          "مجوز اعلان اندروید داده نشد؛ می‌توانید بعداً از تنظیمات گوشی و برنامه آن را فعال کنید."
      }
    }

  fun toggleReminderWithPermission(type: String, enabled: Boolean) {
    if (!enabled) {
      if (type == "DAILY") dailyReminder = false else disciplineReminder = false
      return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        pendingReminderType = type
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        return
      }
    }
    if (type == "DAILY") dailyReminder = true else disciplineReminder = true
  }

  val parsedBalance =
    if (balanceInput.isBlank()) null else PersianUtils.parseLocalizedDouble(balanceInput)
  val parsedRisk = PersianUtils.parseLocalizedDouble(riskPctInput)
  val parsedDailyLoss = PersianUtils.parseLocalizedDouble(dailyLossInput)
  val parsedMaxTrades = PersianUtils.parseLocalizedInt(maxDailyTradesInput)

  val step8ValidationError =
    when {
      balanceInput.isNotBlank() && (parsedBalance == null || !parsedBalance.isFinite() || parsedBalance <= 0.0) ->
        "موجودی پیش‌فرض در صورت وارد شدن باید عددی متناهی و بزرگ‌تر از صفر باشد."
      parsedRisk == null || !parsedRisk.isFinite() || parsedRisk < 0.1 || parsedRisk > 20.0 ->
        "درصد ریسک پیش‌فرض باید بین ۰.۱ تا ۲۰ درصد باشد."
      parsedDailyLoss == null || !parsedDailyLoss.isFinite() || parsedDailyLoss < 0.5 || parsedDailyLoss > 50.0 ->
        "سقف زیان روزانه باید بین ۰.۵ تا ۵۰ درصد باشد."
      parsedMaxTrades == null || parsedMaxTrades !in 1..50 ->
        "حداکثر تعداد معامله روزانه باید بین ۱ تا ۵۰ باشد."
      else -> null
    }

  // Auto-advance splash (Step 0) briefly
  LaunchedEffect(step) {
    if (step == 0) {
      delay(1300)
      if (step == 0) step = 1
    }
  }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(TradePausePalette.DeepNavy, TradePausePalette.DeepNavyElevated)
          )
        )
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 20.dp, vertical = 16.dp),
  ) {
    if (step in 1..8) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "گام ${PersianUtils.formatInt(step, NumeralStyle.PERSIAN)} از ${PersianUtils.formatInt(totalSteps - 1, NumeralStyle.PERSIAN)}",
          style = MaterialTheme.typography.labelMedium,
          color = TradePauseTheme.colors.secondaryText,
        )
        if (step == 7) {
          TextButton(
            onClick = { step = 8 },
            modifier = Modifier.testTag("onboarding_skip_preferences"),
          ) {
            Text("رد شدن از این مرحله")
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      LinearProgressIndicator(
        progress = { step.toFloat() / (totalSteps - 1).toFloat() },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        color = MaterialTheme.colorScheme.primary,
        trackColor = TradePauseTheme.colors.divider,
      )
      Spacer(modifier = Modifier.height(16.dp))
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      AnimatedContent(targetState = step, label = "onboarding_step") { currentStep ->
        when (currentStep) {
          0 -> SplashStep(onTapContinue = { step = 1 })
          1 ->
            InfoSlideStep(
              icon = null,
              showLogo = true,
              title = "به تریدپاز خوش آمدید",
              subtitle = "TradePause • قبل از معامله، مکث کن.",
              body =
                "پیش از هر تصمیم معاملاتی، ذهن خود را بشناسید، ریسک را ارزیابی کنید و آگاهانه تصمیم بگیرید.\n\nتریدپاز یک سیستم هوشمند تحلیل رفتار معامله‌گری است که به شما کمک می‌کند پیش از ورود به معامله مکث کنید، سوگیری‌های شناختی را تشخیص دهید و بر پایه قوانین شخصی خود عمل کنید.",
            )
          2 ->
            InfoSlideStep(
              icon = Icons.Outlined.Psychology,
              title = "هوش رفتاری و شناخت سوگیری‌ها",
              subtitle = "مدیریت ذهن معامله‌گر",
              body =
                "بخش ذهنیت با تکیه بر ۴۵۰ سؤال علمی و ۵۰ مفهوم اقتصاد رفتاری، الگوهای احتمالی مانند ترس از جاماندن (FOMO)، معامله انتقامی، زیان‌گریزی و اعتمادبه‌نفس بیش‌ازحد را بدون برچسب‌زنی تشخیص بالینی پایش می‌کند.",
            )
          3 ->
            InfoSlideStep(
              icon = Icons.Outlined.Shield,
              title = "انضباط معاملاتی و محافظ معامله",
              subtitle = "قانون اساسی معامله‌گر + ماشین‌حساب ریسک",
              body =
                "قوانین شخصی خود را بنویسید، پیش از هر معامله با «وکیل شیطان» فرضیه مخالف را بررسی کنید، حجم و ریسک را دقیق محاسبه کنید و برنامه اولیه را در ژورنال با نتیجه واقعی مقایسه کنید.",
            )
          4 ->
            InfoSlideStep(
              icon = Icons.Outlined.School,
              title = "دانشگاه آفلاین و آزمایشگاه تصمیم",
              subtitle = "The Human Mind • Understand Yourself. Understand the Market.",
              body =
                "۵۰ مقاله ساختارمند بر پایه آثار دنیل کانمن، نسیم طالب، آنی دوک و پژوهش‌های آکادمیک به همراه ۱۰۰ سناریوی تعاملی تصمیم‌گیری در اختیار شماست تا کیفیت فرآیند تصمیم‌گیری خود را تمرین کنید.",
            )
          5 ->
            InfoSlideStep(
              icon = Icons.Outlined.Lock,
              title = "حریم خصوصی کامل و معماری ۱۰۰٪ آفلاین",
              subtitle = "مالکیت کامل داده‌ها روی دستگاه شما",
              body =
                "• بدون ثبت‌نام و بدون ایجاد حساب کاربری\n• بدون نیاز به اینترنت و بدون سرور ابری\n• بدون ارسال اطلاعات مالی یا رفتاری به هوش مصنوعی خارجی\n• تمام داده‌ها روی همین دستگاه ذخیره می‌شوند و پشتیبان‌گیری JSON کاملاً در اختیار شماست.",
            )
          6 ->
            LegalAcceptanceStep(
              termsAccepted = termsAccepted,
              privacyAccepted = privacyAccepted,
              disclaimerAccepted = disclaimerAccepted,
              onToggleTerms = { termsAccepted = it },
              onTogglePrivacy = { privacyAccepted = it },
              onToggleDisclaimer = { disclaimerAccepted = it },
              onOpenDoc = { title, body ->
                openLegalDialogTitle = title
                openLegalDialogBody = body
              },
            )
          7 ->
            PreferencesStep(
              selectedMarket = selectedMarket,
              onSelectMarket = { selectedMarket = it },
              selectedExperience = selectedExperience,
              onSelectExperience = { selectedExperience = it },
              selectedStyle = selectedStyle,
              onSelectStyle = { selectedStyle = it },
            )
          8 ->
            TradingConfigStep(
              baseCurrency = baseCurrency,
              onCurrencyChange = { baseCurrency = it },
              balanceInput = balanceInput,
              onBalanceChange = { balanceInput = it },
              riskPctInput = riskPctInput,
              onRiskPctChange = { riskPctInput = it },
              dailyLossInput = dailyLossInput,
              onDailyLossChange = { dailyLossInput = it },
              maxDailyTradesInput = maxDailyTradesInput,
              onMaxDailyTradesChange = { maxDailyTradesInput = it },
              preferredMarket = selectedMarket,
              onMarketChange = { selectedMarket = it },
              dailyReminder = dailyReminder,
              onDailyReminderChange = { toggleReminderWithPermission("DAILY", it) },
              disciplineReminder = disciplineReminder,
              onDisciplineReminderChange = { toggleReminderWithPermission("DISCIPLINE", it) },
              validationError = step8ValidationError,
              reminderNote = reminderPermissionNote,
            )
          9 -> CompletionStep()
        }
      }
    }

    if (step > 0) {
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (step in 2..9) {
          OutlinedButton(
            onClick = { step -= 1 },
            modifier = Modifier.weight(1f).height(50.dp).testTag("onboarding_back_button"),
          ) {
            Text("قبلی")
          }
        }

        val canProceed =
          when (step) {
            6 -> termsAccepted && privacyAccepted && disclaimerAccepted
            8 -> step8ValidationError == null
            else -> true
          }

        Button(
          onClick = {
            if (step < 9) {
              step += 1
            } else if (!isSaving && step8ValidationError == null) {
              isSaving = true
              scope.launch {
                repository.completeOnboardingAndSeedDefaults(
                  market = selectedMarket,
                  experience = selectedExperience,
                  style = selectedStyle,
                  baseCurrency = baseCurrency,
                  defaultBalance = parsedBalance,
                  defaultRiskPercent = parsedRisk ?: 1.0,
                  dailyMaxLossPercent = parsedDailyLoss ?: 3.0,
                  maxDailyTrades = parsedMaxTrades ?: 3,
                  dailyReflectionReminder = dailyReminder,
                  weeklyReviewReminder = false,
                  learningReminder = false,
                  disciplineReminder = disciplineReminder,
                )
                onCompleted()
              }
            }
          },
          enabled = canProceed && !isSaving,
          modifier =
            Modifier.weight(2f)
              .height(50.dp)
              .testTag(if (step == 9) "onboarding_enter_app_button" else "onboarding_next_button"),
        ) {
          Text(
            text =
              when (step) {
                6 -> if (canProceed) "تأیید و ادامه" else "هر ۳ مورد را تأیید کنید"
                8 -> if (canProceed) "ادامه" else "مقادیر معتبر وارد کنید"
                9 -> stringResource(id = R.string.onboarding_enter_btn)
                else -> "ادامه"
              }
          )
        }
      }
    }
  }

  if (openLegalDialogTitle != null) {
    AlertDialog(
      onDismissRequest = { openLegalDialogTitle = null },
      containerColor = TradePauseTheme.colors.cardSurface,
      title = { Text(openLegalDialogTitle!!, style = MaterialTheme.typography.titleLarge) },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          Text(
            text = openLegalDialogBody,
            style = MaterialTheme.typography.bodyMedium,
            color = TradePauseTheme.colors.secondaryText,
          )
        }
      },
      confirmButton = {
        Button(onClick = { openLegalDialogTitle = null }) { Text("بستن") }
      },
    )
  }
}

@Composable
private fun SplashStep(onTapContinue: () -> Unit) {
  val scale = remember { Animatable(0.85f) }
  val alpha = remember { Animatable(0f) }
  LaunchedEffect(Unit) {
    launch { scale.animateTo(1f, tween(600)) }
    launch { alpha.animateTo(1f, tween(600)) }
  }
  Box(
    modifier = Modifier.fillMaxSize().clickable { onTapContinue() }.testTag("onboarding_splash"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.scale(scale.value).alpha(alpha.value),
    ) {
      TradePauseBrandLogo(size = 108.dp)
      Spacer(modifier = Modifier.height(20.dp))
      Text(
        text = "تریدپاز",
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = "TradePause",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = "قبل از معامله، مکث کن.",
        style = MaterialTheme.typography.bodyLarge,
        color = TradePausePalette.Amber,
      )
    }
  }
}

@Composable
private fun InfoSlideStep(
  icon: ImageVector?,
  showLogo: Boolean = false,
  title: String,
  subtitle: String,
  body: String,
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (showLogo) {
      TradePauseBrandLogo(size = 88.dp)
    } else if (icon != null) {
      Box(
        modifier =
          Modifier.size(80.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(40.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(24.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.headlineMedium,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(20.dp))
    TradePauseCard {
      Text(
        text = body,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun LegalAcceptanceStep(
  termsAccepted: Boolean,
  privacyAccepted: Boolean,
  disclaimerAccepted: Boolean,
  onToggleTerms: (Boolean) -> Unit,
  onTogglePrivacy: (Boolean) -> Unit,
  onToggleDisclaimer: (Boolean) -> Unit,
  onOpenDoc: (String, String) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("شرایط استفاده و شفافیت قانونی", style = MaterialTheme.typography.headlineMedium)
    Text(
      text = "برای ادامه، لطفاً هر سه سند را مطالعه و به‌صورت جداگانه تأیید کنید. نسخه و زمان تأیید به‌صورت محلی ذخیره می‌شود.",
      style = MaterialTheme.typography.bodyMedium,
      color = TradePauseTheme.colors.secondaryText,
    )

    LegalCheckRow(
      title = "شرایط استفاده از تریدپاز (نسخه ۱.۰)",
      checked = termsAccepted,
      onCheckedChange = onToggleTerms,
      onReadClick = { onOpenDoc("شرایط استفاده", LegalDocumentTexts.TERMS_OF_USE) },
      testTag = "legal_checkbox_terms",
    )
    LegalCheckRow(
      title = "سیاست حریم خصوصی آفلاین (نسخه ۱.۰)",
      checked = privacyAccepted,
      onCheckedChange = onTogglePrivacy,
      onReadClick = { onOpenDoc("سیاست حریم خصوصی", LegalDocumentTexts.PRIVACY_POLICY) },
      testTag = "legal_checkbox_privacy",
    )
    LegalCheckRow(
      title = "سلب مسئولیت مالی و عدم مشاوره سرمایه‌گذاری (نسخه ۱.۰)",
      checked = disclaimerAccepted,
      onCheckedChange = onToggleDisclaimer,
      onReadClick = { onOpenDoc("سلب مسئولیت مالی", LegalDocumentTexts.FINANCIAL_DISCLAIMER) },
      testTag = "legal_checkbox_disclaimer",
    )
  }
}

@Composable
private fun LegalCheckRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  onReadClick: () -> Unit,
  testTag: String,
) {
  TradePauseCard {
    Row(
      modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier.testTag(testTag),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        TextButton(onClick = onReadClick) {
          Text("مطالعه متن کامل")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferencesStep(
  selectedMarket: String,
  onSelectMarket: (String) -> Unit,
  selectedExperience: String,
  onSelectExperience: (String) -> Unit,
  selectedStyle: String,
  onSelectStyle: (String) -> Unit,
) {
  val markets = listOf("رمزارز", "فارکس", "بورس", "چند بازار", "سایر")
  val experiences = listOf("مبتدی", "متوسط", "پیشرفته")
  val styles =
    listOf(
      "اسکالپینگ",
      "معامله روزانه (Day Trading)",
      "نوسان‌گیری (Swing)",
      "پوزیشن تریدینگ",
      "سرمایه‌گذاری بلندمدت",
      "سایر",
    )

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("تنظیم ترجیحات اولیه", style = MaterialTheme.typography.headlineMedium)
    Text(
      text = "این اطلاعات برای تطبیق پرسش‌های رفتاری و محاسبات اولیه روی همین دستگاه استفاده می‌شوند.",
      style = MaterialTheme.typography.bodySmall,
      color = TradePauseTheme.colors.secondaryText,
    )

    TradePauseCard {
      Text("بازار معاملاتی اصلی", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        markets.forEach { m ->
          FilterChip(selected = selectedMarket == m, onClick = { onSelectMarket(m) }, label = { Text(m) })
        }
      }
    }

    TradePauseCard {
      Text("سطح تجربه معاملاتی", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        experiences.forEach { e ->
          FilterChip(selected = selectedExperience == e, onClick = { onSelectExperience(e) }, label = { Text(e) })
        }
      }
    }

    TradePauseCard {
      Text("سبک معاملاتی ترجیحی", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        styles.forEach { s ->
          FilterChip(selected = selectedStyle == s, onClick = { onSelectStyle(s) }, label = { Text(s) })
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradingConfigStep(
  baseCurrency: String,
  onCurrencyChange: (String) -> Unit,
  balanceInput: String,
  onBalanceChange: (String) -> Unit,
  riskPctInput: String,
  onRiskPctChange: (String) -> Unit,
  dailyLossInput: String,
  onDailyLossChange: (String) -> Unit,
  maxDailyTradesInput: String,
  onMaxDailyTradesChange: (String) -> Unit,
  preferredMarket: String,
  onMarketChange: (String) -> Unit,
  dailyReminder: Boolean,
  onDailyReminderChange: (Boolean) -> Unit,
  disciplineReminder: Boolean,
  onDisciplineReminderChange: (Boolean) -> Unit,
  validationError: String? = null,
  reminderNote: String? = null,
) {
  val currencies = listOf("USDT", "USD", "IRT", "EUR")
  val markets = listOf("رمزارز", "فارکس", "بورس", "چند بازار")
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("پیکربندی اولیه مدیریت ریسک", style = MaterialTheme.typography.headlineMedium)
    Text(
      text = "وارد کردن موجودی حساب کاملاً اختیاری است و در هر زمان از تنظیمات قابل تغییر است.",
      style = MaterialTheme.typography.bodySmall,
      color = TradePauseTheme.colors.secondaryText,
    )

    TradePauseCard {
      Text("ارز پایه حساب", style = MaterialTheme.typography.titleSmall)
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        currencies.forEach { c ->
          FilterChip(selected = baseCurrency == c, onClick = { onCurrencyChange(c) }, label = { Text(c) })
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = balanceInput,
        onValueChange = onBalanceChange,
        label = { Text("موجودی پیش‌فرض حساب (اختیاری)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = riskPctInput,
          onValueChange = onRiskPctChange,
          label = { Text("درصد ریسک پیش‌فرض") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = dailyLossInput,
          onValueChange = onDailyLossChange,
          label = { Text("سقف زیان روزانه (٪)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = maxDailyTradesInput,
        onValueChange = onMaxDailyTradesChange,
        label = { Text("حداکثر تعداد معامله روزانه") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      validationError?.let { err ->
        Spacer(modifier = Modifier.height(8.dp))
        Text(err, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.danger)
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text("بازار ترجیحی", style = MaterialTheme.typography.titleSmall)
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        markets.forEach { m ->
          FilterChip(selected = preferredMarket == m, onClick = { onMarketChange(m) }, label = { Text(m) })
        }
      }
    }

    TradePauseCard {
      Text("یادآورهای محلی اختیاری", style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("یادآور بازبینی روزانه", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = dailyReminder, onCheckedChange = onDailyReminderChange)
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("یادآور انضباط معاملاتی", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = disciplineReminder, onCheckedChange = onDisciplineReminderChange)
      }
      reminderNote?.let { note ->
        Spacer(modifier = Modifier.height(6.dp))
        Text(note, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.warning)
      }
    }
  }
}

@Composable
private fun CompletionStep() {
  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier =
        Modifier.size(88.dp)
          .clip(CircleShape)
          .background(TradePauseTheme.colors.success.copy(alpha = 0.16f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Outlined.CheckCircle,
        contentDescription = "تکمیل راه‌اندازی",
        tint = TradePauseTheme.colors.success,
        modifier = Modifier.size(48.dp),
      )
    }
    Spacer(modifier = Modifier.height(24.dp))
    Text(
      text = stringResource(id = R.string.onboarding_finish_title),
      style = MaterialTheme.typography.headlineMedium,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = "پروفایل محلی و قوانین پایه معامله‌گر روی دستگاه شما آماده شدند. می‌توانید این تنظیمات را در هر زمان تغییر دهید.",
      style = MaterialTheme.typography.bodyLarge,
      color = TradePauseTheme.colors.secondaryText,
      textAlign = TextAlign.Center,
    )
  }
}
