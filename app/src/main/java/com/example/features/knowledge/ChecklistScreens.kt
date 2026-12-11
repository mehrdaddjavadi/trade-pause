package com.example.features.knowledge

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.ChecklistItemState
import com.example.data.entities.ChecklistRunEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChecklistsSection(
  container: AppContainer,
  checklistRuns: List<ChecklistRunEntity>,
  calendarPref: CalendarPreference,
  numeralStyle: NumeralStyle,
  onOpenChecklist: (String) -> Unit,
) {
  val checklists = remember { container.contentRepository.getChecklists() }
  val stages = remember(checklists) { checklists.map { it.stageFa }.distinct() }
  var selectedStage by remember { mutableStateOf<String?>(null) }

  val latestRunByChecklist =
    remember(checklistRuns) {
      checklistRuns.groupBy { it.checklistId }.mapValues { (_, list) -> list.maxByOrNull { it.completedAt } }
    }

  val displayed =
    remember(checklists, selectedStage) {
      if (selectedStage == null) checklists else checklists.filter { it.stageFa == selectedStage }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
        Text("چک‌لیست‌های اجرایی معامله‌گر", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          "برای هر مورد وضعیت دقیق «انجام شده»، «انجام نشده» یا «نامرتبط (N/A)» را ثبت کنید. موارد نامرتبط هرگز به‌عنوان انجام‌شده حساب نمی‌شوند.",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          FilterChip(
            selected = selectedStage == null,
            onClick = { selectedStage = null },
            label = { Text("همه (${PersianUtils.formatInt(checklists.size, numeralStyle)})") },
          )
          stages.forEach { st ->
            FilterChip(
              selected = selectedStage == st,
              onClick = { selectedStage = if (selectedStage == st) null else st },
              label = { Text(st) },
            )
          }
        }
      }
    }

    items(displayed, key = { it.checklistId }) { checklist ->
      val lastRun = latestRunByChecklist[checklist.checklistId]
      val runCount = checklistRuns.count { it.checklistId == checklist.checklistId }
      TradePauseCard(
        modifier = Modifier.testTag("checklist_card_${checklist.checklistId}"),
        onClick = { onOpenChecklist(checklist.checklistId) },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${checklist.checklistId} • ${checklist.stageFa}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusBadge(
              text = "${PersianUtils.formatInt(checklist.items.size, numeralStyle)} مورد",
              color = TradePauseTheme.colors.info,
            )
            if (runCount > 0) {
              StatusBadge(
                text = "${PersianUtils.formatInt(runCount, numeralStyle)} ثبت",
                color = TradePauseTheme.colors.success,
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(checklist.titleFa, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(checklist.descriptionFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        if (lastRun != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "آخرین اجرا: ${PersianUtils.formatDate(lastRun.completedAt, calendarPref, numeralStyle, includeTime = true)} • " +
                "انجام‌شده ${PersianUtils.formatInt(lastRun.doneCount, numeralStyle)}، " +
                "انجام‌نشده ${PersianUtils.formatInt(lastRun.notDoneCount, numeralStyle)}، " +
                "N/A ${PersianUtils.formatInt(lastRun.notApplicableCount, numeralStyle)}",
            style = MaterialTheme.typography.labelSmall,
            color = TradePauseTheme.colors.success,
          )
        }
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChecklistDetailScreen(
  checklistId: String,
  container: AppContainer,
  onOpenLesson: (String) -> Unit,
  onBack: () -> Unit,
) {
  val checklist = remember(checklistId) { container.contentRepository.getChecklistById(checklistId) }
  val prefs by container.repository.preferencesFlow.collectAsState(initial = null)
  val previousRuns by
    container.repository.observeChecklistRuns(checklistId).collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI
  val scope = rememberCoroutineScope()

  // Explicitly initialize every item to NOT_DONE — never silently treated as DONE
  val itemStates =
    remember(checklistId) {
      mutableStateMapOf<String, ChecklistItemState>().apply {
        checklist?.items?.forEach { put(it.itemId, ChecklistItemState.NOT_DONE) }
      }
    }
  var notes by remember(checklistId) { mutableStateOf("") }
  var savedMessage by remember(checklistId) { mutableStateOf<String?>(null) }

  val relatedLessons =
    remember(checklist) {
      checklist?.relatedLessonIds?.mapNotNull { container.contentRepository.getLessonById(it) }.orEmpty()
    }
  val sources =
    remember(checklist) {
      container.contentRepository.getSourcesByIds(checklist?.sourceIds.orEmpty())
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = checklist?.titleFa ?: "چک‌لیست",
        subtitle = checklist?.stageFa,
        onBackClick = onBack,
      )
    }
  ) { padding ->
    if (checklist == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        EmptyStateView(
          icon = Icons.Outlined.Checklist,
          title = "چک‌لیست یافت نشد",
          description = "شناسه چک‌لیست در بسته محتوای آفلاین موجود نیست.",
          actionLabel = "بازگشت",
          onAction = onBack,
        )
      }
      return@Scaffold
    }

    val doneCount = checklist.items.count { itemStates[it.itemId] == ChecklistItemState.DONE }
    val notDoneCount = checklist.items.count { (itemStates[it.itemId] ?: ChecklistItemState.NOT_DONE) == ChecklistItemState.NOT_DONE }
    val naCount = checklist.items.count { itemStates[it.itemId] == ChecklistItemState.NOT_APPLICABLE }

    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          StatusBadge(text = checklist.checklistId, color = MaterialTheme.colorScheme.primary)
          StatusBadge(text = checklist.stageFa, color = TradePauseTheme.colors.info)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(checklist.descriptionFa, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusBadge(
            text = "انجام‌شده: ${PersianUtils.formatInt(doneCount, numeralStyle)}",
            color = TradePauseTheme.colors.success,
          )
          StatusBadge(
            text = "انجام‌نشده: ${PersianUtils.formatInt(notDoneCount, numeralStyle)}",
            color = TradePauseTheme.colors.warning,
          )
          StatusBadge(
            text = "N/A: ${PersianUtils.formatInt(naCount, numeralStyle)}",
            color = TradePauseTheme.colors.secondaryText,
          )
        }
      }

      checklist.items.forEach { item ->
        val currentState = itemStates[item.itemId] ?: ChecklistItemState.NOT_DONE
        TradePauseCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = item.itemId,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            if (item.critical) {
              StatusBadge(text = "مورد کلیدی", color = TradePauseTheme.colors.danger)
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(item.textFa, style = MaterialTheme.typography.bodyLarge)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            item.completionRule,
            style = MaterialTheme.typography.labelSmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ChecklistItemState.entries.forEach { stateOption ->
              FilterChip(
                selected = currentState == stateOption,
                onClick = { itemStates[item.itemId] = stateOption },
                modifier = Modifier.testTag("checklist_item_${item.itemId}_${stateOption.name}"),
                label = { Text(stateOption.labelFa) },
              )
            }
          }
        }
      }

      TradePauseCard {
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("یادداشت زمینه یا تصمیم (اختیاری)") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("checklist_notes_input"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = {
            scope.launch {
              container.repository.saveChecklistRun(
                checklist = checklist,
                itemStates = itemStates.toMap(),
                notes = notes,
              )
              savedMessage = "اجرای چک‌لیست با موفقیت در سوابق محلی ذخیره شد."
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("checklist_save_run_button"),
        ) {
          Icon(Icons.Outlined.Save, contentDescription = null)
          Text(" ثبت اجرای چک‌لیست")
        }
        savedMessage?.let { msg ->
          Spacer(modifier = Modifier.height(6.dp))
          Text(msg, style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.success)
        }
      }

      TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
        Text(
          text = checklist.disclaimerFa,
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
      }

      if (previousRuns.isNotEmpty()) {
        TradePauseCard {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              "سوابق اجراهای قبلی (${PersianUtils.formatInt(previousRuns.size, numeralStyle)})",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          previousRuns.forEach { run ->
            val parsedAnswers = remember(run.id) { container.repository.parseChecklistRunAnswers(run) }
            TradePauseCard(containerColor = TradePauseTheme.colors.cardSurfaceAlt) {
              Text(
                PersianUtils.formatDate(run.completedAt, calendarPref, numeralStyle, includeTime = true),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                "انجام‌شده: ${PersianUtils.formatInt(run.doneCount, numeralStyle)} | " +
                  "انجام‌نشده: ${PersianUtils.formatInt(run.notDoneCount, numeralStyle)} | " +
                  "N/A: ${PersianUtils.formatInt(run.notApplicableCount, numeralStyle)}",
                style = MaterialTheme.typography.bodySmall,
              )
              if (run.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("یادداشت: ${run.notes}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
              }
              if (parsedAnswers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  parsedAnswers.forEach { ans ->
                    val st = runCatching { ChecklistItemState.valueOf(ans.state) }.getOrDefault(ChecklistItemState.NOT_DONE)
                    val color =
                      when (st) {
                        ChecklistItemState.DONE -> TradePauseTheme.colors.success
                        ChecklistItemState.NOT_DONE -> TradePauseTheme.colors.warning
                        ChecklistItemState.NOT_APPLICABLE -> TradePauseTheme.colors.secondaryText
                      }
                    StatusBadge(text = "${ans.itemId}: ${st.labelFa}", color = color)
                  }
                }
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
          }
        }
      }

      RelatedLinksCard(
        concepts = emptyList(),
        lessons = relatedLessons,
        onOpenConcept = {},
        onOpenLesson = onOpenLesson,
      )

      ContentSourcesListCard(sources = sources)

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
