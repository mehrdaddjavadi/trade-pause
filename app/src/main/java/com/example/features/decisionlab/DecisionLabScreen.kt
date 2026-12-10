package com.example.features.decisionlab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.core.content.ScenarioItem
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DecisionLabScreen(
  conceptFilterId: String?,
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onBack: () -> Unit,
) {
  val progressList by container.repository.learningProgressFlow.collectAsState(initial = emptyList())
  val allScenarios = remember { container.contentRepository.getScenarios() }
  val scope = rememberCoroutineScope()

  var difficultyFilter by remember { mutableStateOf("همه") }
  var onlyUncompleted by remember { mutableStateOf(false) }
  var activeScenario by remember {
    mutableStateOf<ScenarioItem?>(
      if (!conceptFilterId.isNullOrBlank()) {
        allScenarios.firstOrNull { it.conceptId == conceptFilterId }
      } else {
        null
      }
    )
  }

  val completedMap =
    remember(progressList) {
      progressList.filter { it.contentType == "SCENARIO" }.associateBy { it.contentId }
    }

  val filteredScenarios =
    remember(allScenarios, conceptFilterId, difficultyFilter, onlyUncompleted, completedMap) {
      allScenarios.filter { s ->
        val matchesConcept = conceptFilterId.isNullOrBlank() || s.conceptId == conceptFilterId
        val matchesDiff = difficultyFilter == "همه" || s.difficulty == difficultyFilter
        val matchesDone = !onlyUncompleted || completedMap[s.scenarioId]?.completed != true
        matchesConcept && matchesDiff && matchesDone
      }
    }

  val current = activeScenario
  if (current != null) {
    val existingAttempt = completedMap[current.scenarioId]
    var selectedOptId by remember(current.scenarioId) { mutableStateOf(existingAttempt?.selectedOptionId) }
    var reflectionNote by remember(current.scenarioId) { mutableStateOf(existingAttempt?.reflectionNote ?: "") }
    var savedMsg by remember(current.scenarioId) { mutableStateOf<String?>(null) }

    Scaffold(
      topBar = {
        TradePauseTopBar(
          title = current.scenarioId,
          subtitle = current.conceptFa,
          onBackClick = { activeScenario = null },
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
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            StatusBadge(text = current.difficulty, color = TradePauseTheme.colors.warning)
            StatusBadge(text = current.marketContext, color = TradePauseTheme.colors.info)
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(current.titleFa, style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(6.dp))
          Text(current.scenarioFa, style = MaterialTheme.typography.bodyLarge)
          Spacer(modifier = Modifier.height(8.dp))
          Text(current.promptFa, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }

        current.options.forEach { opt ->
          val isChosen = selectedOptId == opt.optionId
          val isPreferred = opt.optionId == current.processPreferredOption
          val borderColor =
            when {
              selectedOptId != null && isPreferred -> TradePauseTheme.colors.success
              isChosen -> TradePauseTheme.colors.warning
              else -> TradePauseTheme.colors.divider
            }
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .clickable {
                  selectedOptId = opt.optionId
                  scope.launch {
                    container.repository.recordScenarioAttempt(
                      scenarioId = current.scenarioId,
                      selectedOptionId = opt.optionId,
                      reflectionNote = reflectionNote,
                    )
                  }
                }
                .testTag("scenario_option_${opt.optionId}"),
            shape = MaterialTheme.shapes.medium,
            color =
              if (isChosen) borderColor.copy(alpha = 0.14f)
              else TradePauseTheme.colors.cardSurface,
            border = BorderStroke(if (isChosen || (selectedOptId != null && isPreferred)) 1.5.dp else 1.dp, borderColor),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("گزینه ${opt.optionId}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (selectedOptId != null) {
                  StatusBadge(
                    text = opt.processQuality,
                    color = if (isPreferred) TradePauseTheme.colors.success else TradePauseTheme.colors.warning,
                  )
                }
              }
              Text(opt.textFa, style = MaterialTheme.typography.bodyMedium)
              if (selectedOptId != null && (isChosen || isPreferred)) {
                Text(opt.feedbackFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
              }
            }
          }
        }

        if (selectedOptId != null) {
          TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
            Text("توضیح علمی و اقدام اصلاحی", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(current.explanationFa, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text("تمرین پیشنهادی: ${current.learningActionFa}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.success)
            Spacer(modifier = Modifier.height(8.dp))
            Text("پرسش بازاندیشی: ${current.reflectionQuestionFa}", style = MaterialTheme.typography.titleSmall, color = TradePauseTheme.colors.warning)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
              value = reflectionNote,
              onValueChange = { reflectionNote = it },
              label = { Text("پاسخ و یادداشت شخصی شما") },
              minLines = 2,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onOpenConcept(current.conceptId) },
                modifier = Modifier.weight(1f),
              ) {
                Text("مطالعه مفهوم")
              }
              Button(
                onClick = {
                  scope.launch {
                    container.repository.recordScenarioAttempt(
                      scenarioId = current.scenarioId,
                      selectedOptionId = selectedOptId!!,
                      reflectionNote = reflectionNote,
                    )
                    savedMsg = "پاسخ و بازاندیشی ذخیره شد."
                  }
                },
                modifier = Modifier.weight(1f),
              ) {
                Text("ذخیره یادداشت")
              }
            }
            savedMsg?.let {
              Spacer(modifier = Modifier.height(4.dp))
              Text(it, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.success)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(current.disclaimerFa, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
          }
        }
      }
    }
    return
  }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "آزمایشگاه تصمیم‌گیری",
        subtitle = "۱۰۰ سناریوی تعاملی با حفظ سطح دشواری",
        onBackClick = onBack,
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("همه", "مقدماتی", "متوسط", "پیشرفته").forEach { diff ->
            FilterChip(
              selected = difficultyFilter == diff,
              onClick = { difficultyFilter = diff },
              label = { Text(diff) },
            )
          }
          FilterChip(
            selected = onlyUncompleted,
            onClick = { onlyUncompleted = !onlyUncompleted },
            label = { Text("فقط تمرین‌نشده‌ها") },
          )
        }
      }

      items(filteredScenarios, key = { it.scenarioId }) { sc ->
        val done = completedMap[sc.scenarioId]?.completed == true
        TradePauseCard(onClick = { activeScenario = sc }) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("${sc.scenarioId} • ${sc.conceptFa}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              StatusBadge(text = sc.difficulty, color = TradePauseTheme.colors.warning)
              if (done) StatusBadge(text = "تکمیل‌شده", color = TradePauseTheme.colors.success)
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(sc.titleFa, style = MaterialTheme.typography.titleSmall)
          Text(sc.scenarioFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        }
      }
      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }
}
