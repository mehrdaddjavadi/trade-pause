package com.example.features.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.PersianUtils
import com.example.data.entities.RuleAdherenceStatus
import com.example.domain.engines.AnalyticsPeriod
import com.example.ui.components.DisciplineScoreGauge
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  container: AppContainer,
  onNavigateTradeGuard: () -> Unit,
  onNavigateAddTrade: () -> Unit,
  onNavigateRiskLab: () -> Unit,
  onNavigateMindset: () -> Unit,
  onNavigateAnalytics: () -> Unit,
  onNavigateKnowledge: () -> Unit,
  onNavigateCooldown: () -> Unit,
  onNavigateSettings: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val assessments by container.repository.assessmentsFlow.collectAsState(initial = emptyList())
  val answers by container.repository.allAnswersFlow.collectAsState(initial = emptyList())
  val indicators by container.repository.allIndicatorsFlow.collectAsState(initial = emptyList())
  val trades by container.repository.tradesFlow.collectAsState(initial = emptyList())
  val activeCooldown by container.repository.activeCooldownFlow.collectAsState(initial = null)
  val activities by container.repository.activitiesFlow.collectAsState(initial = emptyList())

  val currentPrefs = prefs
  val numeralStyle = currentPrefs?.numeralStyle ?: com.example.core.localization.NumeralStyle.PERSIAN
  val calendarPref = currentPrefs?.calendarPreference ?: com.example.core.localization.CalendarPreference.SHAMSI
  val defaultRiskPct = currentPrefs?.defaultRiskPercent ?: 1.0

  val scoreSummary =
    remember(assessments, answers, trades, defaultRiskPct) {
      container.scoringEngine.computeDisciplineScore(assessments, answers, trades, defaultRiskPct)
    }

  val dimensions =
    remember(answers, trades, defaultRiskPct) {
      container.scoringEngine.computeDimensionProfiles(answers, trades, defaultRiskPct)
    }

  val tiltReport =
    remember(trades, currentPrefs) {
      container.tiltDetectorEngine.evaluateTilt(
        trades = trades,
        maxConsecutiveLossesThreshold = currentPrefs?.maxConsecutiveLossesAlert ?: 2,
        maxDailyTradesThreshold = currentPrefs?.maxDailyTrades ?: 3,
        defaultCooldownMinutes = currentPrefs?.defaultCooldownMinutes ?: 30,
      )
    }

  var overviewPeriod by remember { mutableStateOf(AnalyticsPeriod.WEEKLY) }
  var showScoreInfoDialog by remember { mutableStateOf(false) }

  val filteredTrades =
    remember(trades, overviewPeriod) {
      container.analyticsEngine.filterByPeriod(trades, overviewPeriod)
    }
  val periodReport =
    remember(filteredTrades, overviewPeriod, defaultRiskPct, currentPrefs?.baseCurrency) {
      container.analyticsEngine.computeReport(
        trades = filteredTrades,
        periodLabel = overviewPeriod.labelFa,
        defaultRiskLimitPct = defaultRiskPct,
        expectedBaseCurrency = currentPrefs?.baseCurrency,
      )
    }

  val periodCutoff =
    if (overviewPeriod == AnalyticsPeriod.WEEKLY) System.currentTimeMillis() - 7L * 24L * 3600_000L
    else System.currentTimeMillis() - 30L * 24L * 3600_000L
  val periodAssessmentsCount =
    assessments.count { it.status == "COMPLETED" && (it.completedAt ?: it.startedAt) >= periodCutoff }
  val topObservedBiases =
    remember(indicators) {
      indicators
        .filter { it.score >= 45.0 }
        .groupBy { it.conceptId }
        .mapValues { (_, list) -> list.maxOf { it.score } }
        .entries
        .sortedByDescending { it.value }
        .take(3)
        .mapNotNull { entry ->
          val title = container.contentRepository.getConceptById(entry.key)?.titleFa ?: return@mapNotNull null
          "$title (${PersianUtils.formatPercent(entry.value, 0, numeralStyle)})"
        }
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "تریدپاز",
        subtitle = "قبل از معامله، مکث کن.",
        onSettingsClick = onNavigateSettings,
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Active Cooldown or Tilt Alert Banner
      if (activeCooldown != null || tiltReport.hasTiltWarning) {
        item {
          val isActive = activeCooldown != null
          TradePauseCard(
            borderColor = if (isActive) MaterialTheme.colorScheme.primary else TradePauseTheme.colors.warning,
            onClick = onNavigateCooldown,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (isActive) Icons.Outlined.PauseCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = if (isActive) MaterialTheme.colorScheme.primary else TradePauseTheme.colors.warning,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isActive) "دوره مکث و آرام‌سازی فعال است" else "هشدار الگوی فشار رفتاری (Tilt)",
                  style = MaterialTheme.typography.titleSmall,
                  color = if (isActive) MaterialTheme.colorScheme.primary else TradePauseTheme.colors.warning,
                )
                Text(
                  text =
                    if (isActive) "برای مشاهده زمان‌سنج و تمرین بازاندیشی ضربه بزنید."
                    else tiltReport.signals.firstOrNull()?.title ?: tiltReport.summaryText,
                  style = MaterialTheme.typography.bodySmall,
                  color = TradePauseTheme.colors.secondaryText,
                )
              }
            }
          }
        }
      }

      // 7.1 Behavioral Discipline Score
      item {
        TradePauseCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("امتیاز انضباط رفتاری", style = MaterialTheme.typography.titleMedium)
              Text(
                text = scoreSummary.periodLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.secondaryText,
              )
            }
            IconButton(
              onClick = { showScoreInfoDialog = true },
              modifier = Modifier.testTag("dashboard_score_info_button"),
            ) {
              Icon(Icons.Outlined.Info, contentDescription = "توضیح محاسبه امتیاز", tint = MaterialTheme.colorScheme.primary)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            DisciplineScoreGauge(
              score = scoreSummary.score,
              numeralStyle = numeralStyle,
              size = 136.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = scoreSummary.statusMessage,
                style = MaterialTheme.typography.titleSmall,
                color =
                  if (scoreSummary.hasSufficientData) MaterialTheme.colorScheme.onSurface
                  else TradePauseTheme.colors.warning,
              )
              Text(
                text =
                  "سوابق مؤثر: ${PersianUtils.formatInt(scoreSummary.contributingAssessments, numeralStyle)} آزمون • ${
                    PersianUtils.formatInt(scoreSummary.contributingTrades, numeralStyle)
                  } معامله",
                style = MaterialTheme.typography.bodySmall,
                color = TradePauseTheme.colors.secondaryText,
              )
              val assessmentLabel =
                scoreSummary.assessmentSubscore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "—"
              val ruleLabel =
                scoreSummary.ruleAdherenceSubscore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "—"
              val riskLabel =
                scoreSummary.riskDisciplineSubscore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "—"
              Text(
                text = "خودارزیابی: $assessmentLabel • قوانین: $ruleLabel • ریسک: $riskLabel",
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.secondaryText,
                modifier = Modifier.testTag("dashboard_score_subscores"),
              )
              if (scoreSummary.dataCoverageMessage.isNotBlank()) {
                Text(
                  text = scoreSummary.dataCoverageMessage,
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (scoreSummary.unknownRiskTrades > 0) TradePauseTheme.colors.warning
                    else TradePauseTheme.colors.secondaryText,
                  modifier = Modifier.testTag("dashboard_data_coverage_text"),
                )
              }
              TextButton(
                onClick = { showScoreInfoDialog = true },
                contentPadding = PaddingValues(0.dp),
              ) {
                Text("جزئیات فرمول و عوامل مؤثر")
              }
            }
          }
        }
      }

      // 7.4 Quick Actions (6 actions)
      item {
        SectionHeader(title = "دسترسی سریع")
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickActionButton(
              label = "شروع بررسی معامله",
              icon = Icons.Outlined.Shield,
              accent = MaterialTheme.colorScheme.primary,
              onClick = onNavigateTradeGuard,
              testTag = "qa_trade_guard",
              modifier = Modifier.weight(1f),
            )
            QuickActionButton(
              label = "ثبت معامله",
              icon = Icons.Outlined.EditNote,
              accent = TradePauseTheme.colors.success,
              onClick = onNavigateAddTrade,
              testTag = "qa_add_trade",
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickActionButton(
              label = "ماشین‌حساب ریسک",
              icon = Icons.Outlined.Calculate,
              accent = TradePauseTheme.colors.info,
              onClick = onNavigateRiskLab,
              testTag = "qa_risk_lab",
              modifier = Modifier.weight(1f),
            )
            QuickActionButton(
              label = "آزمون رفتاری",
              icon = Icons.Outlined.Psychology,
              accent = TradePauseTheme.colors.warning,
              onClick = onNavigateMindset,
              testTag = "qa_mindset",
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickActionButton(
              label = "مرور عملکرد",
              icon = Icons.Outlined.Analytics,
              accent = TradePauseTheme.colors.cognitivePurple,
              onClick = onNavigateAnalytics,
              testTag = "qa_analytics",
              modifier = Modifier.weight(1f),
            )
            QuickActionButton(
              label = "ادامه آموزش",
              icon = Icons.Outlined.School,
              accent = MaterialTheme.colorScheme.primary,
              onClick = onNavigateKnowledge,
              testTag = "qa_knowledge",
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // 7.2 Behavioral Overview (Self-reported vs Observed)
      item {
        SectionHeader(title = "نمای کلی شاخص‌های رفتاری", actionLabel = "پروفایل کامل", onActionClick = onNavigateMindset)
        Spacer(modifier = Modifier.height(6.dp))
        TradePauseCard {
          Text(
            "تفکیک شفاف میان خودارزیابی (پرسش‌نامه) و رفتار مشاهده‌شده در ژورنال",
            style = MaterialTheme.typography.labelSmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          Spacer(modifier = Modifier.height(10.dp))
          val keyDimensions = dimensions.take(6)
          keyDimensions.forEach { d ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(d.dimension.titleFa, style = MaterialTheme.typography.bodyMedium)
                val sourceHint =
                  buildString {
                    if (d.selfReportScore != null) append("خودارزیابی: ${PersianUtils.formatInt(d.selfReportScore, numeralStyle)}٪ ")
                    if (d.observedTradeScore != null) append("ژورنال: ${PersianUtils.formatInt(d.observedTradeScore, numeralStyle)}٪")
                    if (d.selfReportScore == null && d.observedTradeScore == null) append("بدون داده ثبت‌شده")
                  }
                Text(sourceHint, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
              }
              StatusBadge(
                text = if (d.score != null) "${PersianUtils.formatInt(d.score, numeralStyle)}٪" else "—",
                color =
                  when {
                    d.score == null -> TradePauseTheme.colors.disabled
                    d.score >= 70 -> TradePauseTheme.colors.success
                    d.score >= 45 -> TradePauseTheme.colors.warning
                    else -> TradePauseTheme.colors.danger
                  },
              )
            }
          }
        }
      }

      // 7.3 Weekly & Monthly Overview
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("نمای دوره‌ای", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
              selected = overviewPeriod == AnalyticsPeriod.WEEKLY,
              onClick = { overviewPeriod = AnalyticsPeriod.WEEKLY },
              label = { Text("هفتگی") },
            )
            FilterChip(
              selected = overviewPeriod == AnalyticsPeriod.MONTHLY,
              onClick = { overviewPeriod = AnalyticsPeriod.MONTHLY },
              label = { Text("ماهانه") },
            )
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "آزمون‌های تکمیل‌شده",
            value = PersianUtils.formatInt(periodAssessmentsCount, numeralStyle),
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "معاملات ثبت‌شده",
            value = PersianUtils.formatInt(periodReport.totalTrades, numeralStyle),
            accentColor = TradePauseTheme.colors.info,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        val violationsCount =
          filteredTrades.count {
            !it.isDraft && it.resolvedRuleAdherenceStatus() == RuleAdherenceStatus.VIOLATED
          }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "نقض قوانین شخصی",
            value = PersianUtils.formatInt(violationsCount, numeralStyle),
            accentColor = if (violationsCount > 0) TradePauseTheme.colors.danger else TradePauseTheme.colors.success,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "میانگین ریسک هر معامله",
            value =
              periodReport.averageRiskPercent?.let { PersianUtils.formatPercent(it, 1, numeralStyle) } ?: "—",
            accentColor = TradePauseTheme.colors.warning,
            modifier = Modifier.weight(1f),
          )
        }
        if (topObservedBiases.isNotEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          TradePauseCard {
            Text("الگوهای پرتکرار مشاهده‌شده در ارزیابی‌ها", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              topObservedBiases.forEach { label ->
                StatusBadge(text = label, color = TradePauseTheme.colors.warning)
              }
            }
          }
        }
      }

      // 7.5 Recent Activity
      item {
        SectionHeader(title = "فعالیت‌های اخیر")
      }

      if (activities.isEmpty()) {
        item {
          EmptyStateView(
            icon = Icons.Outlined.History,
            title = "هنوز فعالیتی ثبت نشده است",
            description = "با انجام یک آزمون رفتاری، ارزیابی محافظ معامله یا ثبت معامله در ژورنال، سوابق شما اینجا نمایش داده می‌شوند.",
            actionLabel = "شروع اولین آزمون رفتاری",
            onAction = onNavigateMindset,
          )
        }
      } else {
        items(activities.take(8), key = { it.id }) { act ->
          TradePauseCard(contentPadding = PaddingValues(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(act.titleFa, style = MaterialTheme.typography.bodyMedium)
                if (act.metadata.isNotBlank()) {
                  Text(act.metadata, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
                }
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = PersianUtils.formatShortDate(act.timestamp, calendarPref, numeralStyle),
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.secondaryText,
              )
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }

  if (showScoreInfoDialog) {
    AlertDialog(
      onDismissRequest = { showScoreInfoDialog = false },
      containerColor = TradePauseTheme.colors.cardSurface,
      title = { Text("نحوه محاسبه امتیاز انضباط رفتاری", style = MaterialTheme.typography.titleLarge) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(scoreSummary.explanationText, style = MaterialTheme.typography.bodyMedium)
          Text(
            "جزئیات اجزای امتیاز:",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            "• خودارزیابی رفتاری (۴۰٪): ${scoreSummary.assessmentSubscore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "بدون داده"}",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            "• پایبندی به قوانین شخصی (۳۵٪): ${scoreSummary.ruleAdherenceSubscore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "بدون داده"}",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            "• انضباط حد ضرر و ریسک (۲۵٪): ${scoreSummary.riskDisciplineSubscore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "بدون شواهد معتبر"}",
            style = MaterialTheme.typography.bodySmall,
          )
          if (scoreSummary.totalRecordedTrades > 0) {
            Text(
              "پوشش داده ژورنال: ${PersianUtils.formatInt(scoreSummary.evaluatedRiskTrades, numeralStyle)} از ${PersianUtils.formatInt(scoreSummary.totalRecordedTrades, numeralStyle)} معامله با ریسک معتبر (${PersianUtils.formatPercent(scoreSummary.riskDataCoveragePercent, 0, numeralStyle)}) • نامشخص: ${PersianUtils.formatInt(scoreSummary.unknownRiskTrades, numeralStyle)}",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            Text(
              "پایبندی به قوانین: ${PersianUtils.formatInt(scoreSummary.evaluatedRuleTrades, numeralStyle)} معامله ارزیابی‌شده (${PersianUtils.formatInt(scoreSummary.adheredRuleTrades, numeralStyle)} منطبق، ${PersianUtils.formatInt(scoreSummary.violatedRuleTrades, numeralStyle)} نقض) • نامشخص مستثنی‌شده: ${PersianUtils.formatInt(scoreSummary.unknownRuleTrades, numeralStyle)}",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            Text(
              "نرخ رعایت سقف ریسک (در داده‌های معتبر): ${scoreSummary.riskCompliancePercent?.let { PersianUtils.formatPercent(it, 0, numeralStyle) } ?: "نامشخص (شواهد کافی نیست)"}",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
          if (scoreSummary.improvingFactors.isNotEmpty()) {
            Text("عوامل بهبوددهنده:", style = MaterialTheme.typography.titleSmall, color = TradePauseTheme.colors.success)
            scoreSummary.improvingFactors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
          }
          if (scoreSummary.reducingFactors.isNotEmpty()) {
            Text("عوامل کاهنده:", style = MaterialTheme.typography.titleSmall, color = TradePauseTheme.colors.danger)
            scoreSummary.reducingFactors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
          }
        }
      },
      confirmButton = {
        Button(onClick = { showScoreInfoDialog = false }) { Text("متوجه شدم") }
      },
    )
  }
}

@Composable
private fun QuickActionButton(
  label: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  TradePauseCard(
    modifier = modifier.testTag(testTag),
    onClick = onClick,
    contentPadding = PaddingValues(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
      Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
  }
}
