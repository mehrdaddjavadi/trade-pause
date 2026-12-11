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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.StopLossStatus
import com.example.data.entities.TradeEntity
import com.example.data.entities.TradePlanEntity
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.StatusBadge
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
  var ruleAdherence by remember { mutableStateOf(true) }
  var violatedRules by remember { mutableStateOf("") }
  var stopLossStatus by remember { mutableStateOf(StopLossStatus.UNKNOWN) }
  var tradeCurrency by remember(prefs?.baseCurrency) { mutableStateOf(prefs?.baseCurrency ?: "USDT") }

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
        ruleAdherence = t.ruleAdherence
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

  // Zero-permission Photo Picker
  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        scope.launch {
          // Ensure parent trade record exists if adding photo before final save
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
    scope.launch {
      val now = System.currentTimeMillis()
      val parsedStopLoss =
        PersianUtils.parseLocalizedDouble(stopLossStr)?.takeIf { it.isFinite() && it > 0.0 }
      val resolvedSlStatus =
        when {
          parsedStopLoss != null -> StopLossStatus.STOP_LOSS_DEFINED
          stopLossStatus == StopLossStatus.STOP_LOSS_DEFINED -> StopLossStatus.UNKNOWN
          else -> stopLossStatus
        }
      val entity =
        TradeEntity(
          id = activeTradeId,
          market = market,
          asset = asset.trim(),
          symbol = symbol.trim().ifBlank { "بدون نماد" },
          direction = direction,
          strategy = strategy.trim(),
          entryPrice = PersianUtils.parseLocalizedDouble(entryPriceStr),
          exitPrice = PersianUtils.parseLocalizedDouble(exitPriceStr),
          stopLoss = if (resolvedSlStatus == StopLossStatus.STOP_LOSS_DEFINED) parsedStopLoss else null,
          stopLossStatus = resolvedSlStatus.name,
          takeProfit = PersianUtils.parseLocalizedDouble(takeProfitStr),
          positionSize = PersianUtils.parseLocalizedDouble(positionSizeStr),
          leverage = PersianUtils.parseLocalizedDouble(leverageStr) ?: 1.0,
          fees = PersianUtils.parseLocalizedDouble(feesStr) ?: 0.0,
          netResult = PersianUtils.parseLocalizedDouble(netResultStr),
          balanceBefore = PersianUtils.parseLocalizedDouble(balanceBeforeStr),
          balanceAfter = PersianUtils.parseLocalizedDouble(balanceAfterStr),
          riskPercentage = PersianUtils.parseLocalizedDouble(riskPctStr),
          entryDate = existingTrade?.entryDate ?: now,
          exitDate = if (exitPriceStr.isNotBlank() || netResultStr.isNotBlank()) (existingTrade?.exitDate ?: now) else null,
          emotionalState = emotionalState,
          entryRationale = entryRationale.trim(),
          exitRationale = exitRationale.trim(),
          mistakes = mistakes.trim(),
          lessons = lessons.trim(),
          ruleAdherence = ruleAdherence,
          violatedRulesSummary = if (ruleAdherence) "" else violatedRules.trim(),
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
        Text("قیمت‌ها، ریسک و نتیجه", style = MaterialTheme.typography.titleMedium)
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
            value = exitPriceStr,
            onValueChange = { exitPriceStr = it },
            label = { Text("قیمت خروج") },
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
              val parsed = PersianUtils.parseLocalizedDouble(newVal)
              if (parsed != null && parsed > 0.0) {
                stopLossStatus = StopLossStatus.STOP_LOSS_DEFINED
              } else if (newVal.isBlank() && stopLossStatus == StopLossStatus.STOP_LOSS_DEFINED) {
                stopLossStatus = StopLossStatus.UNKNOWN
              }
            },
            label = { Text("حد ضرر") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("trade_stop_loss_input"),
          )
          OutlinedTextField(
            value = takeProfitStr,
            onValueChange = { takeProfitStr = it },
            label = { Text("حد سود") },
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
            onValueChange = { positionSizeStr = it },
            label = { Text("حجم پوزیشن") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = riskPctStr,
            onValueChange = { riskPctStr = it },
            label = { Text("ریسک (٪)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = leverageStr,
            onValueChange = { leverageStr = it },
            label = { Text("اهرم") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = feesStr,
            onValueChange = { feesStr = it },
            label = { Text("کارمزد") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = netResultStr,
            onValueChange = { netResultStr = it },
            label = { Text("سود/زیان خالص") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1.2f).testTag("trade_net_result_input"),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = balanceBeforeStr,
            onValueChange = { balanceBeforeStr = it },
            label = { Text("موجودی قبل") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = balanceAfterStr,
            onValueChange = { balanceAfterStr = it },
            label = { Text("موجودی بعد") },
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
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("قوانین شخصی در این معامله رعایت شد؟", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = ruleAdherence, onCheckedChange = { ruleAdherence = it })
        }
        if (!ruleAdherence) {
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

      // 11.4 Local Image Attachments via Android Photo Picker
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
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            AsyncImage(
              model = File(att.localUri),
              contentDescription = att.fileName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.small),
            )
            Text(att.fileName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            IconButton(onClick = { scope.launch { container.repository.removeAttachment(att) } }) {
              Icon(Icons.Outlined.Delete, contentDescription = "حذف تصویر", tint = TradePauseTheme.colors.danger)
            }
          }
        }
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
          StatusBadge(
            text = if (t.isDraft) "پیش‌نویس" else if (t.ruleAdherence) "منطبق با قوانین" else "نقض قانون",
            color = if (t.ruleAdherence) TradePauseTheme.colors.success else TradePauseTheme.colors.danger,
          )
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

      // Original Contract vs Actual Execution comparison (9.4 & 11.2)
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
        Text("حالت هیجانی: ${t.emotionalState.ifBlank { "ثبت‌نشده" }}", style = MaterialTheme.typography.bodySmall)
        if (t.entryRationale.isNotBlank()) Text("دلیل ورود: ${t.entryRationale}", style = MaterialTheme.typography.bodySmall)
        if (t.exitRationale.isNotBlank()) Text("دلیل خروج: ${t.exitRationale}", style = MaterialTheme.typography.bodySmall)
        if (t.mistakes.isNotBlank()) Text("اشتباهات: ${t.mistakes}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.warning)
        if (t.lessons.isNotBlank()) Text("درس آموخته‌شده: ${t.lessons}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.success)
        if (!t.ruleAdherence && t.violatedRulesSummary.isNotBlank()) {
          Text("مغایرت قوانین: ${t.violatedRulesSummary}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.danger)
        }
      }

      if (attachments.isNotEmpty()) {
        TradePauseCard {
          Text("تصاویر پیوست‌شده نمودار", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(8.dp))
          attachments.forEach { att ->
            val file = File(att.localUri)
            if (file.exists()) {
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
