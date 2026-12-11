package com.example.features.journal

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(
  container: AppContainer,
  onAddTrade: () -> Unit,
  onOpenTradeDetail: (String) -> Unit,
  onOpenAnalytics: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val trades by container.repository.tradesFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI
  val currency = prefs?.baseCurrency ?: "USDT"

  var searchQuery by remember { mutableStateOf("") }
  var marketFilter by remember { mutableStateOf("همه") }
  var resultFilter by remember { mutableStateOf("همه") }
  var emotionFilter by remember { mutableStateOf("همه") }
  var sortMode by remember { mutableStateOf("جدیدترین") }

  val emotions = listOf("همه", "آرام و متمرکز", "خنثی", "ترس از جاماندن (FOMO)", "مضطرب", "عصبانی / انتقامی", "خسته")

  val filteredTrades =
    remember(trades, searchQuery, marketFilter, resultFilter, emotionFilter, sortMode) {
      trades
        .filter { t ->
          val q = searchQuery.trim()
          val matchesQuery =
            q.isEmpty() ||
              t.symbol.contains(q, ignoreCase = true) ||
              t.strategy.contains(q, ignoreCase = true) ||
              t.entryRationale.contains(q, ignoreCase = true)
          val matchesMarket = marketFilter == "همه" || t.market == marketFilter
          val matchesResult =
            when (resultFilter) {
              "سودده" -> !t.isDraft && (t.netResult ?: 0.0) > 0.0
              "زیان‌ده" -> !t.isDraft && (t.netResult ?: 0.0) < 0.0
              "پیش‌نویس" -> t.isDraft
              else -> true
            }
          val matchesEmotion = emotionFilter == "همه" || t.emotionalState == emotionFilter
          matchesQuery && matchesMarket && matchesResult && matchesEmotion
        }
        .let { list ->
          when (sortMode) {
            "بیشترین سود" -> list.sortedByDescending { it.netResult ?: Double.NEGATIVE_INFINITY }
            "بیشترین زیان" -> list.sortedBy { it.netResult ?: Double.POSITIVE_INFINITY }
            else -> list.sortedByDescending { it.entryDate }
          }
        }
    }

  val grouped =
    remember(filteredTrades, calendarPref, numeralStyle) {
      filteredTrades.groupBy { PersianUtils.formatShortDate(it.entryDate, calendarPref, numeralStyle) }
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "ژورنال معاملات",
        subtitle = "ثبت دقیق و مقایسه با قرارداد",
        onSettingsClick = onOpenSettings,
        actions = {
          IconButton(onClick = onOpenAnalytics, modifier = Modifier.testTag("journal_analytics_button")) {
            Icon(Icons.Outlined.Analytics, contentDescription = "تحلیل‌های رفتاری و آماری")
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(onClick = onAddTrade, modifier = Modifier.testTag("add_trade_fab")) {
        Icon(Icons.Outlined.Add, contentDescription = "ثبت معامله جدید")
      }
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("جستجو بر اساس نماد، استراتژی یا دلیل ورود") },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("journal_search_input"),
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("همه", "رمزارز", "فارکس", "بورس").forEach { m ->
            FilterChip(selected = marketFilter == m, onClick = { marketFilter = m }, label = { Text(m) })
          }
          listOf("همه", "سودده", "زیان‌ده", "پیش‌نویس").forEach { r ->
            FilterChip(selected = resultFilter == r, onClick = { resultFilter = r }, label = { Text(r) })
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("جدیدترین", "بیشترین سود", "بیشترین زیان").forEach { s ->
            FilterChip(selected = sortMode == s, onClick = { sortMode = s }, label = { Text(s) })
          }
          emotions.take(4).forEach { em ->
            FilterChip(selected = emotionFilter == em, onClick = { emotionFilter = em }, label = { Text(em) })
          }
        }
      }

      if (filteredTrades.isEmpty()) {
        item {
          EmptyStateView(
            icon = Icons.Outlined.Book,
            title = if (trades.isEmpty()) "ژورنال معاملات شما خالی است" else "معامله‌ای با این فیلتر یافت نشد",
            description = "با دکمه + معاملات خود (یا پیش‌نویس‌ها) را با جزئیات ریسک، احساس و تصویر نمودار ثبت کنید.",
            actionLabel = "ثبت اولین معامله",
            onAction = onAddTrade,
          )
        }
      } else {
        grouped.forEach { (dateHeader, dayTrades) ->
          item(key = "hdr_$dateHeader") {
            Text(
              text = dateHeader,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(top = 6.dp),
            )
          }
          items(dayTrades, key = { it.id }) { trade ->
            val pnlColor =
              when {
                trade.isDraft -> TradePauseTheme.colors.warning
                (trade.netResult ?: 0.0) > 0.0 -> TradePauseTheme.colors.success
                (trade.netResult ?: 0.0) < 0.0 -> TradePauseTheme.colors.danger
                else -> TradePauseTheme.colors.secondaryText
              }
            TradePauseCard(onClick = { onOpenTradeDetail(trade.id) }) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${trade.symbol} • ${trade.market}", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "${if (trade.direction == "LONG") "خرید" else "فروش"} • ${trade.strategy.ifBlank { "بدون استراتژی" }} • ${trade.emotionalState}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TradePauseTheme.colors.secondaryText,
                  )
                }
                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    text =
                      if (trade.isDraft) "پیش‌نویس"
                      else trade.netResult?.let {
                        PersianUtils.formatMoney(it, trade.baseCurrency.ifBlank { currency }, 2, numeralStyle, signed = true)
                      } ?: "باز",
                    style = MaterialTheme.typography.titleSmall,
                    color = pnlColor,
                  )
                  val adherenceStatus = trade.resolvedRuleAdherenceStatus()
                  val (adherenceText, adherenceColor) =
                    when {
                      trade.isDraft -> "پیش‌نویس" to TradePauseTheme.colors.warning
                      adherenceStatus == com.example.data.entities.RuleAdherenceStatus.ADHERED ->
                        adherenceStatus.labelFa to TradePauseTheme.colors.success
                      adherenceStatus == com.example.data.entities.RuleAdherenceStatus.VIOLATED ->
                        adherenceStatus.labelFa to TradePauseTheme.colors.danger
                      else -> adherenceStatus.labelFa to TradePauseTheme.colors.secondaryText
                    }
                  StatusBadge(text = adherenceText, color = adherenceColor)
                }
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}
