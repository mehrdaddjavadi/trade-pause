package com.example.features.risklab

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.domain.engines.MarketCategory
import com.example.domain.engines.RiskCalculationInput
import com.example.domain.engines.TradeDirection
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RiskLabScreen(
  container: AppContainer,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val rules by container.repository.rulesFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val currency = prefs?.baseCurrency ?: "USDT"

  val maxRiskRule =
    rules.firstOrNull { it.enabled && it.ruleType == "MAX_RISK_PCT" }?.ruleValue
      ?: (prefs?.defaultRiskPercent ?: 2.0)
  val minRrRule = rules.firstOrNull { it.enabled && it.ruleType == "MIN_RR" }?.ruleValue ?: 1.5

  var market by remember { mutableStateOf(MarketCategory.CRYPTO) }
  var direction by remember { mutableStateOf(TradeDirection.LONG) }
  var balanceStr by remember(prefs) { mutableStateOf(prefs?.defaultBalance?.toString() ?: "1000") }
  var riskPctStr by remember(prefs) { mutableStateOf((prefs?.defaultRiskPercent ?: 1.0).toString()) }
  var entryStr by remember { mutableStateOf("100") }
  var stopStr by remember { mutableStateOf("95") }
  var targetStr by remember { mutableStateOf("112") }
  var manualSizeStr by remember { mutableStateOf("") }
  var leverageStr by remember { mutableStateOf("1") }
  var feeStr by remember { mutableStateOf("0.1") }
  var slippageStr by remember { mutableStateOf("0.05") }
  var multiplierStr by remember { mutableStateOf("1") }
  var conversionStr by remember { mutableStateOf("1") }
  var showContractFields by remember { mutableStateOf(false) }

  // Scenario simulator slider: risk/size multiplier
  var simRiskScale by remember { mutableFloatStateOf(1.0f) }

  val baseInput =
    RiskCalculationInput(
      market = market,
      direction = direction,
      accountBalance = parseOptionalNumeric(balanceStr),
      riskPercentage = parseOptionalNumeric(riskPctStr),
      entryPrice = parseOptionalNumeric(entryStr),
      stopLossPrice = parseOptionalNumeric(stopStr),
      targetPrice = parseOptionalNumeric(targetStr),
      manualPositionSize = parseOptionalNumeric(manualSizeStr),
      leverage = parseRequiredNumeric(leverageStr),
      feeRatePercent = parseCostPercentNumeric(feeStr),
      slippagePercent = parseCostPercentNumeric(slippageStr),
      contractMultiplier = parseRequiredNumeric(multiplierStr),
      currencyConversionRate = parseRequiredNumeric(conversionStr),
    )

  val result =
    remember(baseInput, maxRiskRule, minRrRule) {
      container.riskCalculatorEngine.calculate(baseInput, maxRiskRule, minRrRule)
    }

  val simulatedResult =
    remember(baseInput, simRiskScale, maxRiskRule, minRrRule) {
      val simInput =
        if (baseInput.manualPositionSize != null) {
          baseInput.copy(manualPositionSize = baseInput.manualPositionSize * simRiskScale.toDouble())
        } else {
          val baseRisk = baseInput.riskPercentage
          baseInput.copy(
            riskPercentage = baseRisk?.let { it * simRiskScale.toDouble() },
            manualPositionSize = null,
          )
        }
      container.riskCalculatorEngine.calculate(simInput, maxRiskRule, minRrRule)
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "آزمایشگاه ریسک",
        subtitle = "محاسبه‌گر اندازه پوزیشن با لحاظ کارمزد و اسلیپیج",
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
        Text("بازار و جهت معامله", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MarketCategory.entries.forEach { m ->
            FilterChip(selected = market == m, onClick = { market = m }, label = { Text(m.labelFa) })
          }
          TradeDirection.entries.forEach { d ->
            FilterChip(selected = direction == d, onClick = { direction = d }, label = { Text(d.labelFa) })
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val balanceInvalid = balanceStr.isNotBlank() && (baseInput.accountBalance?.let { !it.isFinite() || it <= 0.0 } ?: false)
        val riskInvalid = riskPctStr.isNotBlank() && (baseInput.riskPercentage?.let { !it.isFinite() || it <= 0.0 || it > 100.0 } ?: false)
        val entryInvalid = entryStr.isBlank() || (baseInput.entryPrice?.let { !it.isFinite() || it <= 0.0 } ?: true)
        val stopInvalid = stopStr.isBlank() || (baseInput.stopLossPrice?.let { !it.isFinite() || it <= 0.0 } ?: true)
        val targetInvalid = targetStr.isNotBlank() && (baseInput.targetPrice?.let { !it.isFinite() || it <= 0.0 } ?: false)
        val manualSizeInvalid = manualSizeStr.isNotBlank() && (baseInput.manualPositionSize?.let { !it.isFinite() || it <= 0.0 } ?: false)
        val leverageInvalid = !baseInput.leverage.isFinite() || baseInput.leverage <= 0.0
        val feeInvalid = !baseInput.feeRatePercent.isFinite() || baseInput.feeRatePercent < 0.0 || baseInput.feeRatePercent >= 100.0
        val slippageInvalid = !baseInput.slippagePercent.isFinite() || baseInput.slippagePercent < 0.0 || baseInput.slippagePercent >= 100.0
        val multiplierInvalid = !baseInput.contractMultiplier.isFinite() || baseInput.contractMultiplier <= 0.0
        val conversionInvalid = !baseInput.currencyConversionRate.isFinite() || baseInput.currencyConversionRate <= 0.0

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = balanceStr,
            onValueChange = { balanceStr = it },
            label = { Text("موجودی حساب ($currency)") },
            isError = balanceInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_balance_input"),
          )
          OutlinedTextField(
            value = riskPctStr,
            onValueChange = { riskPctStr = it },
            label = { Text("بودجه ریسک (٪)") },
            isError = riskInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_pct_input"),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = entryStr,
            onValueChange = { entryStr = it },
            label = { Text("قیمت ورود") },
            isError = entryInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_entry_input"),
          )
          OutlinedTextField(
            value = stopStr,
            onValueChange = { stopStr = it },
            label = { Text("حد ضرر") },
            isError = stopInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_stop_input"),
          )
          OutlinedTextField(
            value = targetStr,
            onValueChange = { targetStr = it },
            label = { Text("حد سود (اختیاری)") },
            isError = targetInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_target_input"),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = manualSizeStr,
            onValueChange = { manualSizeStr = it },
            label = { Text("حجم دستی (اختیاری)") },
            isError = manualSizeInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_manual_size_input"),
          )
          OutlinedTextField(
            value = leverageStr,
            onValueChange = { leverageStr = it },
            label = { Text("اهرم") },
            isError = leverageInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_leverage_input"),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = feeStr,
            onValueChange = { feeStr = it },
            label = { Text("کارمزد یک‌طرفه (٪)") },
            isError = feeInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_fee_input"),
          )
          OutlinedTextField(
            value = slippageStr,
            onValueChange = { slippageStr = it },
            label = { Text("اسلیپیج یک‌طرفه (٪)") },
            isError = slippageInvalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_slippage_input"),
          )
        }
        Text(
          text = "کارمزد و اسلیپیج به‌صورت درصد یک‌طرفه در ورود و خروج (بر مبنای قیمت ورود و قیمت خروج) محاسبه می‌شوند.",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
          modifier = Modifier.padding(top = 4.dp),
        )

        if (market == MarketCategory.FOREX || showContractFields) {
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = multiplierStr,
              onValueChange = { multiplierStr = it },
              label = { Text("ضریب قرارداد") },
              isError = multiplierInvalid,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("risk_multiplier_input"),
            )
            OutlinedTextField(
              value = conversionStr,
              onValueChange = { conversionStr = it },
              label = { Text("نرخ تبدیل ارز") },
              isError = conversionInvalid,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("risk_conversion_input"),
            )
          }
        } else {
          TextButton(onClick = { showContractFields = true }) {
            Text("تنظیم ضریب قرارداد و نرخ تبدیل ارز")
          }
        }
      }

      if (!result.isValid) {
        TradePauseCard(
          borderColor = TradePauseTheme.colors.danger,
          modifier = Modifier.testTag("risk_error_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Outlined.ErrorOutline,
              contentDescription = "خطای ورودی",
              tint = TradePauseTheme.colors.danger,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = result.errorMessage ?: "ورودی نامعتبر است.",
              style = MaterialTheme.typography.titleSmall,
              color = TradePauseTheme.colors.danger,
            )
          }
        }
      } else {
        if (result.warnings.isNotEmpty()) {
          TradePauseCard(
            borderColor = TradePauseTheme.colors.warning,
            modifier = Modifier.testTag("risk_warnings_card"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "هشدار مدیریت ریسک",
                tint = TradePauseTheme.colors.warning,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                "هشدارهای مدیریت ریسک",
                style = MaterialTheme.typography.titleSmall,
                color = TradePauseTheme.colors.warning,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            result.warnings.forEach { w ->
              Text("• $w", style = MaterialTheme.typography.bodySmall)
            }
          }
        }

        // Row 1: Position Size & Specified Risk Budget
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = if (result.isManualPositionSize) "حجم دستی (واحد)" else "حجم پیشنهادی (واحد)",
            value = PersianUtils.formatNumber(result.calculatedPositionUnits, 4, numeralStyle),
            subtitle = "ارزش اسمی: ${PersianUtils.formatMoney(result.positionNotionalValue, currency, 2, numeralStyle)}",
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "بودجه ریسک مشخص‌شده",
            value =
              result.riskBudget?.let { PersianUtils.formatMoney(it, currency, 2, numeralStyle) }
                ?: "تعریف‌نشده",
            accentColor = TradePauseTheme.colors.warning,
            subtitle =
              if (result.isManualPositionSize) "حالت حجم دستی فعال است"
              else "مبنای محاسبه اندازه پوزیشن",
            modifier = Modifier.weight(1f),
          )
        }

        // Row 2: Stop-Loss Net Loss & Effective Risk %
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "زیان خالص تخمینی در حد ضرر",
            value = PersianUtils.formatMoney(-result.netPotentialLoss, currency, 2, numeralStyle),
            accentColor = TradePauseTheme.colors.danger,
            subtitle = "زیان ناخالص: ${PersianUtils.formatMoney(-result.potentialGrossLoss, currency, 2, numeralStyle)}",
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "درصد ریسک مؤثر (خالص)",
            value = PersianUtils.formatPercent(result.effectiveRiskPercent, 2, numeralStyle),
            accentColor =
              if (result.effectiveRiskPercent > maxRiskRule) TradePauseTheme.colors.danger
              else TradePauseTheme.colors.warning,
            subtitle = "سقف قانون شخصی: ${PersianUtils.formatPercent(maxRiskRule, 2, numeralStyle)}",
            modifier = Modifier.weight(1f),
          )
        }

        // Row 3: Target Gross & Net Profit
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "سود ناخالص تخمینی در هدف",
            value =
              if (result.hasTarget) {
                PersianUtils.formatMoney(result.potentialGrossProfit, currency, 2, numeralStyle, signed = true)
              } else {
                "—"
              },
            accentColor = TradePauseTheme.colors.info,
            subtitle = if (result.hasTarget) "پیش از کسر هزینه خروج" else "حد سود وارد نشده است",
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "سود خالص تخمینی در هدف",
            value =
              if (result.hasTarget) {
                PersianUtils.formatMoney(result.netPotentialProfit, currency, 2, numeralStyle, signed = true)
              } else {
                "—"
              },
            accentColor =
              if (!result.hasTarget || result.netPotentialProfit > 0.0) TradePauseTheme.colors.success
              else TradePauseTheme.colors.danger,
            subtitle = if (result.hasTarget) "پس از کارمزد و اسلیپیج هدف" else "حد سود وارد نشده است",
            modifier = Modifier.weight(1f),
          )
        }

        // Row 4: Net R:R & Required Margin
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "نسبت R:R خالص",
            value =
              result.netRiskToRewardRatio?.let { PersianUtils.formatNumber(it, 2, numeralStyle) }
                ?: if (result.hasTarget) "نامعتبر" else "—",
            accentColor = TradePauseTheme.colors.info,
            subtitle =
              result.grossRiskToRewardRatio?.let {
                "R:R ناخالص: ${PersianUtils.formatNumber(it, 2, numeralStyle)}"
              } ?: if (result.hasTarget) "سود خالص مثبت نیست" else "نیازمند حد سود",
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "مارجین تخمینی مورد نیاز",
            value =
              result.estimatedMarginRequired?.let {
                PersianUtils.formatMoney(it, currency, 2, numeralStyle)
              } ?: "—",
            accentColor = MaterialTheme.colorScheme.primary,
            subtitle = "تأثیر اهرم بدون مدل لیکوییدیشن",
            modifier = Modifier.weight(1f),
          )
        }

        // Detailed Breakdown Card
        TradePauseCard {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("جزئیات ناخالص، خالص و هزینه‌های معاملاتی", style = MaterialTheme.typography.titleSmall)
            StatusBadge(text = "محاسبه برآوردی", color = TradePauseTheme.colors.info)
          }
          Spacer(modifier = Modifier.height(10.dp))

          Text(
            "سناریوی حد ضرر (ورود + خروج در حد ضرر)",
            style = MaterialTheme.typography.labelLarge,
            color = TradePauseTheme.colors.danger,
          )
          Spacer(modifier = Modifier.height(4.dp))
          BreakdownRow(
            label = "زیان ناخالص فاصله قیمت",
            value = PersianUtils.formatMoney(-result.potentialGrossLoss, currency, 2, numeralStyle),
          )
          BreakdownRow(
            label = "کارمزد تخمینی در حد ضرر",
            value = PersianUtils.formatMoney(result.estimatedFeesAtStop, currency, 2, numeralStyle),
          )
          BreakdownRow(
            label = "اسلیپیج تخمینی در حد ضرر",
            value = PersianUtils.formatMoney(result.estimatedSlippageAtStop, currency, 2, numeralStyle),
          )
          BreakdownRow(
            label = "جمع هزینه‌های معاملاتی حد ضرر",
            value =
              PersianUtils.formatMoney(
                result.estimatedFeesAtStop + result.estimatedSlippageAtStop,
                currency,
                2,
                numeralStyle,
              ),
          )
          BreakdownRow(
            label = "زیان خالص کل در حد ضرر",
            value = PersianUtils.formatMoney(-result.netPotentialLoss, currency, 2, numeralStyle),
            valueColor = TradePauseTheme.colors.danger,
          )

          if (result.hasTarget) {
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 8.dp),
              color = TradePauseTheme.colors.divider,
            )
            Text(
              "سناریوی حد سود (ورود + خروج در حد سود)",
              style = MaterialTheme.typography.labelLarge,
              color = TradePauseTheme.colors.success,
            )
            Spacer(modifier = Modifier.height(4.dp))
            BreakdownRow(
              label = "سود ناخالص فاصله قیمت",
              value = PersianUtils.formatMoney(result.potentialGrossProfit, currency, 2, numeralStyle, signed = true),
            )
            BreakdownRow(
              label = "کارمزد تخمینی در حد سود",
              value = PersianUtils.formatMoney(result.estimatedFeesAtTarget, currency, 2, numeralStyle),
            )
            BreakdownRow(
              label = "اسلیپیج تخمینی در حد سود",
              value = PersianUtils.formatMoney(result.estimatedSlippageAtTarget, currency, 2, numeralStyle),
            )
            BreakdownRow(
              label = "جمع هزینه‌های معاملاتی حد سود",
              value =
                PersianUtils.formatMoney(
                  result.estimatedFeesAtTarget + result.estimatedSlippageAtTarget,
                  currency,
                  2,
                  numeralStyle,
                ),
            )
            BreakdownRow(
              label = "سود خالص کل در حد سود",
              value = PersianUtils.formatMoney(result.netPotentialProfit, currency, 2, numeralStyle, signed = true),
              valueColor =
                if (result.netPotentialProfit > 0.0) TradePauseTheme.colors.success
                else TradePauseTheme.colors.danger,
            )
          }

          HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = TradePauseTheme.colors.divider,
          )
          Text(
            result.assumptionsNote,
            style = MaterialTheme.typography.labelSmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        }

        // Scenario Simulator
        TradePauseCard {
          Text("شبیه‌ساز سناریوی ریسک", style = MaterialTheme.typography.titleMedium)
          Text(
            "ضریب تغییر اندازه/ریسک: ${PersianUtils.formatNumber(simRiskScale.toDouble(), 2, numeralStyle)}x (ریسک مؤثر: ${
              PersianUtils.formatPercent(simulatedResult.effectiveRiskPercent, 2, numeralStyle)
            })",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          Slider(
            value = simRiskScale,
            onValueChange = { simRiskScale = it },
            valueRange = 0.25f..3.0f,
          )
          if (simulatedResult.isValid) {
            val profitText =
              if (simulatedResult.hasTarget) {
                " | سود خالص = ${
                  PersianUtils.formatMoney(simulatedResult.netPotentialProfit, currency, 2, numeralStyle, signed = true)
                }"
              } else {
                ""
              }
            Text(
              "در این سناریو: حجم = ${
                PersianUtils.formatNumber(simulatedResult.calculatedPositionUnits, 4, numeralStyle)
              }$profitText | زیان خالص = ${
                PersianUtils.formatMoney(-simulatedResult.netPotentialLoss, currency, 2, numeralStyle)
              }",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun BreakdownRow(
  label: String,
  value: String,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = TradePauseTheme.colors.secondaryText,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = valueColor,
    )
  }
}

private fun parseOptionalNumeric(raw: String): Double? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return null
  return PersianUtils.parseLocalizedDouble(trimmed) ?: Double.NaN
}

private fun parseRequiredNumeric(raw: String): Double {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return Double.NaN
  return PersianUtils.parseLocalizedDouble(trimmed) ?: Double.NaN
}

private fun parseCostPercentNumeric(raw: String): Double {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return 0.0
  return PersianUtils.parseLocalizedDouble(trimmed) ?: Double.NaN
}
