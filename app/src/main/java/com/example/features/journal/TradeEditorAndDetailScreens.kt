package com.example.features.journal

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.PersianUtils
import com.example.data.entities.RuleAdherenceStatus
import com.example.data.entities.StopLossStatus
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradePlanEntity
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradeEditorScreen(
  tradeId: String?,
  planId: String?,
  container: AppContainer,
  onSaved: (String) -> Unit,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val scope = rememberCoroutineScope()

  val activeTradeId = remember(tradeId) { tradeId ?: UUID.randomUUID().toString() }
  val attachments by container.repository.observeAttachmentsForTrade(activeTradeId).collectAsState(initial = emptyList())

  var loadedPlan by remember { mutableStateOf<TradePlanEntity?>(null) }
  var existingTrade by remember { mutableStateOf<TradeEntity?>(null) }

  var market by remember { mutableStateOf(prefs?.preferredMarket ?: "رمزارز") }
  var asset by remember { mutableStateOf("") }
  var symbol by remember { mutableStateOf("") }
  var direction by remember { mutableStateOf("LONG") }
  var strategy by remember { mutableStateOf("") }
  var entryPriceStr by remember { mutableStateOf("") }
  var exitPriceStr by remember { mutableStateOf("") }
  var stopLossStr by remember { mutableStateOf("") }
  var takeProfitStr by remember { mutableStateOf("") }
  var positionSizeStr by remember { mutableStateOf("") }
  var leverageStr by remember { mutableStateOf("1") }
  var feesStr by remember { mutableStateOf("0") }
  var netResultStr by remember { mutableStateOf("") }
  var balanceBeforeStr by remember { mutableStateOf(prefs?.defaultBalance?.toString() ?: "") }
  var balanceAfterStr by remember { mutableStateOf("") }
  var riskPctStr by remember { mutableStateOf((prefs?.defaultRiskPercent ?: 1.0).toString()) }
  var emotionalState by remember { mutableStateOf("آرام و متمرکز") }
  var entryRationale by remember { mutableStateOf("") }
  var exitRationale by remember { mutableStateOf("") }
  var mistakes by remember { mutableStateOf("") }
  var lessons by remember { mutableStateOf("") }
  var ruleAdherenceStatus by remember { mutableStateOf(RuleAdherenceStatus.UNKNOWN) }
  var violatedRules by remember { mutableStateOf("") }
  var stopLossStatus by remember { mutableStateOf(StopLossStatus.UNKNOWN) }
  var tradeCurrency by remember(prefs?.baseCurrency) { mutableStateOf(prefs?.baseCurrency ?: "USDT") }
  var validationError by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(tradeId, planId) {
    if (!tradeId.isNullOrBlank()) {
      val t = container.database.tradeDao().getTradeById(tradeId)
      if (t != null) {
        existingTrade = t
        market = t.market
        asset = t.asset
        symbol = t.symbol
        direction = t.direction
        strategy = t.strategy
        entryPriceStr = t.entryPrice?.toString() ?: ""
        exitPriceStr = t.exitPrice?.toString() ?: ""
        stopLossStr = t.stopLoss?.toString() ?: ""
        takeProfitStr = t.takeProfit?.toString() ?: ""
        positionSizeStr = t.positionSize?.toString() ?: ""
        leverageStr = t.leverage.toString()
        feesStr = t.fees.toString()
        netResultStr = t.netResult?.toString() ?: ""
        balanceBeforeStr = t.balanceBefore?.toString() ?: ""
        balanceAfterStr = t.balanceAfter?.toString() ?: ""
        riskPctStr = t.riskPercentage?.toString() ?: ""
        emotionalState = t.emotionalState
        entryRationale = t.entryRationale
        exitRationale = t.exitRationale
        mistakes = t.mistakes
        lessons = t.lessons
        ruleAdherenceStatus = t.resolvedRuleAdherenceStatus()
        violatedRules = t.violatedRulesSummary
        val parsedSlStatus =
          runCatching { StopLossStatus.valueOf(t.stopLossStatus) }.getOrDefault(StopLossStatus.UNKNOWN)
        stopLossStatus =
          if ((t.stopLoss ?: 0.0) > 0.0) StopLossStatus.STOP_LOSS_DEFINED else parsedSlStatus
        if (t.baseCurrency.isNotBlank()) {
          tradeCurrency = t.baseCurrency
        }
      }
      loadedPlan = container.database.tradeDao().getPlanForTradeOnce(tradeId)
    } else if (!planId.isNullOrBlank()) {
      val p = container.database.tradeDao().getAllPlansOnce().firstOrNull { it.id == planId }
      if (p != null) {
        loadedPlan = p
        market = p.market
        symbol = p.symbol
        direction = p.direction
        strategy = p.strategy
        entryPriceStr = p.plannedEntryPrice?.toString() ?: ""
        stopLossStr = p.plannedStopLoss?.toString() ?: ""
        takeProfitStr = p.plannedTargetPrice?.toString() ?: ""
        positionSizeStr = p.plannedPositionSize?.toString() ?: ""
        riskPctStr = p.plannedRisk?.toString() ?: ""
        entryRationale = p.originalHypothesis
        emotionalState = p.behavioralCondition.ifBlank { "آرام و متمرکز" }
        stopLossStatus =
          if ((p.plannedStopLoss ?: 0.0) > 0.0) StopLossStatus.STOP_LOSS_DEFINED
          else StopLossStatus.UNKNOWN
      }
    }
  }

  val entryPrice = parsePositive(entryPriceStr)
  val exitPrice = parsePositive(exitPriceStr)
  val stopPrice = parsePositive(stopLossStr)
  val takeProfitPrice = parsePositive(takeProfitStr)
  val positionSize = parsePositive(positionSizeStr)
  val leverage = if (leverageStr.isBlank()) 1.0 else parsePositive(leverageStr)
  val fees = if (feesStr.isBlank()) 0.0 else parseNonNegative(feesStr)
  val netResult = PersianUtils.parseLocalizedDouble(netResultStr)
  val balanceBefore = parseNonNegative(balanceBeforeStr)
  val balanceAfter = parseNonNegative(balanceAfterStr)
  val riskPct = parseRiskPct(riskPctStr)

  val entryInvalid = entryPriceStr.isNotBlank() && entryPrice == null
  val exitInvalid = exitPriceStr.isNotBlank() && exitPrice == null
  val stopSyntaxInvalid = stopLossStr.isNotBlank() && stopPrice == null
  val stopDirectionInvalid =
    entryPrice != null &&
      stopPrice != null &&
      if (direction == "LONG") stopPrice >= entryPrice else stopPrice <= entryPrice
  val tpSyntaxInvalid = takeProfitStr.isNotBlank() && takeProfitPrice == null
  val tpDirectionInvalid =
    entryPrice != null &&
      takeProfitPrice != null &&
      if (direction == "LONG") takeProfitPrice <= entryPrice else takeProfitPrice >= entryPrice
  val sizeInvalid = positionSizeStr.isNotBlank() && positionSize == null
  val riskInvalid = riskPctStr.isNotBlank() && riskPct == null
  val leverageInvalid = leverageStr.isNotBlank() && leverage == null
  val feesInvalid = feesStr.isNotBlank() && fees == null
  val netResultInvalid = netResultStr.isNotBlank() && netResult == null
  val balBeforeInvalid = balanceBeforeStr.isNotBlank() && balanceBefore == null
  val balAfterInvalid = balanceAfterStr.isNotBlank() && balanceAfter == null

  val hasAnyInvalidField =
    entryInvalid ||
      exitInvalid ||
      stopSyntaxInvalid ||
      stopDirectionInvalid ||
      tpSyntaxInvalid ||
      tpDirectionInvalid ||
      sizeInvalid ||
      riskInvalid ||
      leverageInvalid ||
      feesInvalid ||
      netResultInvalid ||
      balBeforeInvalid ||
      balAfterInvalid

  // Zero-permission Photo Picker
  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        scope.launch {
          if (existingTrade == null) {
            val now = System.currentTimeMillis()
            val draft =
              TradeEntity(
                id = activeTradeId,
                market = market,
                asset = asset,
                symbol = symbol.ifBlank { "پیش‌نویس" },
                direction = direction,
                strategy = strategy,
                entryPrice = null,
                exitPrice = null,
                stopLoss = null,
                takeProfit = null,
                positionSize = null,
                netResult = null,
                riskPercentage = null,
                entryDate = now,
                emotionalState = emotionalState,
                entryRationale = entryRationale,
                ruleAdherence = false,
                ruleAdherenceStatus = RuleAdherenceStatus.UNKNOWN.name,
                stopLossStatus = stopLossStatus.name,
                baseCurrency = tradeCurrency,
                isDraft = true,
                createdAt = now,
                updatedAt = now,
              )
            container.repository.saveTradeWithOptionalPlan(draft, loadedPlan, isNew = true)
            existingTrade = draft
          }
          container.repository.attachImageFromUri(activeTradeId, uri)
        }
      }
    }

  val emotions = listOf("آرام و متمرکز", "خنثی", "منضبط", "ترس از جاماندن (FOMO)", "مضطرب", "عصبانی / انتقامی", "خسته")

  fun saveTrade(asDraft: Boolean) {
    if (hasAnyInvalidField) {
      validationError = "لطفاً مقادیر عددی نامعتبر یا جهت نادرست حد ضرر/حد سود را اصلاح کنید."
      return
    }
    validationError = null
    scope.launch {
      val now = System.currentTimeMillis()
      val resolvedSlStatus =
        when {
          stopPrice != null -> StopLossStatus.STOP_LOSS_DEFINED
          stopLossStatus == StopLossStatus.STOP_LOSS_DEFINED -> StopLossStatus.UNKNOWN
          else -> stopLossStatus
        }
      val adhered = ruleAdherenceStatus == RuleAdherenceStatus.ADHERED
      val entity =
        TradeEntity(
          id = activeTradeId,
          market = market,
          asset = asset.trim(),
          symbol = symbol.trim().ifBlank { "بدون نماد" },
          direction = direction,
          strategy = strategy.trim(),
          entryPrice = entryPrice,
          exitPrice = exitPrice,
          stopLoss = if (resolvedSlStatus == StopLossStatus.STOP_LOSS_DEFINED) stopPrice else null,
          stopLossStatus = resolvedSlStatus.name,
          takeProfit = takeProfitPrice,
          positionSize = positionSize,
          leverage = leverage ?: 1.0,
          fees = fees ?: 0.0,
          netResult = netResult,
          balanceBefore = balanceBefore,
          balanceAfter = balanceAfter,
          riskPercentage = riskPct,
          entryDate = existingTrade?.entryDate ?: now,
          exitDate = if (exitPriceStr.isNotBlank() || netResultStr.isNotBlank()) (existingTrade?.exitDate ?: now) else null,
          emotionalState = emotionalState,
          entryRationale = entryRationale.trim(),
          exitRationale = exitRationale.trim(),
          mistakes = mistakes.trim(),
          lessons = lessons.trim(),
          ruleAdherence = adhered,
          ruleAdherenceStatus = ruleAdherenceStatus.name,
          violatedRulesSummary = if (ruleAdherenceStatus == RuleAdherenceStatus.VIOLATED) violatedRules.trim() else "",
          baseCurrency = tradeCurrency,
          isDraft = asDraft,
          createdAt = existingTrade?.createdAt ?: now,
          updatedAt = now,
        )
      container.repository.saveTradeWithOptionalPlan(entity, loadedPlan, isNew = tradeId == null)
      onSaved(activeTradeId)
    }
  }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = if (tradeId == null) "ثبت معامله جدید" else "ویرایش معامله",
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
      TradePauseCard {
        Text("مشخصات دارایی و جهت", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("رمزارز", "فارکس", "بورس", "سایر").forEach { m ->
            FilterChip(selected = market == m, onClick = { market = m }, label = { Text(m) })
          }
          listOf("LONG" to "خرید (Long)", "SHORT" to "فروش (Short)").forEach { (id, lbl) ->
            FilterChip(selected = direction == id, onClick = { direction = id }, label = { Text(lbl) })
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = symbol,
            onValueChange = { symbol = it },
            label = { Text("نماد (مثلاً BTCUSDT)") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("trade_symbol_input"),
          )
          OutlinedTextField(
            value = asset,
            onValueChange = { asset = it },
            label = { Text("نام دارایی") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = strategy,
          onValueChange = { strategy = it },
          label = { Text("استراتژی") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      TradePauseCard {
        Text("قیمت‌ها، ریسک و نتیجه ($tradeCurrency)", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = entryPriceStr,
            onValueChange = {
              entryPriceStr = it
              validationError = null
            },
            label = { Text("قیمت ورود") },
            isError = entryInvalid,
            supportingText = if (entryInvalid) ({ Text("عدد مثبت معتبر") }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = exitPriceStr,
            onValueChange = {
              exitPriceStr = it
              validationError = null
            },
            label = { Text("قیمت خروج") },
            isError = exitInvalid,
            supportingText = if (exitInvalid) ({ Text("عدد مثبت معتبر") }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = stopLossStr,
            onValueChange = { newVal ->
              stopLossStr = newVal
              validationError = null
              val parsed = parsePositive(newVal)
              if (parsed != null) {
                stopLossStatus = StopLossStatus.STOP_LOSS_DEFINED
              } else if (newVal.isBlank() && stopLossStatus == StopLossStatus.STOP_LOSS_DEFINED) {
                stopLossStatus = StopLossStatus.UNKNOWN
              }
            },
            label = { Text("حد ضرر") },
            isError = stopSyntaxInvalid || stopDirectionInvalid,
            supportingText =
              when {
                stopSyntaxInvalid -> ({ Text("عدد مثبت معتبر") })
                stopDirectionInvalid -> ({
                  Text(if (direction == "LONG") "باید کمتر از ورود باشد" else "باید بیشتر از ورود باشد")
                })
                else -> null
              },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("trade_stop_loss_input"),
          )
          OutlinedTextField(
            value = takeProfitStr,
            onValueChange = {
              takeProfitStr = it
              validationError = null
            },
            label = { Text("حد سود") },
            isError = tpSyntaxInvalid || tpDirectionInvalid,
            supportingText =
              when {
                tpSyntaxInvalid -> ({ Text("عدد مثبت معتبر") })
                tpDirectionInvalid -> ({
                  Text(if (direction == "LONG") "باید بیشتر از ورود باشد" else "باید کمتر از ورود باشد")
                })
                else -> null
              },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          "وضعیت حد ضرر (تفکیک معامله بدون حد ضرر از داده ثبت‌نشده):",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StopLossStatus.entries.forEach { statusOption ->
            FilterChip(
              selected = stopLossStatus == statusOption,
              onClick = {
                stopLossStatus = statusOption
                if (statusOption != StopLossStatus.STOP_LOSS_DEFINED) {
                  stopLossStr = ""
                }
              },
              label = { Text(statusOption.labelFa) },
              modifier = Modifier.testTag("sl_status_chip_${statusOption.name.lowercase()}"),
            )
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = positionSizeStr,
            onValueChange = {
              positionSizeStr = it
              validationError = null
            },
            label = { Text("حجم پوزیشن") },
            isError = sizeInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = riskPctStr,
            onValueChange = {
              riskPctStr = it
              validationError = null
            },
            label = { Text("ریسک (٪)") },
            isError = riskInvalid,
            supportingText = if (riskInvalid) ({ Text("بین ۰ تا ۱۰۰") }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = leverageStr,
            onValueChange = {
              leverageStr = it
              validationError = null
            },
            label = { Text("اهرم") },
            isError = leverageInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = feesStr,
            onValueChange = {
              feesStr = it
              validationError = null
            },
            label = { Text("کارمزد") },
            isError = feesInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = netResultStr,
            onValueChange = {
              netResultStr = it
              validationError = null
            },
            label = { Text("سود/زیان خالص") },
            isError = netResultInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1.2f).testTag("trade_net_result_input"),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = balanceBeforeStr,
            onValueChange = {
              balanceBeforeStr = it
              validationError = null
            },
            label = { Text("موجودی قبل") },
            isError = balBeforeInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = balanceAfterStr,
            onValueChange = {
              balanceAfterStr = it
              validationError = null
            },
            label = { Text("موجودی بعد") },
            isError = balAfterInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
      }

      TradePauseCard {
        Text("وضعیت احساسی و انضباط", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          emotions.forEach { e ->
            FilterChip(selected = emotionalState == e, onClick = { emotionalState = e }, label = { Text(e) })
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("پایبندی به قوانین شخصی در این معامله:", style = MaterialTheme.typography.bodyMedium)
        Text(
          "تنها معاملاتی که وضعیت آن‌ها صریحاً «منطبق» یا «نقض» ثبت شود در امتیاز پایبندی به قوانین لحاظ می‌شوند.",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RuleAdherenceStatus.entries.forEach { statusOption ->
            FilterChip(
              selected = ruleAdherenceStatus == statusOption,
              onClick = { ruleAdherenceStatus = statusOption },
              label = { Text(statusOption.labelFa) },
              modifier = Modifier.testTag("rule_adherence_chip_${statusOption.name.lowercase()}"),
            )
          }
        }
        if (ruleAdherenceStatus == RuleAdherenceStatus.VIOLATED) {
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(
            value = violatedRules,
            onValueChange = { violatedRules = it },
            label = { Text("توضیح مغایرت با قوانین") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = entryRationale,
          onValueChange = { entryRationale = it },
          label = { Text("دلیل ورود") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = exitRationale,
          onValueChange = { exitRationale = it },
          label = { Text("دلیل خروج") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = mistakes,
          onValueChange = { mistakes = it },
          label = { Text("اشتباهات مشاهده‌شده") },
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = lessons,
          onValueChange = { lessons = it },
          label = { Text("درس آموخته‌شده") },
          modifier = Modifier.fillMaxWidth(),
        )
      }

      TradePauseCard {
        Text("تصویر نمودار (ذخیره کاملاً محلی)", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
          Text(" انتخاب تصویر از گالری (بدون مجوز دسترسی کلی)")
        }
        attachments.forEach { att ->
          val file = File(att.localUri)
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            if (file.exists() && file.length() > 0L) {
              AsyncImage(
                model = file,
                contentDescription = att.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.small),
              )
            } else {
              Text(
                "ناموجود",
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.danger,
              )
            }
            Text(att.fileName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            IconButton(onClick = { scope.launch { container.repository.removeAttachment(att) } }) {
              Icon(Icons.Outlined.Delete, contentDescription = "حذف تصویر", tint = TradePauseTheme.colors.danger)
            }
          }
        }
      }

      validationError?.let { err ->
        Text(err, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.danger)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { saveTrade(asDraft = true) },
          modifier = Modifier.weight(1f).height(48.dp).testTag("save_trade_draft_button"),
        ) {
          Text("ذخیره پیش‌نویس")
        }
        Button(
          onClick = { saveTrade(asDraft = false) },
          modifier = Modifier.weight(1.4f).height(48.dp).testTag("save_trade_final_button"),
        ) {
          Text("ثبت نهایی معامله")
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

private fun parsePositive(raw: String): Double? {
  val v = PersianUtils.parseLocalizedDouble(raw) ?: return null
  return v.takeIf { it.isFinite() && it > 0.0 }
}

private fun parseNonNegative(raw: String): Double? {
  val v = PersianUtils.parseLocalizedDouble(raw) ?: return null
  return v.takeIf { it.isFinite() && it >= 0.0 }
}

private fun parseRiskPct(raw: String): Double? {
  val v = PersianUtils.parseLocalizedDouble(raw) ?: return null
  return v.takeIf { it.isFinite() && it > 0.0 && it <= 100.0 }
}
