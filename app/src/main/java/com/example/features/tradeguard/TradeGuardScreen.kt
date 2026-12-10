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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.TradePlanEntity
import com.example.domain.engines.PreTradeChecklistInput
import com.example.domain.engines.ReadinessStatus
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.launch
import java.util.Calendar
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
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val scope = rememberCoroutineScope()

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

  val todayTrades =
    remember(trades) {
      val cal = Calendar.getInstance()
      val y = cal.get(Calendar.YEAR)
      val d = cal.get(Calendar.DAY_OF_YEAR)
      trades.filter { t ->
        cal.timeInMillis = t.entryDate
        cal.get(Calendar.YEAR) == y && cal.get(Calendar.DAY_OF_YEAR) == d
      }
    }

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
      worstOutcome, rules, todayTrades, trades,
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
        todayTrades = todayTrades,
        recentClosedTrades = trades,
      )
    }

  val statusColor: Color =
    when (evaluation.status) {
      ReadinessStatus.READY -> TradePauseTheme.colors.success
      ReadinessStatus.NEEDS_REVIEW -> TradePauseTheme.colors.info
      ReadinessStatus.BEHAVIORAL_WARNING -> TradePauseTheme.colors.warning
      ReadinessStatus.RULE_VIOLATION -> TradePauseTheme.colors.danger
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "محافظ معامله",
        subtitle = "ارزیابی پیش از ورود و قرارداد معاملاتی",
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

      // 9.3 Live Trade Readiness Evaluation Card
      TradePauseCard(borderColor = statusColor) {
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

      // 9.1 Pre-Trade Assessment Checklist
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

      // 9.2 Devil's Advocate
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

      // 9.4 Trading Contract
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
            label = { Text("ریسک (٪)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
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
