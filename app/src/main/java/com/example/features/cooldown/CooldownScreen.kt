package com.example.features.cooldown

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.CooldownRecordEntity
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CooldownScreen(
  container: AppContainer,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val trades by container.repository.tradesFlow.collectAsState(initial = emptyList())
  val activeCooldown by container.repository.activeCooldownFlow.collectAsState(initial = null)
  val cooldowns by container.repository.cooldownsFlow.collectAsState(initial = emptyList())

  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI
  val scope = rememberCoroutineScope()

  var selectedDuration by remember(prefs) { mutableIntStateOf(prefs?.defaultCooldownMinutes ?: 30) }
  var selectedTrigger by remember { mutableStateOf("ضرر پیاپی یا فشار هیجانی") }

  var whatHappened by remember { mutableStateOf("") }
  var triggerReaction by remember { mutableStateOf("") }
  var ruleViolated by remember { mutableStateOf("") }
  var improvementPlan by remember { mutableStateOf("") }

  var remainingSec by remember { mutableLongStateOf(0L) }
  LaunchedEffect(activeCooldown) {
    val active = activeCooldown
    while (active != null) {
      val left = ((active.targetEndAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
      remainingSec = left
      delay(1000L)
    }
  }

  val tiltReport =
    remember(trades, prefs) {
      container.tiltDetectorEngine.evaluateTilt(
        trades = trades,
        maxConsecutiveLossesThreshold = prefs?.maxConsecutiveLossesAlert ?: 2,
        maxDailyTradesThreshold = prefs?.maxDailyTrades ?: 3,
        defaultCooldownMinutes = prefs?.defaultCooldownMinutes ?: 30,
      )
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "تشخیص تیلت و دوره آرام‌سازی",
        subtitle = "مکث آگاهانه پس از فشار معاملاتی",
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
      // 13.1 Tilt Detector
      TradePauseCard(
        borderColor =
          if (tiltReport.hasTiltWarning) TradePauseTheme.colors.warning else TradePauseTheme.colors.success,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("وضعیت تشخیصگر تیلت (Tilt Detector)", style = MaterialTheme.typography.titleMedium)
          StatusBadge(
            text = if (tiltReport.hasTiltWarning) "نیازمند مکث" else "عادی",
            color = if (tiltReport.hasTiltWarning) TradePauseTheme.colors.warning else TradePauseTheme.colors.success,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(tiltReport.summaryText, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        tiltReport.signals.forEach { sig ->
          Spacer(modifier = Modifier.height(8.dp))
          Text("• ${sig.title} (${sig.severityLevel})", style = MaterialTheme.typography.titleSmall, color = TradePauseTheme.colors.warning)
          Text(sig.evidenceDescription, style = MaterialTheme.typography.bodySmall)
        }
      }

      // 13.2 Active Cooldown or Start Cooldown
      val active = activeCooldown
      if (active != null) {
        TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
          Text("دوره آرام‌سازی فعال", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = PersianUtils.formatDurationSeconds(remainingSec, numeralStyle),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          Text("محرک ثبت‌شده: ${active.trigger}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
          Spacer(modifier = Modifier.height(10.dp))

          // 13.3 Post-cooldown Reflection Exercise
          Text("تمرین بازاندیشی (Reflection)", style = MaterialTheme.typography.titleSmall)
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(
            value = whatHappened,
            onValueChange = { whatHappened = it },
            label = { Text("چه اتفاقی افتاد؟") },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(
            value = triggerReaction,
            onValueChange = { triggerReaction = it },
            label = { Text("چه چیزی باعث این واکنش شد؟") },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(
            value = ruleViolated,
            onValueChange = { ruleViolated = it },
            label = { Text("آیا قانون شخصی نقض شد؟") },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(
            value = improvementPlan,
            onValueChange = { improvementPlan = it },
            label = { Text("در موقعیت مشابه بعدی چه کار متفاوتی می‌کنید؟") },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                scope.launch {
                  container.repository.upsertCooldown(
                    active.copy(
                      endedAt = System.currentTimeMillis(),
                      status = "CANCELLED",
                      whatHappened = whatHappened,
                      triggerReaction = triggerReaction,
                      ruleViolated = ruleViolated,
                      improvementPlan = improvementPlan,
                    ),
                    activityTitle = "توقف دستی دوره آرام‌سازی",
                  )
                }
              },
              modifier = Modifier.weight(1f),
            ) {
              Text("لغو مکث")
            }
            Button(
              onClick = {
                scope.launch {
                  container.repository.upsertCooldown(
                    active.copy(
                      endedAt = System.currentTimeMillis(),
                      status = "COMPLETED",
                      whatHappened = whatHappened,
                      triggerReaction = triggerReaction,
                      ruleViolated = ruleViolated,
                      improvementPlan = improvementPlan,
                    ),
                    activityTitle = "تکمیل دوره آرام‌سازی و بازاندیشی",
                  )
                  whatHappened = ""
                  triggerReaction = ""
                  ruleViolated = ""
                  improvementPlan = ""
                }
              },
              modifier = Modifier.weight(1.5f).testTag("complete_cooldown_button"),
            ) {
              Text("ثبت بازاندیشی و پایان")
            }
          }
        }
      } else {
        TradePauseCard {
          Text("شروع دوره آرام‌سازی اختیاری", style = MaterialTheme.typography.titleMedium)
          Text(
            "تریدپاز هرگز به کارگزار یا برنامه‌های دیگر دخالت نمی‌کند؛ این زمان‌سنج یک تعهد شخصی برای بازگرداندن تمرکز شماست.",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text("مدت زمان مکث (دقیقه):", style = MaterialTheme.typography.titleSmall)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 60, 120).forEach { mins ->
              FilterChip(
                selected = selectedDuration == mins,
                onClick = { selectedDuration = mins },
                label = { Text("${PersianUtils.formatInt(mins, numeralStyle)} دقیقه") },
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = selectedTrigger,
            onValueChange = { selectedTrigger = it },
            label = { Text("دلیل یا محرک شروع مکث") },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = {
              scope.launch {
                val now = System.currentTimeMillis()
                container.repository.upsertCooldown(
                  CooldownRecordEntity(
                    id = UUID.randomUUID().toString(),
                    startedAt = now,
                    targetEndAt = now + selectedDuration * 60_000L,
                    durationMinutes = selectedDuration,
                    trigger = selectedTrigger.ifBlank { "نیاز به بازیابی تمرکز" },
                    status = "ACTIVE",
                  ),
                  activityTitle = "شروع دوره آرام‌سازی ($selectedDuration دقیقه)",
                )
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("start_cooldown_button"),
          ) {
            Text("شروع شمارش معکوس مکث")
          }
        }
      }

      // Past cooldowns
      val past = cooldowns.filter { it.status != "ACTIVE" }
      if (past.isNotEmpty()) {
        Text("تاریخچه دوره‌های آرام‌سازی", style = MaterialTheme.typography.titleMedium)
        past.take(10).forEach { c ->
          TradePauseCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(c.trigger, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
              StatusBadge(
                text = if (c.status == "COMPLETED") "تکمیل‌شده" else "لغوشده",
                color = if (c.status == "COMPLETED") TradePauseTheme.colors.success else TradePauseTheme.colors.disabled,
              )
            }
            Text(
              PersianUtils.formatDate(c.startedAt, calendarPref, numeralStyle, includeTime = true),
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            if (c.improvementPlan.isNotBlank()) {
              Spacer(modifier = Modifier.height(4.dp))
              Text("برنامه بهبود: ${c.improvementPlan}", style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }
    }
  }
}
