package com.example.features.legal

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.content.SourceReference
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.LegalAcceptanceEntity
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseBrandLogo
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar

object LegalDocumentTexts {
  const val PRIVACY_POLICY =
    """سیاست حریم خصوصی تریدپاز (TradePause) — نسخه ۱.۱

۱. معماری کاملاً آفلاین: تریدپاز بدون نیاز به ثبت‌نام، بدون ایجاد حساب کاربری و بدون اتصال به سرورهای ابری کار می‌کند.
۲. ذخیره‌سازی محلی: تمام داده‌های شما از جمله ژورنال معاملات، قوانین شخصی، نتایج خودارزیابی‌ها، تصاویر پیوست‌شده و پیشرفت یادگیری صرفاً در حافظه داخلی همین دستگاه ذخیره می‌شوند.
۳. غیرفعال بودن پشتیبان ابری سیستم‌عامل: قابلیت Auto Backup / Cloud Backup اندروید در این برنامه به‌طور صریح غیرفعال است تا داده‌های خصوصی شما به‌صورت خودکار به فضای ابری منتقل نشوند.
۴. عدم ارسال داده به خارج: تریدپاز هیچ اطلاعات مالی، رفتاری یا هویتی را به سرور خارجی، سرویس تحلیل ابری یا هوش مصنوعی آنلاین ارسال نمی‌کند و یادآورهای اختیاری نیز صرفاً به‌صورت محلی روی همین دستگاه زمان‌بندی می‌شوند.
۵. کنترل فایل پشتیبان: فایل‌های پشتیبان JSON فقط به دستور مستقیم شما و در مسیری که خودتان انتخاب می‌کنید ذخیره می‌شوند.
۶. حذف و بازنشانی: با پاک کردن داده‌های برنامه یا حذف نصب اپلیکیشن، اطلاعات محلی از بین می‌روند مگر آنکه پیش‌تر فایل پشتیبان تهیه کرده باشید.
۷. مجوزهای حداقلی: انتخاب تصاویر نمودار از طریق Photo Picker و پشتیبان‌گیری از طریق Storage Access Framework بدون نیاز به مجوز دسترسی گسترده به حافظه انجام می‌شوند؛ مجوز اعلان نیز فقط در صورت فعال‌سازی یادآورهای محلی درخواست می‌شود."""

  const val TERMS_OF_USE =
    """شرایط استفاده از تریدپاز (TradePause) — نسخه ۱.۰

۱. کاربری آموزشی و تحلیلی: تریدپاز ابزاری برای ثبت شخصی معاملات، آگاهی از سوگیری‌های شناختی، محاسبه برآوردی ریسک و مرور انضباط معاملاتی است.
۲. مسئولیت کاربر: تمام تصمیم‌های ورود یا خروج از بازار و همچنین صحت داده‌های واردشده در ماشین‌حساب ریسک و ژورنال تماماً بر عهده خود کاربر است.
۳. عدم جایگزینی تشخیص تخصصی: نتایج پرسش‌نامه‌های رفتاری صرفاً بازخورد خودارزیابی محصول هستند و به هیچ وجه تشخیص بالینی، روان‌درمانی یا مشاوره پزشکی محسوب نمی‌شوند.
۴. حفظ سوابق: به دلیل نبود سرور ابری، مسئولیت تهیه نسخه پشتیبان دوره‌ای به عهده کاربر است."""

  const val FINANCIAL_DISCLAIMER =
    """سلب مسئولیت مالی و سرمایه‌گذاری — نسخه ۱.۰

تریدپاز (TradePause):
• مشاوره سرمایه‌گذاری یا مالی ارائه نمی‌دهد.
• سیگنال خرید یا فروش صادر نمی‌کند.
• هیچ سودی را تضمین نمی‌کند و حرکت قیمت بازارها را پیش‌بینی نمی‌نماید.
• جایگزین تحلیل مستقل و قضاوت شخصی معامله‌گر نیست.
• تشخیص روان‌شناختی بالینی ارائه نمی‌دهد.

توجه: تمام خروجی‌های ماشین‌حساب ریسک، نسبت R:R و تحلیل‌های «چه می‌شد اگر» بر اساس فرمول‌های خطی، مفروضات ساده و داده‌های واردشده توسط خود کاربر است و در بازارهای واقعی اسلیپیج، کارمزد و مشخصات قرارداد کارگزار می‌تواند متفاوت باشد."""
}

@Composable
fun AboutScreen(
  appVersion: String,
  contentVersion: String,
  onBack: () -> Unit,
) {
  Scaffold(
    topBar = { TradePauseTopBar(title = "درباره تریدپاز", onBackClick = onBack) }
  ) { padding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      TradePauseBrandLogo(size = 84.dp)
      Text("تریدپاز • TradePause", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Behavioral Trading Intelligence",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        "قبل از معامله، مکث کن.",
        style = MaterialTheme.typography.bodyLarge,
        color = TradePauseTheme.colors.warning,
      )
      TradePauseCard {
        Text(
          text =
            "تریدپاز یک ابزار تحلیلی و آموزشی کاملاً آفلاین برای افزایش آگاهی از رفتار معامله‌گری، کنترل سوگیری‌های شناختی، مدیریت ریسک و پایش انضباط شخصی است. این اپلیکیشن سیگنال معاملاتی، کارگزاری یا صرافی نیست.",
          style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          "نسخه اپلیکیشن: $appVersion",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Text(
          "نسخه بسته محتوای علمی: $contentVersion",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
      }
    }
  }
}

@Composable
fun LegalDocumentScreen(
  title: String,
  body: String,
  acceptance: LegalAcceptanceEntity?,
  calendarPref: CalendarPreference,
  numeralStyle: NumeralStyle,
  isDisclaimerWarning: Boolean = false,
  onBack: () -> Unit,
) {
  Scaffold(topBar = { TradePauseTopBar(title = title, onBackClick = onBack) }) { padding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (isDisclaimerWarning) {
        TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = TradePauseTheme.colors.warning)
            Text("اطلاعیه مهم مالی و رفتاری", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.warning)
          }
        }
      }
      if (acceptance != null && acceptance.accepted) {
        TradePauseCard {
          Text(
            text =
              "وضعیت: تأییدشده (نسخه ${acceptance.documentVersion}) در تاریخ ${
                PersianUtils.formatDate(acceptance.acceptedAt, calendarPref, numeralStyle, includeTime = true)
              }",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.success,
          )
        }
      }
      TradePauseCard {
        Text(text = body, style = MaterialTheme.typography.bodyLarge)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScientificSourcesScreen(
  sources: List<SourceReference>,
  onBack: () -> Unit,
) {
  var selectedType by remember { mutableStateOf("همه") }
  val types = listOf("همه") + sources.map { it.type }.distinct()
  val filtered = if (selectedType == "همه") sources else sources.filter { it.type == selectedType }

  Scaffold(topBar = { TradePauseTopBar(title = "منابع علمی و کتاب‌ها", onBackClick = onBack) }) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Spacer(modifier = Modifier.height(4.dp))
        TradePauseCard {
          Text(
            "سطح‌بندی شفاف شواهد",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            "در تریدپاز، مقالات پژوهشی داوری‌شده، مرورهای علمی، کتاب‌های تخصصی و کتاب‌های کاربردی معامله‌گری با برچسب مجزا معرفی شده‌اند تا سطح اتکای علمی هر منبع روشن باشد.",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            types.forEach { t ->
              FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(t) })
            }
          }
        }
      }

      items(filtered, key = { it.sourceId }) { src ->
        val badgeColor =
          when (src.type) {
            "مقاله پژوهشی" -> TradePauseTheme.colors.success
            "مرور علمی" -> TradePauseTheme.colors.info
            "کتاب" -> TradePauseTheme.colors.cognitivePurple
            else -> TradePauseTheme.colors.warning
          }
        TradePauseCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(src.sourceId, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            StatusBadge(text = src.type, color = badgeColor)
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(src.title, style = MaterialTheme.typography.titleMedium)
          Text(
            "${src.authors} (${src.year})",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          if (src.details.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(src.details, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text("دامنه کاربرد: ${src.scopeFa}", style = MaterialTheme.typography.bodySmall)
        }
      }
      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }
}

@Composable
fun FaqScreen(onBack: () -> Unit) {
  val itemsList =
    remember {
      listOf(
        "آیا تریدپاز به اینترنت نیاز دارد؟" to
          "خیر. تمام پایگاه داده، محتوای آموزشی ۵۰ مفهوم، ۴۵۰ سؤال خودارزیابی، ۲۰۰ سناریوی تصمیم‌گیری (۶۵۰ مورد فعال ارزیابی)، ماشین‌حساب ریسک و تحلیل ژورنال به‌صورت ۱۰۰٪ آفلاین روی گوشی شما اجرا می‌شوند.",
        "آیا برای استفاده باید ثبت‌نام کنم؟" to
          "خیر. هیچ ثبت‌نام، ایمیل، شماره تماس یا حساب کاربری ابری وجود ندارد.",
        "اطلاعات معاملات من کجا ذخیره می‌شود؟" to
          "تمام اطلاعات در پایگاه داده محلی Room و تنظیمات داخلی امن دستگاه شما نگهداری می‌شوند.",
        "چگونه از اطلاعاتم پشتیبان بگیرم؟" to
          "از بخش تنظیمات > پشتیبان‌گیری و بازیابی می‌توانید یک فایل JSON شامل معاملات، قوانین، آزمون‌ها و تصاویر پیوست را در مسیر دلخواه ذخیره کنید.",
        "آیا تریدپاز سیگنال خریدوفروش می‌دهد؟" to
          "خیر. تریدپاز مشاور سرمایه‌گذاری نیست و هرگز سیگنال ورود/خروج یا پیش‌بینی قیمت ارائه نمی‌دهد.",
        "امتیاز رفتاری چگونه محاسبه می‌شود؟" to
          "امتیاز انضباط رفتاری (۰ تا ۱۰۰) فقط زمانی که داده کافی داشته باشید، با ترکیب شفاف نتایج خودارزیابی، پایبندی به قوانین در ژورنال و انضباط حد ضرر محاسبه می‌شود.",
        "آیا می‌توانم اطلاعات را به گوشی دیگری منتقل کنم؟" to
          "بله. کافی است فایل پشتیبان JSON را در گوشی اول صادر کرده و در گوشی دوم از بخش بازیابی وارد کنید.",
        "چگونه اطلاعات برنامه را حذف کنم؟" to
          "از تنظیمات > مدیریت داده‌ها > بازنشانی کامل اطلاعات برنامه می‌توانید تمام داده‌های محلی را پاک کنید.",
      )
    }

  Scaffold(topBar = { TradePauseTopBar(title = "پرسش‌های متداول (FAQ)", onBackClick = onBack) }) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(itemsList) { (q, a) ->
        var expanded by remember { mutableStateOf(false) }
        TradePauseCard(onClick = { expanded = !expanded }) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(q, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(
              imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
              contentDescription = null,
            )
          }
          if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(a, style = MaterialTheme.typography.bodyMedium, color = TradePauseTheme.colors.secondaryText)
          }
        }
      }
    }
  }
}

@Composable
fun SupportScreen(
  configuredSupportEmail: String,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  var subject by remember { mutableStateOf("") }
  var message by remember { mutableStateOf("") }
  var statusInfo by remember { mutableStateOf<String?>(null) }

  Scaffold(topBar = { TradePauseTopBar(title = "پشتیبانی و بازخورد", onBackClick = onBack) }) { padding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TradePauseCard {
        Text("گزارش خطا یا ارسال بازخورد", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text =
            "هسته تریدپاز کاملاً آفلاین است. در صورت تمایل به ارسال ایمیل پشتیبانی، اپلیکیشن ایمیل دستگاه شما باز می‌شود و این اقدام به انتخاب شما انجام شده و ممکن است به اینترنت نیاز داشته باشد.",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (configuredSupportEmail.isBlank()) {
          StatusBadge(
            text = "آدرس ایمیل پشتیبانی در این بیلد پیکربندی نشده است",
            color = TradePauseTheme.colors.warning,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "این نسخه به‌صورت مستقل و آفلاین عرضه شده است و نشانی ایمیل پشتیبانی در پیکربندی فعلی ثبت نشده است.",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        } else {
          Text("نشانی پشتیبانی: $configuredSupportEmail", style = MaterialTheme.typography.labelLarge)
        }
      }

      TradePauseCard {
        OutlinedTextField(
          value = subject,
          onValueChange = { subject = it },
          label = { Text("موضوع بازخورد یا گزارش مشکل") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = message,
          onValueChange = { message = it },
          label = { Text("توضیحات") },
          minLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = {
            if (configuredSupportEmail.isBlank()) {
              statusInfo = "نشانی ایمیل پشتیبانی پیکربندی نشده است؛ متن شما تنها در این صفحه نمایش داده می‌شود."
            } else {
              val intent =
                Intent(Intent.ACTION_SENDTO).apply {
                  data = Uri.parse("mailto:$configuredSupportEmail")
                  putExtra(Intent.EXTRA_SUBJECT, subject.ifBlank { "بازخورد تریدپاز" })
                  putExtra(Intent.EXTRA_TEXT, message)
                }
              runCatching { context.startActivity(intent) }.onFailure {
                statusInfo = "برنامه ایمیل در دستگاه یافت نشد."
              }
            }
          },
          enabled = configuredSupportEmail.isNotBlank() && message.isNotBlank(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Outlined.Email, contentDescription = null)
          Spacer(modifier = Modifier.padding(horizontal = 4.dp))
          Text("باز کردن اپلیکیشن ایمیل (نیازمند اینترنت)")
        }
        statusInfo?.let {
          Spacer(modifier = Modifier.height(8.dp))
          Text(it, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.warning)
        }
      }
    }
  }
}
