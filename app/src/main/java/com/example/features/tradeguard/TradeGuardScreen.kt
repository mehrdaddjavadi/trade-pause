package com.example.features.tradeguard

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.TradePlanEntity
import com.example.domain.engines.PreTradeChecklistInput
import com.example.domain.engines.ReadinessStatus
import com.example.domain.engines.StartingEquityStatus
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradeGuardScreen(
  container: AppContainer,
  onOpenRiskLab: () -> Unit,
  onOpenPersonalRules: () -> Unit,
  onOpenCooldown: () -> Unit,
  onCreateTradeFromPlan: (String) -> Unit,
  onOpenSettings: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val rules by container.repository.rulesFlow.collectAsState(initial = emptyList())
  val trades by container.repository.tradesFlow.collectAsState(initial = emptyList())
  val allSnapshots by container.repository.dailyEquitySnapshotsFlow.collectAsState(initial = emptyList())

  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI
  val baseCurrency = prefs?.baseCurrency ?: "USDT"
  val scope = rememberCoroutineScope()

  val todayDateKey = remember { PersianUtils.todayLocalDateKey() }
  var selectedDateKey by remember { mutableStateOf(todayDateKey) }

  val activeSnapshot =
    remember(allSnapshots, selectedDateKey) {
      allSnapshots.firstOrNull { it.tradingDate == selectedDateKey }
    }

  var startingEquityInputStr by remember(selectedDateKey) { mutableStateOf("") }
  var equityInputError by remember(selectedDateKey) { mutableStateOf<String?>(null) }
  var equityConfirmMessage by remember(selectedDateKey) { mutableStateOf<String?>(null) }

  // Prefill from confirmed snapshot, or defaultBalance as an unconfirmed suggestion (never auto-confirmed)
  LaunchedEffect(selectedDateKey, activeSnapshot, prefs?.defaultBalance) {
    if (activeSnapshot != null) {
      startingEquityInputStr = activeSnapshot.startingEquity.toString()
    } else if (startingEquityInputStr.isBlank() && prefs?.defaultBalance != null) {
      startingEquityInputStr = prefs?.defaultBalance.toString()
    }
  }

  // Checklist states
  var chasingRecentMove by remember { mutableStateOf(false) }
  var recoveringPreviousLoss by remember { mutableStateOf(false) }
  var hasDefinedStopLoss by remember { mutableStateOf(true) }
  var sizeMatchesCapital by remember { mutableStateOf(true) }
  var checkedOpposingEvidence by remember { mutableStateOf(true) }
  var alignsWithStrategy by remember { mutableStateOf(true) }
  var calmEmotionalState by remember { mutableStateOf(true) }
  var outsideDailyPlan by remember { mutableStateOf(false) }

  // Devil's Advocate
  var whySucceed by remember { mutableStateOf("") }
  var whyFail by remember { mutableStateOf("") }
  var opposingEvidence by remember { mutableStateOf("") }
  var invalidationCriteria by remember { mutableStateOf("") }
  var worstOutcome by remember { mutableStateOf("") }

  // Trading Contract fields
  var symbol by remember { mutableStateOf("") }
  var market by remember { mutableStateOf(prefs?.preferredMarket ?: "رمزارز") }
  var direction by remember { mutableStateOf("LONG") }
  var strategy by remember { mutableStateOf("") }
  var entryPriceStr by remember { mutableStateOf("") }
  var stopLossStr by remember { mutableStateOf("") }
  var targetPriceStr by remember { mutableStateOf("") }
  var positionSizeStr by remember { mutableStateOf("") }
  var riskPctStr by remember { mutableStateOf((prefs?.defaultRiskPercent ?: 1.0).toString()) }
  var expectedDuration by remember { mutableStateOf("") }
  var behavioralCondition by remember { mutableStateOf("آرام و متمرکز") }
  var hypothesis by remember { mutableStateOf("") }
  var savedMessage by remember { mutableStateOf<String?>(null) }

  val entryPrice = PersianUtils.parseLocalizedDouble(entryPriceStr)
  val stopPrice = PersianUtils.parseLocalizedDouble(stopLossStr)
  val targetPrice = PersianUtils.parseLocalizedDouble(targetPriceStr)
  val riskPct = PersianUtils.parseLocalizedDouble(riskPctStr)

  val computedRR =
    remember(entryPrice, stopPrice, targetPrice, direction) {
      if (entryPrice != null && stopPrice != null && targetPrice != null) {
        val risk = abs(entryPrice - stopPrice)
        val reward = if (direction == "LONG") targetPrice - entryPrice else entryPrice - targetPrice
        if (risk > 1e-9 && reward > 0.0) reward / risk else null
      } else {
        null
      }
    }

  val evaluation =
    remember(
      chasingRecentMove, recoveringPreviousLoss, hasDefinedStopLoss, sizeMatchesCapital,
      checkedOpposingEvidence, alignsWithStrategy, calmEmotionalState, outsideDailyPlan,
      riskPct, computedRR, whySucceed, whyFail, opposingEvidence, invalidationCriteria,
      worstOutcome, rules, trades, activeSnapshot, selectedDateKey, baseCurrency,
    ) {
      container.ruleEvaluationEngine.evaluatePreTrade(
        input =
          PreTradeChecklistInput(
            chasingRecentMove = chasingRecentMove,
            recoveringPreviousLoss = recoveringPreviousLoss,
            hasDefinedStopLoss = hasDefinedStopLoss,
            sizeMatchesCapital = sizeMatchesCapital,
            checkedOpposingEvidence = checkedOpposingEvidence,
            alignsWithStrategy = alignsWithStrategy,
            calmEmotionalState = calmEmotionalState,
            outsideDailyPlan = outsideDailyPlan,
            plannedRiskPercent = riskPct,
            plannedRR = computedRR,
            whySucceed = whySucceed,
            whyFail = whyFail,
            opposingEvidence = opposingEvidence,
            invalidationCriteria = invalidationCriteria,
            worstPlausibleOutcome = worstOutcome,
          ),
        activeRules = rules,
        allTrades = trades,
        dayStartEquity = activeSnapshot?.startingEquity,
        isStartingEquityConfirmed = activeSnapshot?.isConfirmed == true,
        targetDateKey = selectedDateKey,
        baseCurrency = activeSnapshot?.baseCurrency ?: baseCurrency,
      )
    }

  val dailyRisk = evaluation.dailyRisk
  val statusColor: Color =
    when (evaluation.status) {
      ReadinessStatus.READY -> TradePauseTheme.colors.success
      ReadinessStatus.NEEDS_REVIEW -> TradePauseTheme.colors.info
      ReadinessStatus.BEHAVIORAL_WARNING -> TradePauseTheme.colors.warning
      ReadinessStatus.RULE_VIOLATION -> TradePauseTheme.colors.danger
    }

  val equityBadgeColor: Color =
    when (dailyRisk.startingEquityStatus) {
      StartingEquityStatus.CONFIRMED_VALID -> TradePauseTheme.colors.success
      StartingEquityStatus.UNCONFIRMED,
      StartingEquityStatus.MISSING -> TradePauseTheme.colors.warning
      StartingEquityStatus.INVALID -> TradePauseTheme.colors.danger
    }

  val equityBadgeText =
    when (dailyRisk.startingEquityStatus) {
      StartingEquityStatus.CONFIRMED_VALID -> "تأییدشده"
      StartingEquityStatus.UNCONFIRMED -> "تأییدنشده"
      StartingEquityStatus.MISSING ->
        if (prefs?.defaultBalance != null) "پیشنهاد تأییدنشده" else "ثبت‌نشده"
      StartingEquityStatus.INVALID -> "نامعتبر"
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "محافظ معامله",
        subtitle = "ارزیابی پیش از ورود، سقف زیان روزانه و قرارداد",
        onSettingsClick = onOpenSettings,
      )
    }
  ) { padding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Sub-module shortcuts
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TradePauseCard(
          onClick = onOpenRiskLab,
          contentPadding = PaddingValues(10.dp),
          modifier = Modifier.weight(1f).testTag("tg_open_risk_lab"),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Calculate, contentDescription = null, tint = TradePauseTheme.colors.info)
            Spacer(modifier = Modifier.height(4.dp))
            Text("آزمایشگاه ریسک", style = MaterialTheme.typography.labelMedium)
          }
        }
        TradePauseCard(
          onClick = onOpenPersonalRules,
          contentPadding = PaddingValues(10.dp),
          modifier = Modifier.weight(1f).testTag("tg_open_rules"),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(4.dp))
            Text("قانون اساسی", style = MaterialTheme.typography.labelMedium)
          }
        }
        TradePauseCard(
          onClick = onOpenCooldown,
          contentPadding = PaddingValues(10.dp),
          modifier = Modifier.weight(1f).testTag("tg_open_cooldown"),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.PauseCircle, contentDescription = null, tint = TradePauseTheme.colors.warning)
            Spacer(modifier = Modifier.height(4.dp))
            Text("مکث و تیلت", style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      // Daily Equity Snapshot & Realized Daily Loss Card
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

        // Local trading date selector
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = {
              selectedDateKey = PersianUtils.shiftLocalDateKey(selectedDateKey, -1)
              equityConfirmMessage = null
              equityInputError = null
            },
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
              TextButton(onClick = { selectedDateKey = todayDateKey }) {
                Text("امروز")
              }
            }
            IconButton(
              onClick = {
                selectedDateKey = PersianUtils.shiftLocalDateKey(selectedDateKey, 1)
                equityConfirmMessage = null
                equityInputError = null
              },
              enabled = selectedDateKey < todayDateKey,
              modifier = Modifier.testTag("next_trading_day_btn"),
            ) {
              Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "روز بعد")
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Daily starting equity input & confirm button
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = startingEquityInputStr,
            onValueChange = {
              startingEquityInputStr = it
              equityInputError = null
              equityConfirmMessage = null
            },
            label = { Text("سرمایه شروع روز ($baseCurrency)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("daily_equity_input"),
          )
          Button(
            onClick = {
              val parsed = PersianUtils.parseLocalizedDouble(startingEquityInputStr)
              if (parsed == null || !parsed.isFinite() || parsed <= 0.0) {
                equityInputError = "لطفاً سرمایه شروع روز معتبر و بزرگ‌تر از صفر وارد کنید."
                equityConfirmMessage = null
              } else {
                scope.launch {
                  container.repository.confirmDailyStartingEquity(
                    tradingDate = selectedDateKey,
                    startingEquity = parsed,
                    baseCurrency = baseCurrency,
                  )
                  equityInputError = null
                  equityConfirmMessage = "سرمایه شروع روز برای این تاریخ تأیید و ذخیره شد."
                }
              }
            },
            modifier = Modifier.testTag("confirm_daily_equity_button"),
          ) {
            Text(if (activeSnapshot != null) "به‌روزرسانی" else "تأیید سرمایه")
          }
        }

        if (activeSnapshot == null && prefs?.defaultBalance != null) {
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

        // Actual Realized Metrics Row
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "سود/زیان محقق‌شده روز (قطعی)",
            value =
              PersianUtils.formatMoney(
                dailyRisk.realizedDailyNetPnL,
                dailyRisk.baseCurrency,
                2,
                numeralStyle,
                signed = true,
              ),
            accentColor =
              when {
                dailyRisk.realizedDailyNetPnL > 0.0 -> TradePauseTheme.colors.success
                dailyRisk.realizedDailyNetPnL < 0.0 -> TradePauseTheme.colors.danger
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

      // Separate Hypothetical Projected Risk Card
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

        if (dailyRisk.projectedDailyLossPercent != null && dailyRisk.plannedRiskAmount != null && dailyRisk.projectedDayPnL != null) {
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

      if (dailyRisk.incompleteDataWarnings.isNotEmpty()) {
        TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
          Text(
            "گزارش داده‌های ناقص در معاملات",
            style = MaterialTheme.typography.titleSmall,
            color = TradePauseTheme.colors.warning,
          )
          Spacer(modifier = Modifier.height(4.dp))
          dailyRisk.incompleteDataWarnings.forEach { w ->
            Text("• $w", style = MaterialTheme.typography.bodySmall)
          }
        }
      }

      // Live Trade Readiness Evaluation Card
      TradePauseCard(borderColor = statusColor, modifier = Modifier.testTag("tg_readiness_card")) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("وضعیت آمادگی معامله", style = MaterialTheme.typography.titleMedium)
          StatusBadge(text = evaluation.status.labelFa, color = statusColor)
        }
        Spacer(modifier = Modifier.height(8.dp))
        evaluation.reasons.forEach { reason ->
          Text("• $reason", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          "تصمیم نهایی ورود یا عدم ورود همواره با خود شماست؛ تریدپاز راهنمای شفاف تصمیم‌گیری است.",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
      }

      // Pre-Trade Assessment Checklist
      TradePauseCard {
        Text("چک‌لیست ارزیابی پیش از معامله", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        ChecklistSwitchRow("آیا صرفاً به دلیل رشد/حرکت اخیر قیمت وارد معامله می‌شوید؟", chasingRecentMove) { chasingRecentMove = it }
        ChecklistSwitchRow("آیا در حال جبران ضرر قبلی هستید؟", recoveringPreviousLoss) { recoveringPreviousLoss = it }
        ChecklistSwitchRow("آیا حد ضرر مشخص دارید؟", hasDefinedStopLoss) { hasDefinedStopLoss = it }
        ChecklistSwitchRow("آیا حجم معامله با سرمایه شما متناسب است؟", sizeMatchesCapital) { sizeMatchesCapital = it }
        ChecklistSwitchRow("آیا دلیل مخالف تصمیم خود را بررسی کرده‌اید؟", checkedOpposingEvidence) { checkedOpposingEvidence = it }
        ChecklistSwitchRow("آیا این معامله با استراتژی شما سازگار است؟", alignsWithStrategy) { alignsWithStrategy = it }
        ChecklistSwitchRow("آیا در وضعیت احساسی مناسبی قرار دارید؟", calmEmotionalState) { calmEmotionalState = it }
        ChecklistSwitchRow("آیا این معامله خارج از برنامه روزانه شماست؟", outsideDailyPlan) { outsideDailyPlan = it }
      }

      // Devil's Advocate
      TradePauseCard {
        Text("وکیل شیطان (Devil's Advocate)", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.warning)
        Text(
          "پاسخ به این ۵ پرسش از سوگیری تأییدی جلوگیری می‌کند و در قرارداد معاملاتی ثبت می‌شود.",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = whySucceed,
          onValueChange = { whySucceed = it },
          label = { Text("۱. چرا ممکن است این معامله موفق شود؟") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = whyFail,
          onValueChange = { whyFail = it },
          label = { Text("۲. چرا ممکن است این معامله شکست بخورد؟") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = opposingEvidence,
          onValueChange = { opposingEvidence = it },
          label = { Text("۳. چه شواهدی فرضیه اولیه را نقض می‌کنند؟") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = invalidationCriteria,
          onValueChange = { invalidationCriteria = it },
          label = { Text("۴. چه چیزی ایده معامله را باطل (Invalidate) می‌کند؟") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = worstOutcome,
          onValueChange = { worstOutcome = it },
          label = { Text("۵. بدترین پیامد محتمل چیست؟") },
          modifier = Modifier.fillMaxWidth(),
        )
      }

      // Trading Contract
      TradePauseCard {
        Text("قرارداد معاملاتی (Trading Contract)", style = MaterialTheme.typography.titleMedium)
        Text(
          "برنامه اولیه به‌صورت تغییرناپذیر ذخیره می‌شود تا پس از پایان معامله با اجرای واقعی مقایسه گردد.",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = symbol,
            onValueChange = { symbol = it },
            label = { Text("نماد (مثلاً BTCUSDT)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = strategy,
            onValueChange = { strategy = it },
            label = { Text("استراتژی") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("LONG" to "خرید (Long)", "SHORT" to "فروش (Short)").forEach { (id, lbl) ->
            FilterChip(selected = direction == id, onClick = { direction = id }, label = { Text(lbl) })
          }
          listOf("رمزارز", "فارکس", "بورس").forEach { m ->
            FilterChip(selected = market == m, onClick = { market = m }, label = { Text(m) })
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = hypothesis,
          onValueChange = { hypothesis = it },
          label = { Text("فرضیه ورود") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = entryPriceStr,
            onValueChange = { entryPriceStr = it },
            label = { Text("قیمت ورود") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = stopLossStr,
            onValueChange = { stopLossStr = it },
            label = { Text("حد ضرر") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = targetPriceStr,
            onValueChange = { targetPriceStr = it },
            label = { Text("حد سود") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = positionSizeStr,
            onValueChange = { positionSizeStr = it },
            label = { Text("حجم پوزیشن") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = riskPctStr,
            onValueChange = { riskPctStr = it },
            label = { Text("ریسک معامله جدید (٪)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tg_planned_risk_input"),
          )
          OutlinedTextField(
            value = expectedDuration,
            onValueChange = { expectedDuration = it },
            label = { Text("مدت انتظار") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        if (computedRR != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "نسبت R:R برنامه‌ریزی‌شده: ${PersianUtils.formatNumber(computedRR, 2, numeralStyle)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              scope.launch {
                val plan = buildPlanEntity(
                  symbol = symbol.ifBlank { "بدون نماد" },
                  market = market,
                  direction = direction,
                  hypothesis = hypothesis,
                  whySucceed = whySucceed,
                  whyFail = whyFail,
                  opposingEvidence = opposingEvidence,
                  invalidationCriteria = invalidationCriteria,
                  worstOutcome = worstOutcome,
                  entry = entryPrice,
                  stop = stopPrice,
                  target = targetPrice,
                  riskPct = riskPct,
                  size = PersianUtils.parseLocalizedDouble(positionSizeStr),
                  strategy = strategy,
                  duration = expectedDuration,
                  behavioralCondition = behavioralCondition,
                  readiness = evaluation.status.labelFa,
                  reasons = evaluation.reasons.joinToString("\n"),
                  rules = rules,
                )
                container.repository.saveStandaloneTradePlan(plan)
                savedMessage = "قرارداد معاملاتی با موفقیت ذخیره شد."
              }
            },
            modifier = Modifier.weight(1f).testTag("save_plan_only_button"),
          ) {
            Text("ذخیره قرارداد")
          }
          Button(
            onClick = {
              scope.launch {
                val plan = buildPlanEntity(
                  symbol = symbol.ifBlank { "بدون نماد" },
                  market = market,
                  direction = direction,
                  hypothesis = hypothesis,
                  whySucceed = whySucceed,
                  whyFail = whyFail,
                  opposingEvidence = opposingEvidence,
                  invalidationCriteria = invalidationCriteria,
                  worstOutcome = worstOutcome,
                  entry = entryPrice,
                  stop = stopPrice,
                  target = targetPrice,
                  riskPct = riskPct,
                  size = PersianUtils.parseLocalizedDouble(positionSizeStr),
                  strategy = strategy,
                  duration = expectedDuration,
                  behavioralCondition = behavioralCondition,
                  readiness = evaluation.status.labelFa,
                  reasons = evaluation.reasons.joinToString("\n"),
                  rules = rules,
                )
                container.repository.saveStandaloneTradePlan(plan)
                onCreateTradeFromPlan(plan.id)
              }
            },
            modifier = Modifier.weight(1.4f).testTag("proceed_to_journal_button"),
          ) {
            Text("ثبت در ژورنال با قرارداد")
          }
        }
        savedMessage?.let {
          Spacer(modifier = Modifier.height(6.dp))
          Text(it, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.success)
        }
      }

      if (allSnapshots.isNotEmpty()) {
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

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

private fun buildPlanEntity(
  symbol: String,
  market: String,
  direction: String,
  hypothesis: String,
  whySucceed: String,
  whyFail: String,
  opposingEvidence: String,
  invalidationCriteria: String,
  worstOutcome: String,
  entry: Double?,
  stop: Double?,
  target: Double?,
  riskPct: Double?,
  size: Double?,
  strategy: String,
  duration: String,
  behavioralCondition: String,
  readiness: String,
  reasons: String,
  rules: List<com.example.data.entities.TradingRuleEntity>,
): TradePlanEntity {
  val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  val snapshot =
    rules.filter { it.enabled }.joinToString("; ") { "${it.name}(v${it.version}=${it.ruleValue ?: "فعال"})" }
  return TradePlanEntity(
    id = UUID.randomUUID().toString(),
    tradeId = null,
    symbol = symbol,
    market = market,
    direction = direction,
    originalHypothesis = hypothesis,
    whySucceed = whySucceed,
    whyFail = whyFail,
    opposingEvidence = opposingEvidence,
    invalidationCriteria = invalidationCriteria,
    worstPlausibleOutcome = worstOutcome,
    plannedEntryPrice = entry,
    plannedStopLoss = stop,
    plannedTargetPrice = target,
    plannedRisk = riskPct,
    plannedPositionSize = size,
    strategy = strategy,
    expectedDuration = duration,
    behavioralCondition = behavioralCondition,
    readinessResult = readiness,
    readinessReasons = reasons,
    checklistAnswersJson = moshi.adapter(String::class.java).toJson(readiness),
    ruleSnapshotJson = snapshot,
    createdAt = System.currentTimeMillis(),
  )
}

@Composable
private fun ChecklistSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
