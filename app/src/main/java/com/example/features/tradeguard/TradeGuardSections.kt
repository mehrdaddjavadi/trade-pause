package com.example.features.tradeguard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.DailyEquitySnapshotEntity
import com.example.domain.engines.ChecklistResponse
import com.example.domain.engines.DailyRiskEvaluation
import com.example.domain.engines.StartingEquityStatus
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard

@Composable
internal fun DailyEquityAndLossSection(
  selectedDateKey: String,
  todayDateKey: String,
  calendarPref: CalendarPreference,
  numeralStyle: NumeralStyle,
  baseCurrency: String,
  defaultBalance: Double?,
  activeSnapshot: DailyEquitySnapshotEntity?,
  startingEquityInputStr: String,
  equityInputError: String?,
  equityConfirmMessage: String?,
  dailyRisk: DailyRiskEvaluation,
  equityBadgeColor: Color,
  equityBadgeText: String,
  onPreviousDay: () -> Unit,
  onToday: () -> Unit,
  onNextDay: () -> Unit,
  onStartingEquityChange: (String) -> Unit,
  onConfirmStartingEquity: () -> Unit,
) {
  TradePauseCard(
    borderColor =
      if (dailyRisk.realizedDailyLossExceeded) TradePauseTheme.colors.danger
      else equityBadgeColor,
    modifier = Modifier.testTag("daily_equity_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("سرمایه شروع روز و زیان محقق‌شده", style = MaterialTheme.typography.titleMedium)
      StatusBadge(text = equityBadgeText, color = equityBadgeColor)
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onPreviousDay,
        modifier = Modifier.testTag("prev_trading_day_btn"),
      ) {
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "روز قبل")
      }
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text =
            PersianUtils.formatLocalDateKeyForDisplay(
              selectedDateKey,
              calendarPref,
              numeralStyle,
            ),
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text =
            if (selectedDateKey == todayDateKey) "تاریخ معاملاتی محلی (امروز)"
            else "تاریخ معاملاتی انتخاب‌شده",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (selectedDateKey != todayDateKey) {
          TextButton(onClick = onToday) {
            Text("امروز")
          }
        }
        IconButton(
          onClick = onNextDay,
          enabled = selectedDateKey < todayDateKey,
          modifier = Modifier.testTag("next_trading_day_btn"),
        ) {
          Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "روز بعد")
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = startingEquityInputStr,
        onValueChange = onStartingEquityChange,
        label = { Text("سرمایه شروع روز ($baseCurrency)") },
        isError = equityInputError != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("daily_equity_input"),
      )
      Button(
        onClick = onConfirmStartingEquity,
        modifier = Modifier.testTag("confirm_daily_equity_button"),
      ) {
        Text(if (activeSnapshot != null) "به‌روزرسانی" else "تأیید سرمایه")
      }
    }

    if (activeSnapshot == null && defaultBalance != null) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        "مقدار پیش‌فرض موجودی به‌عنوان پیشنهاد نمایش داده شده و تا پیش از تأیید شما به‌عنوان سرمایه رسمی روز محاسبه نمی‌شود.",
        style = MaterialTheme.typography.labelSmall,
        color = TradePauseTheme.colors.warning,
      )
    } else if (activeSnapshot != null) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        "تأییدشده با ${PersianUtils.formatMoney(activeSnapshot.startingEquity, activeSnapshot.baseCurrency, 2, numeralStyle)} | آخرین بروزرسانی: ${
          PersianUtils.formatDate(activeSnapshot.updatedAt, calendarPref, numeralStyle, includeTime = true)
        }",
        style = MaterialTheme.typography.labelSmall,
        color = TradePauseTheme.colors.success,
      )
    }

    equityInputError?.let { err ->
      Spacer(modifier = Modifier.height(4.dp))
      Text(err, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.danger)
    }
    equityConfirmMessage?.let { msg ->
      Spacer(modifier = Modifier.height(4.dp))
      Text(msg, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.success)
    }

    Spacer(modifier = Modifier.height(10.dp))

    val realizedNetPnl = dailyRisk.realizedDailyNetPnL
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      MetricTile(
        label = "سود/زیان محقق‌شده روز (قطعی)",
        value =
          if (!dailyRisk.isCurrencyConsistent || realizedNetPnl == null) "ناسازگاری ارز"
          else PersianUtils.formatMoney(realizedNetPnl, dailyRisk.baseCurrency, 2, numeralStyle, signed = true),
        accentColor =
          when {
            !dailyRisk.isCurrencyConsistent || realizedNetPnl == null -> TradePauseTheme.colors.warning
            realizedNetPnl > 0.0 -> TradePauseTheme.colors.success
            realizedNetPnl < 0.0 -> TradePauseTheme.colors.danger
            else -> MaterialTheme.colorScheme.onSurface
          },
        subtitle = "معاملات بسته‌شده: ${PersianUtils.formatInt(dailyRisk.closedTradesCountToday, numeralStyle)}",
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        label = "درصد زیان محقق‌شده روز (قطعی)",
        value =
          dailyRisk.realizedDailyLossPercent?.let {
            PersianUtils.formatPercent(it, 2, numeralStyle)
          } ?: "—",
        accentColor =
          when {
            dailyRisk.realizedDailyLossPercent == null -> TradePauseTheme.colors.secondaryText
            dailyRisk.realizedDailyLossExceeded -> TradePauseTheme.colors.danger
            dailyRisk.realizedDailyLossPercent > 0.0 -> TradePauseTheme.colors.warning
            else -> TradePauseTheme.colors.success
          },
        subtitle =
          dailyRisk.dailyMaxLossLimitPercent?.let {
            "سقف مجاز روزانه: ${PersianUtils.formatPercent(it, 1, numeralStyle)}"
          } ?: "قانون سقف زیان روزانه غیرفعال",
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      MetricTile(
        label = "باقیمانده ظرفیت زیان روزانه",
        value =
          dailyRisk.remainingDailyLossAllowanceAmount?.let {
            PersianUtils.formatMoney(it, dailyRisk.baseCurrency, 2, numeralStyle)
          } ?: "—",
        accentColor =
          if ((dailyRisk.remainingDailyLossAllowanceAmount ?: 1.0) <= 0.0 && dailyRisk.remainingDailyLossAllowanceAmount != null) {
            TradePauseTheme.colors.danger
          } else {
            TradePauseTheme.colors.info
          },
        subtitle =
          dailyRisk.remainingDailyLossAllowancePercent?.let {
            "${PersianUtils.formatPercent(it, 2, numeralStyle)} از سرمایه شروع روز"
          } ?: "نیازمند تأیید سرمایه و قانون فعال",
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        label = "وضعیت معاملات روز",
        value = "${PersianUtils.formatInt(dailyRisk.openedTradesCountToday, numeralStyle)} بازشده",
        accentColor = MaterialTheme.colorScheme.primary,
        subtitle = "بازِ بدون خروج: ${PersianUtils.formatInt(dailyRisk.openTradesCount, numeralStyle)}",
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
internal fun ProjectedDailyRiskSection(
  dailyRisk: DailyRiskEvaluation,
  numeralStyle: NumeralStyle,
) {
  TradePauseCard(
    borderColor =
      if (dailyRisk.projectedExceedsDailyLimit) TradePauseTheme.colors.warning
      else TradePauseTheme.colors.info.copy(alpha = 0.6f),
    modifier = Modifier.testTag("projected_daily_risk_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("پیش‌بینی فرضی معامله پیشنهادی", style = MaterialTheme.typography.titleMedium)
      StatusBadge(
        text = "سناریوی فرضی (نه قطعی)",
        color =
          if (dailyRisk.projectedExceedsDailyLimit) TradePauseTheme.colors.warning
          else TradePauseTheme.colors.info,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      "این بخش صرفاً بدترین سناریوی فرضی در صورت فعال شدن حد ضرر معامله جدید را نشان می‌دهد و به‌معنای زیان قطعی یا نقض قبلی نیست.",
      style = MaterialTheme.typography.labelSmall,
      color = TradePauseTheme.colors.secondaryText,
    )
    Spacer(modifier = Modifier.height(8.dp))

    if (!dailyRisk.isCurrencyConsistent) {
      Text(
        text = "به‌دلیل ناسازگاری ارز پایه میان معاملات روزانه و حساب، پیش‌بینی فرضی قابل محاسبه نیست.",
        style = MaterialTheme.typography.bodySmall,
        color = TradePauseTheme.colors.warning,
      )
    } else if (dailyRisk.projectedDailyLossPercent != null && dailyRisk.plannedRiskAmount != null && dailyRisk.projectedDayPnL != null) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile(
          label = "ریسک مالی فرضی معامله",
          value = PersianUtils.formatMoney(dailyRisk.plannedRiskAmount, dailyRisk.baseCurrency, 2, numeralStyle),
          accentColor = TradePauseTheme.colors.warning,
          subtitle = "درصد ریسک برنامه‌ریزی‌شده",
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = "زیان روزانه فرضی پس از حد ضرر",
          value = PersianUtils.formatPercent(dailyRisk.projectedDailyLossPercent, 2, numeralStyle),
          accentColor =
            if (dailyRisk.projectedExceedsDailyLimit) TradePauseTheme.colors.warning
            else TradePauseTheme.colors.info,
          subtitle =
            "برآیند فرضی روز: ${
              PersianUtils.formatMoney(
                dailyRisk.projectedDayPnL,
                dailyRisk.baseCurrency,
                2,
                numeralStyle,
                signed = true,
              )
            }",
          modifier = Modifier.weight(1f),
        )
      }

      dailyRisk.projectedWarningMessage?.let { warn ->
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = "هشدار فرضی",
            tint = TradePauseTheme.colors.warning,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = warn,
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.warning,
          )
        }
      }
    } else {
      Text(
        text =
          if (dailyRisk.startingEquityStatus != StartingEquityStatus.CONFIRMED_VALID) {
            "برای محاسبه سناریوی فرضی، ابتدا سرمایه شروع روز را در بخش بالا تأیید کنید."
          } else {
            "برای محاسبه ریسک فرضی معامله، درصد ریسک برنامه‌ریزی‌شده معتبر (بین ۰ تا ۱۰۰) را در قرارداد معاملاتی وارد کنید."
          },
        style = MaterialTheme.typography.bodySmall,
        color = TradePauseTheme.colors.secondaryText,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChecklistResponseRow(
  label: String,
  response: ChecklistResponse,
  tagPrefix: String,
  onResponseChange: (ChecklistResponse) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(label, style = MaterialTheme.typography.bodySmall)
    Spacer(modifier = Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      ChecklistResponse.entries.forEach { option ->
        FilterChip(
          selected = response == option,
          onClick = { onResponseChange(option) },
          label = { Text(option.labelFa) },
          modifier = Modifier.testTag("${tagPrefix}_${option.name.lowercase()}"),
        )
      }
    }
  }
}

@Composable
internal fun SnapshotHistoryCard(
  allSnapshots: List<DailyEquitySnapshotEntity>,
  calendarPref: CalendarPreference,
  numeralStyle: NumeralStyle,
) {
  TradePauseCard {
    Text("تاریخچه سرمایه شروع روز ثبت‌شده", style = MaterialTheme.typography.titleSmall)
    Spacer(modifier = Modifier.height(6.dp))
    allSnapshots.take(5).forEachIndexed { idx, snap ->
      if (idx > 0) {
        HorizontalDivider(
          modifier = Modifier.padding(vertical = 4.dp),
          color = TradePauseTheme.colors.divider,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          PersianUtils.formatLocalDateKeyForDisplay(snap.tradingDate, calendarPref, numeralStyle),
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          PersianUtils.formatMoney(snap.startingEquity, snap.baseCurrency, 2, numeralStyle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}
