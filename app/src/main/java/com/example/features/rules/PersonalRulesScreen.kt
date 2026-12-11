package com.example.features.rules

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.TradingRuleEntity
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalRulesScreen(
  container: AppContainer,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val rules by container.repository.rulesFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val scope = rememberCoroutineScope()

  var editingRule by remember { mutableStateOf<TradingRuleEntity?>(null) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var deletingRule by remember { mutableStateOf<TradingRuleEntity?>(null) }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "قانون اساسی معامله‌گر",
        subtitle = "قوانین شخصی نسخه‌بندی‌شده",
        onBackClick = onBack,
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = {
          editingRule = null
          showCreateDialog = true
        },
        modifier = Modifier.testTag("add_rule_fab"),
      ) {
        Icon(Icons.Outlined.Add, contentDescription = "افزودن قانون جدید")
      }
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        TradePauseCard {
          Text(
            "حفاظت از تاریخچه تصمیم‌ها",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            "هر تغییر در قوانین نسخه آن را افزایش می‌دهد تا تصمیم‌ها و قراردادهای معاملاتی گذشته با قوانین زمان خودشان معتبر باقی بمانند.",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        }
      }

      if (rules.isEmpty()) {
        item {
          EmptyStateView(
            icon = Icons.Outlined.Gavel,
            title = "هنوز قانونی ثبت نشده است",
            description = "با دکمه + اولین قانون معامله‌گری شخصی خود را بسازید.",
          )
        }
      } else {
        items(rules, key = { it.id }) { rule ->
          TradePauseCard {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(rule.name, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  StatusBadge(
                    text = "اولویت ${PersianUtils.formatInt(rule.priority, numeralStyle)}",
                    color = TradePauseTheme.colors.info,
                  )
                  StatusBadge(
                    text = "نسخه ${PersianUtils.formatInt(rule.version, numeralStyle)}",
                    color = TradePauseTheme.colors.cognitivePurple,
                  )
                  rule.ruleValue?.let { v ->
                    StatusBadge(
                      text = "مقدار: ${PersianUtils.formatNumber(v, 2, numeralStyle)}",
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
              Switch(
                checked = rule.enabled,
                onCheckedChange = { enabled ->
                  scope.launch {
                    container.repository.upsertRule(rule.copy(enabled = enabled), isEdit = true)
                  }
                },
              )
            }
            if (rule.description.isNotBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(rule.description, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              IconButton(
                onClick = {
                  editingRule = rule
                  showCreateDialog = true
                },
              ) {
                Icon(Icons.Outlined.Edit, contentDescription = "ویرایش قانون")
              }
              IconButton(onClick = { deletingRule = rule }) {
                Icon(Icons.Outlined.Delete, contentDescription = "حذف قانون", tint = TradePauseTheme.colors.danger)
              }
            }
          }
        }
      }
      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }

  if (showCreateDialog) {
    RuleEditorDialog(
      initial = editingRule,
      onDismiss = { showCreateDialog = false },
      onSave = { ruleEntity, isEdit ->
        scope.launch {
          container.repository.upsertRule(ruleEntity, isEdit)
          showCreateDialog = false
        }
      },
    )
  }

  deletingRule?.let { target ->
    ConfirmActionDialog(
      title = "حذف قانون شخصی",
      message = "آیا از حذف قانون «${target.name}» اطمینان دارید؟",
      confirmLabel = "حذف قانون",
      isDestructive = true,
      onConfirm = {
        scope.launch {
          container.repository.deleteRule(target.id, target.name)
          deletingRule = null
        }
      },
      onDismiss = { deletingRule = null },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleEditorDialog(
  initial: TradingRuleEntity?,
  onDismiss: () -> Unit,
  onSave: (TradingRuleEntity, Boolean) -> Unit,
) {
  val ruleTypes =
    listOf(
      "MAX_RISK_PCT" to "سقف ریسک معامله (٪)",
      "MAX_DAILY_LOSS_PCT" to "سقف زیان روزانه (٪)",
      "MAX_DAILY_TRADES" to "حداکثر تعداد معامله روزانه",
      "MIN_RR" to "حداقل نسبت R:R",
      "MAX_CONSECUTIVE_LOSSES" to "حداکثر ضرر پیاپی",
      "REQUIRE_STOP_LOSS" to "الزام به حد ضرر",
      "CUSTOM" to "قانون سفارشی",
    )

  var name by remember { mutableStateOf(initial?.name ?: "") }
  var description by remember { mutableStateOf(initial?.description ?: "") }
  var ruleType by remember { mutableStateOf(initial?.ruleType ?: "CUSTOM") }
  var valueStr by remember { mutableStateOf(initial?.ruleValue?.toString() ?: "") }
  var priorityStr by remember { mutableStateOf((initial?.priority ?: 1).toString()) }

  val requiresNumericValue =
    ruleType in setOf("MAX_RISK_PCT", "MAX_DAILY_LOSS_PCT", "MAX_DAILY_TRADES", "MIN_RR", "MAX_CONSECUTIVE_LOSSES")
  val parsedValue = PersianUtils.parseLocalizedDouble(valueStr)
  val valueError: String? =
    when {
      ruleType == "REQUIRE_STOP_LOSS" -> null
      valueStr.isBlank() -> if (requiresNumericValue) "مقدار عددی برای این نوع قانون الزامی است." else null
      parsedValue == null || !parsedValue.isFinite() -> "عدد معتبر وارد کنید."
      ruleType in setOf("MAX_RISK_PCT", "MAX_DAILY_LOSS_PCT") && (parsedValue <= 0.0 || parsedValue > 100.0) ->
        "درصد باید بزرگ‌تر از ۰ و حداکثر ۱۰۰ باشد."
      ruleType in setOf("MAX_DAILY_TRADES", "MAX_CONSECUTIVE_LOSSES") &&
        (parsedValue < 1.0 || PersianUtils.parseLocalizedInt(valueStr) == null) ->
        "عدد صحیح ۱ یا بیشتر وارد کنید."
      parsedValue <= 0.0 -> "مقدار باید بزرگ‌تر از صفر باشد."
      else -> null
    }

  val parsedPriority = PersianUtils.parseLocalizedInt(priorityStr)
  val priorityError: String? =
    when {
      priorityStr.isBlank() -> "اولویت الزامی است."
      parsedPriority == null || parsedPriority !in 1..99 -> "عدد صحیح بین ۱ تا ۹۹ وارد کنید."
      else -> null
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = TradePauseTheme.colors.cardSurface,
    title = { Text(if (initial == null) "افزودن قانون جدید" else "ویرایش قانون") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("عنوان قانون") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ruleTypes.forEach { (typeId, label) ->
            FilterChip(selected = ruleType == typeId, onClick = { ruleType = typeId }, label = { Text(label) })
          }
        }
        if (ruleType != "REQUIRE_STOP_LOSS") {
          OutlinedTextField(
            value = valueStr,
            onValueChange = { valueStr = it },
            label = { Text(if (requiresNumericValue) "مقدار عددی آستانه *" else "مقدار عددی آستانه (اختیاری)") },
            isError = valueError != null,
            supportingText = valueError?.let { err -> { Text(err) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        OutlinedTextField(
          value = priorityStr,
          onValueChange = { priorityStr = it },
          label = { Text("اولویت (۱ تا ۹۹)") },
          isError = priorityError != null,
          supportingText = priorityError?.let { err -> { Text(err) } },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("توضیحات") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val now = System.currentTimeMillis()
          val entity =
            TradingRuleEntity(
              id = initial?.id ?: UUID.randomUUID().toString(),
              name = name.trim(),
              description = description.trim(),
              ruleType = ruleType,
              ruleValue = if (ruleType == "REQUIRE_STOP_LOSS" || valueStr.isBlank()) null else parsedValue,
              enabled = initial?.enabled ?: true,
              priority = parsedPriority!!,
              version = initial?.version ?: 1,
              createdAt = initial?.createdAt ?: now,
              updatedAt = now,
            )
          onSave(entity, initial != null)
        },
        enabled = name.isNotBlank() && valueError == null && priorityError == null,
      ) {
        Text("ذخیره")
      }
    },
    dismissButton = { OutlinedButton(onClick = onDismiss) { Text("انصراف") } },
  )
}
