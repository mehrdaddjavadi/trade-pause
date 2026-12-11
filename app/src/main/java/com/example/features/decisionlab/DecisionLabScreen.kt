package com.example.features.decisionlab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.content.ScenarioItem
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.domain.engines.DecisionLabSessionState
import com.example.domain.engines.ScenarioFilterCriteria
import com.example.domain.engines.ScenarioSelectionEngine
import com.example.domain.engines.SituationalJudgmentPerformance
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DecisionLabScreen(
  conceptFilterId: String?,
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val progressList by container.repository.learningProgressFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN

  val allScenarios = remember { container.contentRepository.getActiveScenarios() }
  val allConcepts = remember { container.contentRepository.getAllConcepts() }
  val difficultyOptions = remember { listOf("همه") + container.contentRepository.getScenarioDifficulties() }
  val marketContextOptions = remember { listOf("همه") + container.contentRepository.getScenarioMarketContexts() }
  val scope = rememberCoroutineScope()

  var selectedConceptId by remember { mutableStateOf(conceptFilterId?.takeIf { it.isNotBlank() }) }
  var conceptMenuExpanded by remember { mutableStateOf(false) }
  var difficultyFilter by remember { mutableStateOf("همه") }
  var marketContextFilter by remember { mutableStateOf("همه") }
  var onlyUncompleted by remember { mutableStateOf(false) }
  var selectedSessionSize by remember { mutableIntStateOf(10) }

  // Single-scenario preview (e.g., direct entry from ConceptDetailScreen or tapping an item in list)
  var singleScenario by remember {
    mutableStateOf<ScenarioItem?>(
      if (!conceptFilterId.isNullOrBlank()) {
        allScenarios.firstOrNull { it.conceptId == conceptFilterId }
      } else {
        null
      }
    )
  }

  // Active balanced session state
  var activeSession by remember { mutableStateOf<DecisionLabSessionState?>(null) }
  var sessionSelections by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
  var completedSessionSummary by remember { mutableStateOf<Pair<DecisionLabSessionState, SituationalJudgmentPerformance>?>(null) }

  val savedResumableSession =
    remember(prefs?.activeDecisionLabSessionJson) {
      container.repository.parseDecisionLabSession(prefs?.activeDecisionLabSessionJson)
    }

  val completedMap =
    remember(progressList) {
      progressList.filter { it.contentType == "SCENARIO" }.associateBy { it.contentId }
    }

  val situationalPerformance =
    remember(allScenarios, progressList) {
      container.scenarioSelectionEngine.computeSituationalJudgmentPerformance(
        allScenarios = allScenarios,
        progressHistory = progressList,
      )
    }

  val filteredScenarios =
    remember(
      allScenarios,
      selectedConceptId,
      difficultyFilter,
      marketContextFilter,
      onlyUncompleted,
      completedMap,
    ) {
      allScenarios.filter { s ->
        val matchesConcept = selectedConceptId.isNullOrBlank() || s.conceptId == selectedConceptId
        val matchesDiff = difficultyFilter == "همه" || s.difficulty == difficultyFilter
        val matchesMarket = marketContextFilter == "همه" || s.marketContext == marketContextFilter
        val matchesDone = !onlyUncompleted || completedMap[s.scenarioId]?.completed != true
        matchesConcept && matchesDiff && matchesMarket && matchesDone
      }
    }

  val currentFilterCriteria =
    ScenarioFilterCriteria(
      conceptId = selectedConceptId,
      difficulty = difficultyFilter.takeIf { it != "همه" },
      marketContext = marketContextFilter.takeIf { it != "همه" },
      onlyUncompleted = onlyUncompleted,
    )

  fun startBalancedSession(size: Int) {
    val result =
      container.scenarioSelectionEngine.selectBalancedScenarios(
        allScenarios = allScenarios,
        requestedCount = size,
        criteria = currentFilterCriteria,
        progressHistory = progressList,
      )
    if (result.selectedScenarios.isEmpty()) return

    val filterParts =
      buildList {
        selectedConceptId?.let { cid ->
          add(container.contentRepository.getConceptById(cid)?.titleFa ?: cid)
        }
        if (difficultyFilter != "همه") add("سطح: $difficultyFilter")
        if (marketContextFilter != "همه") add("بازار: $marketContextFilter")
        if (onlyUncompleted) add("فقط تمرین‌نشده‌ها")
      }
    val newSession =
      DecisionLabSessionState(
        sessionId = UUID.randomUUID().toString(),
        requestedCount = size,
        scenarioIds = result.selectedScenarios.map { it.scenarioId },
        currentIndex = 0,
        filterSummaryFa = filterParts.joinToString(" • "),
        shortfallNoticeFa = result.shortfallExplanationFa,
        startedAt = System.currentTimeMillis(),
      )
    sessionSelections = emptyMap()
    completedSessionSummary = null
    singleScenario = null
    activeSession = newSession
    scope.launch { container.repository.saveDecisionLabSession(newSession) }
  }

  // 1. Session Completion Summary Screen
  val summaryPair = completedSessionSummary
  if (summaryPair != null) {
    val (finishedSession, sessionPerf) = summaryPair
    BackHandler {
      completedSessionSummary = null
    }
    Scaffold(
      topBar = {
        TradePauseTopBar(
          title = "خلاصه جلسه تصمیم‌گیری",
          subtitle = "عملکرد در سناریوهای تصمیم‌گیری",
          onBackClick = { completedSessionSummary = null },
        )
      }
    ) { padding ->
      Column(
        modifier =
          Modifier.fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        TradePauseCard(
          borderColor = TradePauseTheme.colors.cognitivePurple,
          modifier = Modifier.testTag("session_summary_card"),
        ) {
          Text("نتیجه جلسه ارزیابی تصمیم‌گیری", style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              if (sessionPerf.hasSufficientData) {
                "همسویی با فرایند تصمیم‌گیری ترجیحی: ${
                  PersianUtils.formatPercent(sessionPerf.processAlignmentPercent ?: 0.0, 0, numeralStyle)
                } (${PersianUtils.formatInt(sessionPerf.preferredProcessCount, numeralStyle)} از ${
                  PersianUtils.formatInt(sessionPerf.completedScenariosCount, numeralStyle)
                } سناریو)"
              } else {
                sessionPerf.statusMessageFa
              },
            style = MaterialTheme.typography.titleMedium,
            color = TradePauseTheme.colors.cognitivePurple,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = sessionPerf.explanationFa,
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          if (finishedSession.filterSummaryFa.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "فیلترهای جلسه: ${finishedSession.filterSummaryFa}",
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.info,
            )
          }
        }

        if (sessionPerf.breakdownByDifficulty.isNotEmpty()) {
          TradePauseCard {
            Text("تفکیک بر اساس سطح دشواری", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            sessionPerf.breakdownByDifficulty.forEach { item ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(item.label, style = MaterialTheme.typography.bodySmall)
                Text(
                  "${PersianUtils.formatInt(item.preferredCount, numeralStyle)}/${
                    PersianUtils.formatInt(item.completedCount, numeralStyle)
                  } (${PersianUtils.formatPercent(item.alignmentPercent, 0, numeralStyle)})",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        if (sessionPerf.breakdownByMarketContext.isNotEmpty()) {
          TradePauseCard {
            Text("تفکیک بر اساس زمینه بازار", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            sessionPerf.breakdownByMarketContext.forEach { item ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(item.label, style = MaterialTheme.typography.bodySmall)
                Text(
                  "${PersianUtils.formatInt(item.preferredCount, numeralStyle)}/${
                    PersianUtils.formatInt(item.completedCount, numeralStyle)
                  } (${PersianUtils.formatPercent(item.alignmentPercent, 0, numeralStyle)})",
                  style = MaterialTheme.typography.labelMedium,
                  color = TradePauseTheme.colors.info,
                )
              }
            }
          }
        }

        Button(
          onClick = { completedSessionSummary = null },
          modifier = Modifier.fillMaxWidth().testTag("session_summary_done_button"),
        ) {
          Text("بازگشت به آزمایشگاه تصمیم‌گیری")
        }
      }
    }
    return
  }

  // 2. Active Scenario Runner (either multi-scenario session or single scenario)
  val session = activeSession
  val activeRunnerScenario: ScenarioItem? =
    if (session != null) {
      val targetId = session.scenarioIds.getOrNull(session.currentIndex)
      targetId?.let { container.contentRepository.getScenarioById(it) }
    } else {
      singleScenario
    }

  if (activeRunnerScenario != null) {
    val existingAttempt = completedMap[activeRunnerScenario.scenarioId]
    var selectedOptId by remember(activeRunnerScenario.scenarioId, session?.sessionId) {
      mutableStateOf(
        if (session != null) {
          sessionSelections[activeRunnerScenario.scenarioId]
        } else {
          existingAttempt?.selectedOptionId
        }
      )
    }
    var reflectionNote by remember(activeRunnerScenario.scenarioId, session?.sessionId) {
      mutableStateOf(existingAttempt?.reflectionNote ?: "")
    }
    var savedMsg by remember(activeRunnerScenario.scenarioId) { mutableStateOf<String?>(null) }

    BackHandler {
      if (session != null) {
        activeSession = null
      } else {
        singleScenario = null
      }
    }

    Scaffold(
      topBar = {
        TradePauseTopBar(
          title =
            if (session != null) {
              "سناریوی ${PersianUtils.formatInt(session.currentIndex + 1, numeralStyle)} از ${
                PersianUtils.formatInt(session.scenarioIds.size, numeralStyle)
              }"
            } else {
              activeRunnerScenario.scenarioId
            },
          subtitle =
            if (session != null) "${activeRunnerScenario.scenarioId} • ${activeRunnerScenario.conceptFa}"
            else activeRunnerScenario.conceptFa,
          onBackClick = {
            if (session != null) activeSession = null else singleScenario = null
          },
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
        if (session != null) {
          LinearProgressIndicator(
            progress = {
              (session.currentIndex + 1).toFloat() / session.scenarioIds.size.coerceAtLeast(1).toFloat()
            },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = TradePauseTheme.colors.cognitivePurple,
            trackColor = TradePauseTheme.colors.divider,
          )
          session.shortfallNoticeFa?.let { notice ->
            TradePauseCard(borderColor = TradePauseTheme.colors.warning, contentPadding = PaddingValues(10.dp)) {
              Text(notice, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.warning)
            }
          }
        }

        TradePauseCard {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            StatusBadge(text = activeRunnerScenario.difficulty, color = TradePauseTheme.colors.warning)
            StatusBadge(text = activeRunnerScenario.marketContext, color = TradePauseTheme.colors.info)
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(activeRunnerScenario.titleFa, style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(6.dp))
          Text(activeRunnerScenario.scenarioFa, style = MaterialTheme.typography.bodyLarge)
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            activeRunnerScenario.promptFa,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }

        activeRunnerScenario.options.forEach { opt ->
          val isChosen = selectedOptId == opt.optionId
          val isPreferred = opt.optionId == activeRunnerScenario.processPreferredOption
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
                  if (session != null) {
                    sessionSelections = sessionSelections + (activeRunnerScenario.scenarioId to opt.optionId)
                  }
                  scope.launch {
                    container.repository.recordScenarioAttempt(
                      scenarioId = activeRunnerScenario.scenarioId,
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
            border =
              BorderStroke(
                if (isChosen || (selectedOptId != null && isPreferred)) 1.5.dp else 1.dp,
                borderColor,
              ),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                  "گزینه ${opt.optionId}",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
                if (selectedOptId != null) {
                  StatusBadge(
                    text = opt.processQuality,
                    color = if (isPreferred) TradePauseTheme.colors.success else TradePauseTheme.colors.warning,
                  )
                }
              }
              Text(opt.textFa, style = MaterialTheme.typography.bodyMedium)
              if (selectedOptId != null && (isChosen || isPreferred)) {
                Text(
                  opt.feedbackFa,
                  style = MaterialTheme.typography.bodySmall,
                  color = TradePauseTheme.colors.secondaryText,
                )
              }
            }
          }
        }

        if (selectedOptId != null) {
          TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
            Text("توضیح علمی و اقدام اصلاحی", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(activeRunnerScenario.explanationFa, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "تمرین پیشنهادی: ${activeRunnerScenario.learningActionFa}",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.success,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              "پرسش بازاندیشی: ${activeRunnerScenario.reflectionQuestionFa}",
              style = MaterialTheme.typography.titleSmall,
              color = TradePauseTheme.colors.warning,
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
              value = reflectionNote,
              onValueChange = { reflectionNote = it },
              label = { Text("پاسخ و یادداشت شخصی شما") },
              minLines = 2,
              modifier = Modifier.fillMaxWidth().testTag("scenario_reflection_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onOpenConcept(activeRunnerScenario.conceptId) },
                modifier = Modifier.weight(1f),
              ) {
                Text("مطالعه مفهوم")
              }
              Button(
                onClick = {
                  scope.launch {
                    container.repository.recordScenarioAttempt(
                      scenarioId = activeRunnerScenario.scenarioId,
                      selectedOptionId = selectedOptId!!,
                      reflectionNote = reflectionNote,
                    )
                    savedMsg = "پاسخ و بازاندیشی ذخیره شد."
                  }
                },
                modifier = Modifier.weight(1f).testTag("scenario_save_note_button"),
              ) {
                Text("ذخیره یادداشت")
              }
            }
            savedMsg?.let {
              Spacer(modifier = Modifier.height(4.dp))
              Text(it, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.success)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              activeRunnerScenario.disclaimerFa,
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
        }

        if (session != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (session.currentIndex > 0) {
              OutlinedButton(
                onClick = {
                  val updated = session.copy(currentIndex = session.currentIndex - 1)
                  activeSession = updated
                  scope.launch { container.repository.saveDecisionLabSession(updated) }
                },
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Text("قبلی")
              }
            }
            val isLast = session.currentIndex >= session.scenarioIds.lastIndex
            Button(
              onClick = {
                if (!isLast) {
                  val updated = session.copy(currentIndex = session.currentIndex + 1)
                  activeSession = updated
                  scope.launch { container.repository.saveDecisionLabSession(updated) }
                } else {
                  val sessionScenarios =
                    session.scenarioIds.mapNotNull { container.contentRepository.getScenarioById(it) }
                  val sessionProgress =
                    sessionScenarios.mapNotNull { sc ->
                      val chosen =
                        sessionSelections[sc.scenarioId]
                          ?: completedMap[sc.scenarioId]?.selectedOptionId
                      chosen?.let { optId ->
                        com.example.data.entities.LearningProgressEntity(
                          id = "SCENARIO:${sc.scenarioId}",
                          contentId = sc.scenarioId,
                          contentType = "SCENARIO",
                          progress = 100,
                          completed = true,
                          exerciseCompleted = true,
                          selectedOptionId = optId,
                          reflectionNote = "",
                          lastViewedAt = System.currentTimeMillis(),
                        )
                      }
                    }
                  val perf =
                    container.scenarioSelectionEngine.computeSituationalJudgmentPerformance(
                      allScenarios = sessionScenarios,
                      progressHistory = sessionProgress,
                    )
                  activeSession = null
                  completedSessionSummary = session to perf
                  scope.launch { container.repository.saveDecisionLabSession(null) }
                }
              },
              enabled = selectedOptId != null,
              modifier = Modifier.weight(2f).height(48.dp).testTag("session_next_or_finish_button"),
            ) {
              Text(if (isLast) "پایان جلسه و مشاهده نتیجه" else "سناریوی بعدی")
            }
          }
        }
      }
    }
    return
  }

  // 3. Decision Lab Hub View
  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "آزمایشگاه تصمیم‌گیری",
        subtitle = "${PersianUtils.formatInt(allScenarios.size, numeralStyle)} سناریوی تصمیم‌گیری",
        onBackClick = onBack,
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Situational Judgment Performance Card (Scientifically Separate)
      item {
        TradePauseCard(
          borderColor = TradePauseTheme.colors.cognitivePurple,
          modifier = Modifier.testTag("decision_lab_performance_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("عملکرد در سناریوهای تصمیم‌گیری", style = MaterialTheme.typography.titleMedium)
              Text(
                "میزان انتخاب پاسخ‌های همسو با فرایند تصمیم‌گیری ترجیحی",
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.secondaryText,
              )
            }
            StatusBadge(
              text =
                situationalPerformance.processAlignmentPercent?.let {
                  PersianUtils.formatPercent(it, 0, numeralStyle)
                } ?: "داده ناکافی",
              color =
                if (situationalPerformance.hasSufficientData) TradePauseTheme.colors.cognitivePurple
                else TradePauseTheme.colors.disabled,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              if (situationalPerformance.hasSufficientData) {
                "${PersianUtils.formatInt(situationalPerformance.completedScenariosCount, numeralStyle)} از ${
                  PersianUtils.formatInt(allScenarios.size, numeralStyle)
                } سناریو تکمیل شده • همسویی: ${
                  PersianUtils.formatInt(situationalPerformance.preferredProcessCount, numeralStyle)
                } از ${PersianUtils.formatInt(situationalPerformance.completedScenariosCount, numeralStyle)}"
              } else {
                situationalPerformance.statusMessageFa
              },
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        }
      }

      // Resume Unfinished Session Card
      if (savedResumableSession != null && savedResumableSession.scenarioIds.isNotEmpty()) {
        item {
          TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
            Text(
              "جلسه نیمه‌تمام در انتظار ادامه",
              style = MaterialTheme.typography.titleSmall,
              color = TradePauseTheme.colors.warning,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              "سناریوی ${PersianUtils.formatInt(savedResumableSession.currentIndex + 1, numeralStyle)} از ${
                PersianUtils.formatInt(savedResumableSession.scenarioIds.size, numeralStyle)
              }${
                if (savedResumableSession.filterSummaryFa.isNotBlank()) " • ${savedResumableSession.filterSummaryFa}" else ""
              }",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { scope.launch { container.repository.saveDecisionLabSession(null) } },
                modifier = Modifier.weight(1f),
              ) {
                Text("حذف جلسه")
              }
              Button(
                onClick = { activeSession = savedResumableSession },
                modifier = Modifier.weight(1.5f).testTag("decision_lab_resume_session_button"),
              ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                Text("ادامه جلسه")
              }
            }
          }
        }
      }

      // Balanced Session Launcher Card
      item {
        TradePauseCard(modifier = Modifier.testTag("decision_lab_session_builder")) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("انتخاب متوازن و تصادفی سناریوها", style = MaterialTheme.typography.titleMedium)
            StatusBadge(
              text = "${PersianUtils.formatInt(filteredScenarios.size, numeralStyle)} سناریوی در دسترس",
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "تنوع مفاهیم، تناسب سطح دشواری و زمینه‌های مختلف بازار به‌صورت خودکار رعایت می‌شوند.",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text("تعداد سناریوهای جلسه:", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScenarioSelectionEngine.SESSION_SIZES.forEach { size ->
              val label =
                if (size == 200) "${PersianUtils.formatInt(size, numeralStyle)} (کامل)"
                else "${PersianUtils.formatInt(size, numeralStyle)} سناریو"
              FilterChip(
                selected = selectedSessionSize == size,
                onClick = { selectedSessionSize = size },
                label = { Text(label) },
                modifier = Modifier.testTag("session_size_$size"),
              )
            }
          }

          if (filteredScenarios.isNotEmpty() && filteredScenarios.size < selectedSessionSize) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "با فیلترهای فعلی تنها ${PersianUtils.formatInt(filteredScenarios.size, numeralStyle)} سناریو در بانک موجود است؛ جلسه با حداکثر موارد موجود بدون تکرار اجرا می‌شود.",
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.warning,
              modifier = Modifier.testTag("session_shortfall_notice"),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = { startBalancedSession(selectedSessionSize) },
            enabled = filteredScenarios.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("start_balanced_session_button"),
          ) {
            Icon(Icons.Outlined.Science, contentDescription = null)
            val effectiveCount = minOf(selectedSessionSize, filteredScenarios.size)
            Text(" شروع جلسه متوازن (${PersianUtils.formatInt(effectiveCount, numeralStyle)} سناریو)")
          }
        }
      }

      // Filters Section (Concept, Difficulty, Market Context, Uncompleted)
      item {
        TradePauseCard {
          Text("فیلتر بانک ${PersianUtils.formatInt(allScenarios.size, numeralStyle)} سناریو", style = MaterialTheme.typography.titleSmall)
          Spacer(modifier = Modifier.height(8.dp))
          val selectedConceptObj = allConcepts.firstOrNull { it.conceptId == selectedConceptId }
          ExposedDropdownMenuBox(
            expanded = conceptMenuExpanded,
            onExpandedChange = { conceptMenuExpanded = it },
          ) {
            OutlinedTextField(
              value = selectedConceptObj?.let { "${it.titleFa} (${it.conceptId})" } ?: "همه مفاهیم (۵۰ مفهوم)",
              onValueChange = {},
              readOnly = true,
              label = { Text("مفهوم رفتاری") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = conceptMenuExpanded) },
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(),
            )
            ExposedDropdownMenu(
              expanded = conceptMenuExpanded,
              onDismissRequest = { conceptMenuExpanded = false },
            ) {
              DropdownMenuItem(
                text = { Text("همه مفاهیم") },
                onClick = {
                  selectedConceptId = null
                  conceptMenuExpanded = false
                },
              )
              allConcepts.forEach { concept ->
                DropdownMenuItem(
                  text = { Text("${concept.titleFa} (${concept.conceptId})") },
                  onClick = {
                    selectedConceptId = concept.conceptId
                    conceptMenuExpanded = false
                  },
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text("سطح دشواری:", style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.secondaryText)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            difficultyOptions.forEach { diff ->
              FilterChip(
                selected = difficultyFilter == diff,
                onClick = { difficultyFilter = diff },
                label = { Text(diff) },
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text("زمینه بازار:", style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.secondaryText)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            marketContextOptions.forEach { ctx ->
              FilterChip(
                selected = marketContextFilter == ctx,
                onClick = { marketContextFilter = ctx },
                label = { Text(ctx) },
              )
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilterChip(
              selected = onlyUncompleted,
              onClick = { onlyUncompleted = !onlyUncompleted },
              label = { Text("فقط تمرین‌نشده‌ها") },
            )
            if (selectedConceptId != null || difficultyFilter != "همه" || marketContextFilter != "همه" || onlyUncompleted) {
              TextButton(
                onClick = {
                  selectedConceptId = null
                  difficultyFilter = "همه"
                  marketContextFilter = "همه"
                  onlyUncompleted = false
                }
              ) {
                Text("پاک‌کردن فیلترها")
              }
            }
          }
        }
      }

      if (filteredScenarios.isEmpty()) {
        item {
          EmptyStateView(
            icon = Icons.Outlined.Science,
            title = "سناریویی با این فیلترها یافت نشد",
            description = "فیلترهای سطح دشواری، زمینه بازار یا مفهوم را تغییر دهید.",
            actionLabel = "نمایش همه سناریوها",
            onAction = {
              selectedConceptId = null
              difficultyFilter = "همه"
              marketContextFilter = "همه"
              onlyUncompleted = false
            },
          )
        }
      } else {
        items(filteredScenarios, key = { it.scenarioId }) { sc ->
          val done = completedMap[sc.scenarioId]?.completed == true
          TradePauseCard(onClick = { singleScenario = sc }) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                "${sc.scenarioId} • ${sc.conceptFa}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge(text = sc.difficulty, color = TradePauseTheme.colors.warning)
                if (done) StatusBadge(text = "تکمیل‌شده", color = TradePauseTheme.colors.success)
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(sc.titleFa, style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              sc.marketContext,
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.info,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(sc.scenarioFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
          }
        }
      }
      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }
}
