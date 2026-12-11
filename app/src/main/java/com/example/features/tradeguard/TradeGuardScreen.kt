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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.example.data.entities.TradingRuleEntity
import com.example.domain.engines.ChecklistResponse
import com.example.domain.engines.PreTradeChecklistInput
import com.example.domain.engines.ReadinessStatus
import com.example.domain.engines.StartingEquityStatus
import com.example.domain.engines.TradeDirection
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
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

  LaunchedEffect(selectedDateKey, activeSnapshot, prefs?.defaultBalance) {
    if (activeSnapshot != null) {
      startingEquityInputStr = activeSnapshot.startingEquity.toString()
    } else if (startingEquityInputStr.isBlank() && prefs?.defaultBalance != null) {
      startingEquityInputStr = prefs?.defaultBalance.toString()
    }
  }

  // All pre-trade checklist items start explicitly UNKNOWN until the trader confirms each one
  var chasingRecentMove by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }
  var recoveringPreviousLoss by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }
  var hasDefinedStopLoss by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }
  var sizeMatchesCapital by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }
  var checkedOpposingEvidence by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }
  var alignsWithStrategy by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }
  var calmEmotionalState by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }
  var outsideDailyPlan by remember { mutableStateOf(ChecklistResponse.UNKNOWN) }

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
  val behavioralCondition = "آرام و متمرکز"
  var hypothesis by remember { mutableStateOf("") }
  var savedMessage by remember { mutableStateOf<String?>(null) }
  var contractValidationError by remember { mutableStateOf<String?>(null) }

  val entryPrice = parseStrictPositiveInput(entryPriceStr)
  val stopPrice = parseStrictPositiveInput(stopLossStr)
  val targetPrice = parseStrictPositiveInput(targetPriceStr)
  val positionSize = parseStrictPositiveInput(positionSizeStr)
  val riskPct = parseStrictRiskInput(riskPctStr)

  val entryInvalid = entryPriceStr.isNotBlank() && entryPrice == null
  val stopSyntaxInvalid = stopLossStr.isNotBlank() && stopPrice == null
  val targetSyntaxInvalid = targetPriceStr.isNotBlank() && targetPrice == null
  val sizeInvalid = positionSizeStr.isNotBlank() && positionSize == null
  val riskInvalid = riskPctStr.isNotBlank() && riskPct == null

  val stopDirectionInvalid =
    entryPrice != null &&
      stopPrice != null &&
      if (direction == "LONG") stopPrice >= entryPrice else stopPrice <= entryPrice

  val targetDirectionInvalid =
    entryPrice != null &&
      targetPrice != null &&
      if (direction == "LONG") targetPrice <= entryPrice else targetPrice >= entryPrice

  val hasAnyContractNumericError =
    entryInvalid ||
      stopSyntaxInvalid ||
      stopDirectionInvalid ||
      targetSyntaxInvalid ||
      targetDirectionInvalid ||
      sizeInvalid ||
      riskInvalid

  val tradeDirection = if (direction == "SHORT") TradeDirection.SHORT else TradeDirection.LONG

  val computedRR =
    remember(entryPrice, stopPrice, targetPrice, direction, stopDirectionInvalid) {
      if (entryPrice != null && stopPrice != null && targetPrice != null && !stopDirectionInvalid) {
        val risk = abs(entryPrice - stopPrice)
        val reward = if (direction == "LONG") targetPrice - entryPrice else entryPrice - targetPrice
        if (risk > 1e-9 && reward > 0.0) reward / risk else null
      } else {
        null
      }
    }

  val evaluation =
    remember(
      chasingRecentMove,
      recoveringPreviousLoss,
      hasDefinedStopLoss,
      sizeMatchesCapital,
      checkedOpposingEvidence,
      alignsWithStrategy,
      calmEmotionalState,
      outsideDailyPlan,
      tradeDirection,
      entryPrice,
      stopPrice,
      targetPrice,
      riskPct,
      computedRR,
      whySucceed,
      whyFail,
      opposingEvidence,
      invalidationCriteria,
      worstOutcome,
      rules,
      trades,
      activeSnapshot,
      selectedDateKey,
      baseCurrency,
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
            direction = tradeDirection,
            entryPrice = entryPrice,
            stopLossPrice = stopPrice,
            targetPrice = targetPrice,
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
        baseCurrency = baseCurrency,
        snapshotBaseCurrency = activeSnapshot?.baseCurrency,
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

  fun persistPlan(andCreateTrade: Boolean) {
    if (hasAnyContractNumericError) {
      contractValidationError =
        "لطفاً خطاهای عددی یا جهت حد ضرر/حد سود در قرارداد را پیش از ذخیره اصلاح کنید."
      savedMessage = null
      return
    }
    contractValidationError = null
    scope.launch {
      val plan =
        buildPlanEntity(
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
          size = positionSize,
          strategy = strategy,
          duration = expectedDuration,
          behavioralCondition = behavioralCondition,
          readiness = evaluation.status.labelFa,
          reasons = evaluation.reasons.joinToString("\n"),
          checklistResponses =
            mapOf(
              "chasingRecentMove" to chasingRecentMove.name,
              "recoveringPreviousLoss" to recoveringPreviousLoss.name,
              "hasDefinedStopLoss" to hasDefinedStopLoss.name,
              "sizeMatchesCapital" to sizeMatchesCapital.name,
              "checkedOpposingEvidence" to checkedOpposingEvidence.name,
              "alignsWithStrategy" to alignsWithStrategy.name,
              "calmEmotionalState" to calmEmotionalState.name,
              "outsideDailyPlan" to outsideDailyPlan.name,
            ),
          rules = rules,
        )
      container.repository.saveStandaloneTradePlan(plan)
      if (andCreateTrade) {
        onCreateTradeFromPlan(plan.id)
      } else {
        savedMessage = "قرارداد معاملاتی با موفقیت ذخیره شد."
      }
    }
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

      DailyEquityAndLossSection(
        selectedDateKey = selectedDateKey,
        todayDateKey = todayDateKey,
        calendarPref = calendarPref,
        numeralStyle = numeralStyle,
        baseCurrency = baseCurrency,
        defaultBalance = prefs?.defaultBalance,
        activeSnapshot = activeSnapshot,
        startingEquityInputStr = startingEquityInputStr,
        equityInputError = equityInputError,
        equityConfirmMessage = equityConfirmMessage,
        dailyRisk = dailyRisk,
        equityBadgeColor = equityBadgeColor,
        equityBadgeText = equityBadgeText,
        onPreviousDay = {
          selectedDateKey = PersianUtils.shiftLocalDateKey(selectedDateKey, -1)
          equityConfirmMessage = null
          equityInputError = null
        },
        onToday = { selectedDateKey = todayDateKey },
        onNextDay = {
          selectedDateKey = PersianUtils.shiftLocalDateKey(selectedDateKey, 1)
          equityConfirmMessage = null
          equityInputError = null
        },
        onStartingEquityChange = {
          startingEquityInputStr = it
          equityInputError = null
          equityConfirmMessage = null
        },
        onConfirmStartingEquity = {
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
      )

      ProjectedDailyRiskSection(dailyRisk = dailyRisk, numeralStyle = numeralStyle)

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

      TradePauseCard {
        Text("چک‌لیست ارزیابی پیش از معامله", style = MaterialTheme.typography.titleMedium)
        Text(
          "تمامی موارد به‌صورت پیش‌فرض «پاسخ‌داده‌نشده» هستند و نیازمند تأیید صریح شما می‌باشند.",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(6.dp))
        ChecklistResponseRow(
          label = "آیا صرفاً به دلیل رشد/حرکت اخیر قیمت وارد معامله می‌شوید؟",
          response = chasingRecentMove,
          tagPrefix = "chk_chasing",
          onResponseChange = { chasingRecentMove = it },
        )
        ChecklistResponseRow(
          label = "آیا در حال جبران ضرر قبلی هستید؟",
          response = recoveringPreviousLoss,
          tagPrefix = "chk_recovering",
          onResponseChange = { recoveringPreviousLoss = it },
        )
        ChecklistResponseRow(
          label = "آیا حد ضرر مشخص دارید؟",
          response = hasDefinedStopLoss,
          tagPrefix = "chk_stoploss",
          onResponseChange = { hasDefinedStopLoss = it },
        )
        ChecklistResponseRow(
          label = "آیا حجم معامله با سرمایه شما متناسب است؟",
          response = sizeMatchesCapital,
          tagPrefix = "chk_size",
          onResponseChange = { sizeMatchesCapital = it },
        )
        ChecklistResponseRow(
          label = "آیا دلیل مخالف تصمیم خود را بررسی کرده‌اید؟",
          response = checkedOpposingEvidence,
          tagPrefix = "chk_opposing",
          onResponseChange = { checkedOpposingEvidence = it },
        )
        ChecklistResponseRow(
          label = "آیا این معامله با استراتژی شما سازگار است؟",
          response = alignsWithStrategy,
          tagPrefix = "chk_strategy",
          onResponseChange = { alignsWithStrategy = it },
        )
        ChecklistResponseRow(
          label = "آیا در وضعیت احساسی مناسبی قرار دارید؟",
          response = calmEmotionalState,
          tagPrefix = "chk_calm",
          onResponseChange = { calmEmotionalState = it },
        )
        ChecklistResponseRow(
          label = "آیا این معامله خارج از برنامه روزانه شماست؟",
          response = outsideDailyPlan,
          tagPrefix = "chk_outside",
          onResponseChange = { outsideDailyPlan = it },
        )
      }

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
            FilterChip(
              selected = direction == id,
              onClick = { direction = id },
              label = { Text(lbl) },
              modifier = Modifier.testTag("tg_direction_${id.lowercase()}"),
            )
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
            onValueChange = {
              entryPriceStr = it
              contractValidationError = null
            },
            label = { Text("قیمت ورود") },
            isError = entryInvalid,
            supportingText = if (entryInvalid) ({ Text("عدد مثبت معتبر وارد کنید") }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tg_entry_price_input"),
          )
          OutlinedTextField(
            value = stopLossStr,
            onValueChange = {
              stopLossStr = it
              contractValidationError = null
            },
            label = { Text("حد ضرر") },
            isError = stopSyntaxInvalid || stopDirectionInvalid,
            supportingText =
              when {
                stopSyntaxInvalid -> ({ Text("عدد مثبت معتبر وارد کنید") })
                stopDirectionInvalid -> ({
                  Text(if (direction == "LONG") "باید کمتر از قیمت ورود باشد" else "باید بیشتر از قیمت ورود باشد")
                })
                else -> null
              },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tg_stop_loss_input"),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = targetPriceStr,
            onValueChange = {
              targetPriceStr = it
              contractValidationError = null
            },
            label = { Text("حد سود") },
            isError = targetSyntaxInvalid || targetDirectionInvalid,
            supportingText =
              when {
                targetSyntaxInvalid -> ({ Text("عدد مثبت معتبر وارد کنید") })
                targetDirectionInvalid -> ({
                  Text(if (direction == "LONG") "باید بیشتر از قیمت ورود باشد" else "باید کمتر از قیمت ورود باشد")
                })
                else -> null
              },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tg_target_price_input"),
          )
          OutlinedTextField(
            value = positionSizeStr,
            onValueChange = {
              positionSizeStr = it
              contractValidationError = null
            },
            label = { Text("حجم پوزیشن") },
            isError = sizeInvalid,
            supportingText = if (sizeInvalid) ({ Text("عدد مثبت معتبر وارد کنید") }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = riskPctStr,
            onValueChange = {
              riskPctStr = it
              contractValidationError = null
            },
            label = { Text("ریسک معامله جدید (٪)") },
            isError = riskInvalid,
            supportingText = if (riskInvalid) ({ Text("عدد بین ۰ تا ۱۰۰ وارد کنید") }) else null,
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
        contractValidationError?.let { err ->
          Spacer(modifier = Modifier.height(8.dp))
          Text(err, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.danger)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { persistPlan(andCreateTrade = false) },
            modifier = Modifier.weight(1f).testTag("save_plan_only_button"),
          ) {
            Text("ذخیره قرارداد")
          }
          Button(
            onClick = { persistPlan(andCreateTrade = true) },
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
        SnapshotHistoryCard(
          allSnapshots = allSnapshots,
          calendarPref = calendarPref,
          numeralStyle = numeralStyle,
        )
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

private fun parseStrictPositiveInput(raw: String): Double? {
  val parsed = PersianUtils.parseLocalizedDouble(raw) ?: return null
  return parsed.takeIf { it.isFinite() && it > 0.0 }
}

private fun parseStrictRiskInput(raw: String): Double? {
  val parsed = PersianUtils.parseLocalizedDouble(raw) ?: return null
  return parsed.takeIf { it.isFinite() && it > 0.0 && it <= 100.0 }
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
  checklistResponses: Map<String, String>,
  rules: List<TradingRuleEntity>,
): TradePlanEntity {
  val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  val mapType = Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
  val checklistJson = moshi.adapter<Map<String, String>>(mapType).toJson(checklistResponses)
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
    checklistAnswersJson = checklistJson,
    ruleSnapshotJson = snapshot,
    createdAt = System.currentTimeMillis(),
  )
}
