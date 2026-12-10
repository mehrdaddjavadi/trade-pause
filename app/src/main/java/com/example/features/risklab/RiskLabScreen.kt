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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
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

  val maxRiskRule = rules.firstOrNull { it.enabled && it.ruleType == "MAX_RISK_PCT" }?.ruleValue ?: (prefs?.defaultRiskPercent ?: 2.0)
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

  // Scenario simulator slider: +/- % stop distance or risk multiplier
  var simRiskScale by remember { mutableFloatStateOf(1.0f) }

  val baseInput =
    RiskCalculationInput(
      market = market,
      direction = direction,
      accountBalance = PersianUtils.parseLocalizedDouble(balanceStr),
      riskPercentage = PersianUtils.parseLocalizedDouble(riskPctStr),
      entryPrice = PersianUtils.parseLocalizedDouble(entryStr),
      stopLossPrice = PersianUtils.parseLocalizedDouble(stopStr),
      targetPrice = PersianUtils.parseLocalizedDouble(targetStr),
      manualPositionSize = PersianUtils.parseLocalizedDouble(manualSizeStr),
      leverage = PersianUtils.parseLocalizedDouble(leverageStr) ?: 1.0,
      feeRatePercent = PersianUtils.parseLocalizedDouble(feeStr) ?: 0.0,
      slippagePercent = PersianUtils.parseLocalizedDouble(slippageStr) ?: 0.0,
      contractMultiplier = PersianUtils.parseLocalizedDouble(multiplierStr) ?: 1.0,
      currencyConversionRate = PersianUtils.parseLocalizedDouble(conversionStr) ?: 1.0,
    )

  val result =
    remember(baseInput, maxRiskRule, minRrRule) {
      container.riskCalculatorEngine.calculate(baseInput, maxRiskRule, minRrRule)
    }

  val simulatedResult =
    remember(baseInput, simRiskScale, maxRiskRule, minRrRule) {
      val scaledRisk = (baseInput.riskPercentage ?: 1.0) * simRiskScale.toDouble()
      container.riskCalculatorEngine.calculate(
        baseInput.copy(riskPercentage = scaledRisk, manualPositionSize = null),
        maxRiskRule,
        minRrRule,
      )
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "آزمایشگاه ریسک",
        subtitle = "محاسبه‌گر اندازه پوزیشن و شبیه‌ساز سناریو",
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = balanceStr,
            onValueChange = { balanceStr = it },
            label = { Text("موجودی حساب ($currency)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_balance_input"),
          )
          OutlinedTextField(
            value = riskPctStr,
            onValueChange = { riskPctStr = it },
            label = { Text("ریسک مجاز (٪)") },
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_entry_input"),
          )
          OutlinedTextField(
            value = stopStr,
            onValueChange = { stopStr = it },
            label = { Text("حد ضرر") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("risk_stop_input"),
          )
          OutlinedTextField(
            value = targetStr,
            onValueChange = { targetStr = it },
            label = { Text("حد سود") },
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = leverageStr,
            onValueChange = { leverageStr = it },
            label = { Text("اهرم") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = feeStr,
            onValueChange = { feeStr = it },
            label = { Text("کارمزد یک‌طرفه (٪)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = slippageStr,
            onValueChange = { slippageStr = it },
            label = { Text("اسلیپیج تخمینی (٪)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        if (market == MarketCategory.FOREX) {
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = multiplierStr,
              onValueChange = { multiplierStr = it },
              label = { Text("ضریب قرارداد") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = conversionStr,
              onValueChange = { conversionStr = it },
              label = { Text("نرخ تبدیل ارز") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      if (!result.isValid) {
        TradePauseCard(borderColor = TradePauseTheme.colors.danger) {
          Text(
            text = result.errorMessage ?: "ورودی نامعتبر",
            style = MaterialTheme.typography.titleSmall,
            color = TradePauseTheme.colors.danger,
          )
        }
      } else {
        if (result.warnings.isNotEmpty()) {
          TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
            Text("هشدارهای مدیریت ریسک", style = MaterialTheme.typography.titleSmall, color = TradePauseTheme.colors.warning)
            Spacer(modifier = Modifier.height(4.dp))
            result.warnings.forEach { w ->
              Text("• $w", style = MaterialTheme.typography.bodySmall)
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "حجم پیشنهادی (واحد)",
            value = PersianUtils.formatNumber(result.calculatedPositionUnits, 4, numeralStyle),
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "مقدار ریسک مالی",
            value = PersianUtils.formatMoney(result.monetaryRisk, currency, 2, numeralStyle),
            accentColor = TradePauseTheme.colors.warning,
            modifier = Modifier.weight(1f),
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "سود خالص تخمینی",
            value = PersianUtils.formatMoney(result.netPotentialProfit, currency, 2, numeralStyle, signed = true),
            accentColor = TradePauseTheme.colors.success,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "زیان خالص تخمینی",
            value = PersianUtils.formatMoney(-result.netPotentialLoss, currency, 2, numeralStyle),
            accentColor = TradePauseTheme.colors.danger,
            modifier = Modifier.weight(1f),
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MetricTile(
            label = "نسبت R:R",
            value = result.riskToRewardRatio?.let { PersianUtils.formatNumber(it, 2, numeralStyle) } ?: "—",
            accentColor = TradePauseTheme.colors.info,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "مارجین تخمینی",
            value = result.estimatedMarginRequired?.let { PersianUtils.formatMoney(it, currency, 2, numeralStyle) } ?: "—",
            accentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
          )
        }

        TradePauseCard {
          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("جزئیات برآورد هزینه و مفروضات", style = MaterialTheme.typography.titleSmall)
            StatusBadge(text = "محاسبه برآوردی", color = TradePauseTheme.colors.info)
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "کارمزد رفت‌وبرگشت تخمینی: ${PersianUtils.formatMoney(result.estimatedFees, currency, 2, numeralStyle)} | اسلیپیج تخمینی: ${
              PersianUtils.formatMoney(result.estimatedSlippageCost, currency, 2, numeralStyle)
            }",
            style = MaterialTheme.typography.bodySmall,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(result.assumptionsNote, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
        }

        // 10.3 Scenario Simulator
        TradePauseCard {
          Text("شبیه‌ساز سناریوی ریسک", style = MaterialTheme.typography.titleMedium)
          Text(
            "ضریب تغییر ریسک: ${PersianUtils.formatNumber(simRiskScale.toDouble(), 2, numeralStyle)}x (ریسک معادل: ${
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
            Text(
              "در این سناریو: حجم = ${PersianUtils.formatNumber(simulatedResult.calculatedPositionUnits, 4, numeralStyle)} | سود خالص = ${
                PersianUtils.formatMoney(simulatedResult.netPotentialProfit, currency, 2, numeralStyle)
              } | زیان خالص = ${PersianUtils.formatMoney(-simulatedResult.netPotentialLoss, currency, 2, numeralStyle)}",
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
