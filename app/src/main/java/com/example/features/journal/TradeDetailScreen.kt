package com.example.features.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.RuleAdherenceStatus
import com.example.data.entities.StopLossStatus
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun TradeDetailScreen(
  tradeId: String,
  container: AppContainer,
  onEditTrade: (String) -> Unit,
  onDeleted: () -> Unit,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val trade by container.repository.observeTrade(tradeId).collectAsState(initial = null)
  val plan by container.repository.observePlanForTrade(tradeId).collectAsState(initial = null)
  val attachments by container.repository.observeAttachmentsForTrade(tradeId).collectAsState(initial = emptyList())
  val scope = rememberCoroutineScope()

  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI
  val currency = trade?.baseCurrency?.ifBlank { null } ?: prefs?.baseCurrency ?: "USDT"
  var showDeleteDialog by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = trade?.symbol ?: "جزئیات معامله",
        onBackClick = onBack,
        actions = {
          if (trade != null) {
            IconButton(onClick = { onEditTrade(tradeId) }) {
              Icon(Icons.Outlined.Edit, contentDescription = "ویرایش معامله")
            }
            IconButton(onClick = { showDeleteDialog = true }) {
              Icon(Icons.Outlined.Delete, contentDescription = "حذف معامله", tint = TradePauseTheme.colors.danger)
            }
          }
        },
      )
    }
  ) { padding ->
    val t = trade
    if (t == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        Text("در حال بارگذاری...")
      }
      return@Scaffold
    }

    val adherenceStatus = t.resolvedRuleAdherenceStatus()
    val (badgeText, badgeColor) =
      when {
        t.isDraft -> "پیش‌نویس" to TradePauseTheme.colors.warning
        adherenceStatus == RuleAdherenceStatus.ADHERED -> adherenceStatus.labelFa to TradePauseTheme.colors.success
        adherenceStatus == RuleAdherenceStatus.VIOLATED -> adherenceStatus.labelFa to TradePauseTheme.colors.danger
        else -> adherenceStatus.labelFa to TradePauseTheme.colors.secondaryText
      }

    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TradePauseCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("${t.symbol} • ${t.market}", style = MaterialTheme.typography.titleLarge)
          StatusBadge(text = badgeText, color = badgeColor)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          "تاریخ ورود: ${PersianUtils.formatDate(t.entryDate, calendarPref, numeralStyle, includeTime = true)}",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        t.netResult?.let { net ->
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "نتیجه خالص: ${PersianUtils.formatMoney(net, currency, 2, numeralStyle, signed = true)}",
            style = MaterialTheme.typography.titleMedium,
            color = if (net >= 0) TradePauseTheme.colors.success else TradePauseTheme.colors.danger,
          )
        }
      }

      plan?.let { p ->
        TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
          Text("مقایسه برنامه اولیه (قرارداد) با اجرای واقعی", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.height(6.dp))
          Text("وضعیت آمادگی ثبت‌شده: ${p.readinessResult}", style = MaterialTheme.typography.bodySmall)
          Text("فرضیه اولیه: ${p.originalHypothesis.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
          Text("ورود برنامه‌ریزی‌شده: ${p.plannedEntryPrice ?: "—"} | ورود واقعی: ${t.entryPrice ?: "—"}", style = MaterialTheme.typography.bodySmall)
          Text("حد ضرر اولیه: ${p.plannedStopLoss ?: "—"} | حد ضرر واقعی: ${t.stopLoss ?: "—"}", style = MaterialTheme.typography.bodySmall)
          Text("ریسک اولیه: ${p.plannedRisk ?: "—"}٪ | ریسک واقعی: ${t.riskPercentage ?: "—"}٪", style = MaterialTheme.typography.bodySmall)
          if (p.opposingEvidence.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("شواهد مخالف (وکیل شیطان): ${p.opposingEvidence}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
          }
          if (p.ruleSnapshotJson.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("اسنپ‌شات قوانین زمان ورود: ${p.ruleSnapshotJson}", style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
          }
        }
      }

      TradePauseCard {
        val resolvedSl = container.scoringEngine.resolveStopLossStatus(t)
        Text("جزئیات اجرا و ارزیابی رفتاری", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text("جهت: ${if (t.direction == "LONG") "خرید (Long)" else "فروش (Short)"} | اهرم: ${t.leverage}x", style = MaterialTheme.typography.bodySmall)
        Text(
          text =
            if (resolvedSl == StopLossStatus.STOP_LOSS_DEFINED && t.stopLoss != null)
              "وضعیت حد ضرر: ${resolvedSl.labelFa} (${t.stopLoss})"
            else "وضعیت حد ضرر: ${resolvedSl.labelFa}",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text =
            t.riskPercentage?.let { "ریسک ثبت‌شده: ${PersianUtils.formatPercent(it, 2, numeralStyle)}" }
              ?: "ریسک ثبت‌شده: نامشخص (در محاسبه رعایت ریسک لحاظ نمی‌شود)",
          style = MaterialTheme.typography.bodySmall,
          color = if (t.riskPercentage == null) TradePauseTheme.colors.secondaryText else MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "پایبندی به قوانین شخصی: ${adherenceStatus.labelFa}",
          style = MaterialTheme.typography.bodySmall,
          color =
            when (adherenceStatus) {
              RuleAdherenceStatus.ADHERED -> TradePauseTheme.colors.success
              RuleAdherenceStatus.VIOLATED -> TradePauseTheme.colors.danger
              RuleAdherenceStatus.UNKNOWN -> TradePauseTheme.colors.secondaryText
            },
        )
        Text("حالت هیجانی: ${t.emotionalState.ifBlank { "ثبت‌نشده" }}", style = MaterialTheme.typography.bodySmall)
        if (t.entryRationale.isNotBlank()) Text("دلیل ورود: ${t.entryRationale}", style = MaterialTheme.typography.bodySmall)
        if (t.exitRationale.isNotBlank()) Text("دلیل خروج: ${t.exitRationale}", style = MaterialTheme.typography.bodySmall)
        if (t.mistakes.isNotBlank()) Text("اشتباهات: ${t.mistakes}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.warning)
        if (t.lessons.isNotBlank()) Text("درس آموخته‌شده: ${t.lessons}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.success)
        if (adherenceStatus == RuleAdherenceStatus.VIOLATED && t.violatedRulesSummary.isNotBlank()) {
          Text("مغایرت قوانین: ${t.violatedRulesSummary}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.danger)
        }
      }

      if (attachments.isNotEmpty()) {
        TradePauseCard {
          Text("تصاویر پیوست‌شده نمودار", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(8.dp))
          attachments.forEach { att ->
            val file = File(att.localUri)
            if (file.exists() && file.length() > 0L) {
              AsyncImage(
                model = file,
                contentDescription = att.fileName,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).padding(vertical = 4.dp),
              )
            } else {
              Text("فایل تصویر یافت نشد: ${att.fileName}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.danger)
            }
          }
        }
      }
    }
  }

  if (showDeleteDialog && trade != null) {
    ConfirmActionDialog(
      title = "حذف معامله",
      message = "آیا از حذف معامله ${trade!!.symbol} اطمینان دارید؟",
      confirmLabel = "حذف معامله",
      isDestructive = true,
      onConfirm = {
        scope.launch {
          container.repository.deleteTrade(tradeId, trade!!.symbol)
          showDeleteDialog = false
          onDeleted()
        }
      },
      onDismiss = { showDeleteDialog = false },
    )
  }
}
