package com.example.features.analytics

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.domain.engines.AnalyticsPeriod
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricTile
import com.example.ui.components.SimpleBarComparisonChart
import com.example.ui.components.SimpleSparklineChart
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyticsScreen(
  container: AppContainer,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val trades by container.repository.tradesFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val currency = prefs?.baseCurrency ?: "USDT"
  val defaultRiskPct = prefs?.defaultRiskPercent ?: 1.0
  val maxDailyTrades = prefs?.maxDailyTrades ?: 3

  var selectedPeriod by remember { mutableStateOf(AnalyticsPeriod.ALL) }
  var customDaysWindow by remember { mutableIntStateOf(14) }
  var selectedWhatIf by remember { mutableIntStateOf(0) }

  val filteredTrades =
    remember(trades, selectedPeriod, customDaysWindow) {
      val now = System.currentTimeMillis()
      val customStart = now - customDaysWindow * 24L * 3600_000L
      container.analyticsEngine.filterByPeriod(trades, selectedPeriod, now, customStart, now)
    }

  val report =
    remember(filteredTrades, selectedPeriod, customDaysWindow, defaultRiskPct) {
      val label =
        if (selectedPeriod == AnalyticsPeriod.CUSTOM) "$customDaysWindow روز اخیر"
        else selectedPeriod.labelFa
      container.analyticsEngine.computeReport(filteredTrades, label, defaultRiskPct)
    }

  val whatIfReport =
    remember(filteredTrades, selectedWhatIf, defaultRiskPct, maxDailyTrades) {
      when (selectedWhatIf) {
        0 -> container.analyticsEngine.simulateRespectStopLoss(filteredTrades)
        1 -> container.analyticsEngine.simulateCapRiskToLimit(filteredTrades, defaultRiskPct)
        else -> container.analyticsEngine.simulateRespectDailyMaxTrades(filteredTrades, maxDailyTrades)
      }
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "تحلیل‌های رفتاری و آماری",
        subtitle = "مبتنی بر سوابق واقعی ژورنال",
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
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AnalyticsPeriod.entries.forEach { p ->
          FilterChip(selected = selectedPeriod == p, onClick = { selectedPeriod = p }, label = { Text(p.labelFa) })
        }
      }
      if (selectedPeriod == AnalyticsPeriod.CUSTOM) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(7, 14, 45, 90).forEach { d ->
            FilterChip(
              selected = customDaysWindow == d,
              onClick = { customDaysWindow = d },
              label = { Text("${PersianUtils.formatInt(d, numeralStyle)} روز") },
            )
          }
        }
      }

      if (report.totalTrades == 0) {
        EmptyStateView(
          icon = Icons.Outlined.Analytics,
          title = "داده معاملاتی در این بازه وجود ندارد",
          description = report.insufficientDataMessage ?: "",
        )
        return@Column
      }

      // 12.1 Statistical Metrics
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile(
          label = "کل معاملات نهایی",
          value = PersianUtils.formatInt(report.totalTrades, numeralStyle),
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = "نرخ موفقیت (Win Rate)",
          value = report.winRatePercent?.let { PersianUtils.formatPercent(it, 1, numeralStyle) } ?: "—",
          accentColor = TradePauseTheme.colors.success,
          modifier = Modifier.weight(1f),
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile(
          label = "برآیند کل واقعی",
          value = PersianUtils.formatMoney(report.totalNetPnl, currency, 2, numeralStyle, signed = true),
          accentColor = if (report.totalNetPnl >= 0) TradePauseTheme.colors.success else TradePauseTheme.colors.danger,
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = "پایبندی به قوانین",
          value = report.ruleAdherencePercent?.let { PersianUtils.formatPercent(it, 0, numeralStyle) } ?: "—",
          accentColor = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile(
          label = "ضریب سود (Profit Factor)",
          value = report.profitFactor?.let { PersianUtils.formatNumber(it, 2, numeralStyle) } ?: "—",
          accentColor = TradePauseTheme.colors.info,
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = "حداکثر افت مشاهده‌شده",
          value = report.maxObservedDrawdown?.let { PersianUtils.formatNumber(it, 1, numeralStyle) } ?: "—",
          accentColor = TradePauseTheme.colors.warning,
          modifier = Modifier.weight(1f),
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile(
          label = "میانگین سود / زیان",
          value =
            "${report.averageProfit?.let { PersianUtils.formatNumber(it, 1, numeralStyle) } ?: "—"} / ${
              report.averageLoss?.let { PersianUtils.formatNumber(it, 1, numeralStyle) } ?: "—"
            }",
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = "رکورد برد / باخت پیاپی",
          value =
            "${PersianUtils.formatInt(report.maxConsecutiveWins, numeralStyle)} / ${
              PersianUtils.formatInt(report.maxConsecutiveLosses, numeralStyle)
            }",
          modifier = Modifier.weight(1f),
        )
      }

      // Cumulative P&L Chart
      if (report.cumulativePnlSeries.isNotEmpty()) {
        TradePauseCard {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("روند تجمعی سود و زیان واقعی", style = MaterialTheme.typography.titleMedium)
            StatusBadge(text = "نتایج تحقق‌یافته", color = TradePauseTheme.colors.success)
          }
          Spacer(modifier = Modifier.height(10.dp))
          SimpleSparklineChart(values = report.cumulativePnlSeries)
        }
      }

      // Emotional State Chart
      if (report.emotionalPerformanceBars.isNotEmpty()) {
        TradePauseCard {
          Text("میانگین نتیجه بر اساس وضعیت احساسی", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(10.dp))
          SimpleBarComparisonChart(items = report.emotionalPerformanceBars, numeralStyle = numeralStyle)
        }
      }

      // 12.2 Behavioral Correlations
      TradePauseCard {
        Text("همبستگی‌های رفتاری مشاهده‌شده", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        if (report.correlations.isEmpty()) {
          Text(
            report.insufficientDataMessage ?: "داده‌های بیشتری برای محاسبه الگوهای همبستگی ثبت کنید.",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        } else {
          report.correlations.forEach { insight ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(insight.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(insight.summary, style = MaterialTheme.typography.bodySmall)
            Text(
              "حجم نمونه: ${PersianUtils.formatInt(insight.sampleSize, numeralStyle)} • ${insight.caveat}",
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
        }
      }

      // 12.4 What-If Analysis
      TradePauseCard(borderColor = TradePauseTheme.colors.cognitivePurple) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("تحلیل «چه می‌شد اگر» (What-If)", style = MaterialTheme.typography.titleMedium)
          StatusBadge(text = "شبیه‌سازی فرضی", color = TradePauseTheme.colors.cognitivePurple)
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(selected = selectedWhatIf == 0, onClick = { selectedWhatIf = 0 }, label = { Text("رعایت حد ضرر") })
          FilterChip(selected = selectedWhatIf == 1, onClick = { selectedWhatIf = 1 }, label = { Text("محدودسازی ریسک") })
          FilterChip(selected = selectedWhatIf == 2, onClick = { selectedWhatIf = 2 }, label = { Text("سقف معامله روزانه") })
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(whatIfReport.scenarioTitle, style = MaterialTheme.typography.titleSmall)
        Text(whatIfReport.explanation, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          "واقعی: ${PersianUtils.formatMoney(whatIfReport.actualNetPnl, currency, 2, numeralStyle, signed = true)}  |  شبیه‌سازی فرضی: ${
            PersianUtils.formatMoney(whatIfReport.hypotheticalNetPnl, currency, 2, numeralStyle, signed = true)
          }",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(whatIfReport.disclaimer, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
