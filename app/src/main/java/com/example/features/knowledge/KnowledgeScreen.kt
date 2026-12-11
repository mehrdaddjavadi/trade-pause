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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.content.KnowledgeCategory
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch

private enum class KnowledgeHubTab(val labelFa: String, val testTag: String) {
  CONCEPTS("مفاهیم و آزمایشگاه", "knowledge_tab_concepts"),
  ACADEMY("آکادمی", "knowledge_tab_academy"),
  GLOSSARY("واژه‌نامه", "knowledge_tab_glossary"),
  CHECKLISTS("چک‌لیست‌ها", "knowledge_tab_checklists"),
  CASE_STUDIES("مطالعات موردی", "knowledge_tab_cases"),
  DAILY_EXERCISES("تمرین روزانه", "knowledge_tab_exercises"),
  RISK_GUIDES("راهنمای ریسک", "knowledge_tab_risk_guides"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KnowledgeScreen(
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onOpenDecisionLab: (String?) -> Unit,
  onOpenLesson: (String) -> Unit,
  onOpenGlossaryEntry: (String) -> Unit,
  onOpenChecklist: (String) -> Unit,
  onOpenCaseStudy: (String) -> Unit,
  onOpenDailyExercise: (String) -> Unit,
  onOpenRiskGuide: (String) -> Unit,
  onOpenRiskLab: () -> Unit,
  onOpenSources: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val progressList by container.repository.learningProgressFlow.collectAsState(initial = emptyList())
  val bookmarks by container.repository.bookmarksFlow.collectAsState(initial = emptyList())
  val checklistRuns by container.repository.checklistRunsFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI

  var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
  val tabs = KnowledgeHubTab.entries
  val currentTab = tabs.getOrElse(selectedTabIndex) { KnowledgeHubTab.CONCEPTS }

  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf<KnowledgeCategory?>(null) }
  var showBookmarksOnly by remember { mutableStateOf(false) }

  val allConcepts = remember { container.contentRepository.getConcepts() }
  val allScenarios = remember { container.contentRepository.getActiveScenarios() }
  val completedConceptIds =
    remember(progressList) {
      progressList.filter { it.contentType == "CONCEPT" && it.completed }.map { it.contentId }.toSet()
    }
  val completedScenariosCount =
    remember(progressList) {
      progressList.count { it.contentType == "SCENARIO" && it.completed }
    }
  val bookmarkedConceptIds =
    remember(bookmarks) {
      bookmarks.filter { it.contentType == "CONCEPT" }.map { it.contentId }.toSet()
    }

  val displayedConcepts =
    remember(allConcepts, searchQuery, selectedCategory, showBookmarksOnly, bookmarkedConceptIds) {
      val base =
        if (selectedCategory == null) allConcepts
        else container.contentRepository.getConceptsByCategory(selectedCategory!!)
      base.filter { c ->
        val matchesBookmarks = !showBookmarksOnly || c.conceptId in bookmarkedConceptIds
        val q = searchQuery.trim()
        val matchesQuery =
          q.isEmpty() ||
            c.titleFa.contains(q, ignoreCase = true) ||
            c.titleEn.contains(q, ignoreCase = true) ||
            c.definitionFa.contains(q, ignoreCase = true)
        matchesBookmarks && matchesQuery
      }
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "دانش و آزمایشگاه",
        subtitle = "آموزش رفتاری • آکادمی • واژه‌نامه • چک‌لیست • راهنمای ریسک",
        onSettingsClick = onOpenSettings,
      )
    }
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      ScrollableTabRow(
        selectedTabIndex = selectedTabIndex,
        containerColor = TradePauseTheme.colors.cardSurface,
        contentColor = MaterialTheme.colorScheme.primary,
        edgePadding = 12.dp,
      ) {
        tabs.forEachIndexed { idx, tab ->
          Tab(
            selected = selectedTabIndex == idx,
            onClick = { selectedTabIndex = idx },
            modifier = Modifier.testTag(tab.testTag),
            text = { Text(tab.labelFa, maxLines = 1) },
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))

      when (currentTab) {
        KnowledgeHubTab.CONCEPTS -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item {
              TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("آزمایشگاه تصمیم‌گیری (Decision Lab)", style = MaterialTheme.typography.titleMedium)
                    Text(
                      "${PersianUtils.formatInt(completedScenariosCount, numeralStyle)} از ${
                        PersianUtils.formatInt(allScenarios.size, numeralStyle)
                      } سناریو تکمیل شده • ${PersianUtils.formatInt(completedConceptIds.size, numeralStyle)} از ${
                        PersianUtils.formatInt(allConcepts.size, numeralStyle)
                      } مفهوم",
                      style = MaterialTheme.typography.bodySmall,
                      color = TradePauseTheme.colors.secondaryText,
                    )
                  }
                  StatusBadge(
                    text = "${PersianUtils.formatInt(allScenarios.size, numeralStyle)} سناریو",
                    color = TradePauseTheme.colors.cognitivePurple,
                  )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                  progress = {
                    val total = (allConcepts.size + allScenarios.size).coerceAtLeast(1).toFloat()
                    (completedConceptIds.size + completedScenariosCount).toFloat() / total
                  },
                  modifier = Modifier.fillMaxWidth().height(6.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = { onOpenDecisionLab(null) },
                    modifier = Modifier.weight(1.3f).testTag("open_decision_lab_button"),
                  ) {
                    Icon(Icons.Outlined.Science, contentDescription = null)
                    Text(" ورود به آزمایشگاه تصمیم")
                  }
                  OutlinedButton(
                    onClick = onOpenSources,
                    modifier = Modifier.weight(1f).testTag("open_sources_button"),
                  ) {
                    Text("منابع علمی (${PersianUtils.formatInt(container.contentRepository.getAllSources().size, numeralStyle)})")
                  }
                }
              }
            }

            val lastConcept = prefs?.lastViewedConceptId?.let { container.contentRepository.getConceptById(it) }
            if (lastConcept != null) {
              item {
                TradePauseCard(onClick = { onOpenConcept(lastConcept.conceptId) }) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("ادامه مطالعه از آخرین توقف", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                      Text("${lastConcept.titleFa} (${lastConcept.titleEn})", style = MaterialTheme.typography.titleSmall)
                    }
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "ادامه", tint = MaterialTheme.colorScheme.primary)
                  }
                }
              }
            }

            item {
              OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("جستجوی مفهوم، سوگیری یا موضوع...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              Spacer(modifier = Modifier.height(8.dp))
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                  selected = selectedCategory == null && !showBookmarksOnly,
                  onClick = {
                    selectedCategory = null
                    showBookmarksOnly = false
                  },
                  label = { Text("همه (${PersianUtils.formatInt(allConcepts.size, numeralStyle)})") },
                )
                FilterChip(
                  selected = showBookmarksOnly,
                  onClick = { showBookmarksOnly = !showBookmarksOnly },
                  label = { Text("نشان‌شده‌ها (${PersianUtils.formatInt(bookmarkedConceptIds.size, numeralStyle)})") },
                )
                KnowledgeCategory.entries.forEach { cat ->
                  FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text(cat.titleFa) },
                  )
                }
              }
            }

            items(displayedConcepts, key = { it.conceptId }) { concept ->
              val isDone = concept.conceptId in completedConceptIds
              val isBookmarked = concept.conceptId in bookmarkedConceptIds
              val cat = container.contentRepository.getCategoryForConcept(concept)
              TradePauseCard(onClick = { onOpenConcept(concept.conceptId) }) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${concept.conceptId} • ${cat.titleFa}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("${concept.titleFa} (${concept.titleEn})", style = MaterialTheme.typography.titleMedium)
                  }
                  if (isDone) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = "تکمیل‌شده", tint = TradePauseTheme.colors.success)
                  } else if (isBookmarked) {
                    Icon(Icons.Outlined.Bookmark, contentDescription = "نشان‌شده", tint = TradePauseTheme.colors.warning)
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(concept.definitionFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
              }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
          }
        }
        KnowledgeHubTab.ACADEMY ->
          AcademySection(
            container = container,
            progressList = progressList,
            numeralStyle = numeralStyle,
            onOpenLesson = onOpenLesson,
          )
        KnowledgeHubTab.GLOSSARY ->
          GlossarySection(
            container = container,
            bookmarks = bookmarks,
            numeralStyle = numeralStyle,
            onOpenGlossaryEntry = onOpenGlossaryEntry,
          )
        KnowledgeHubTab.CHECKLISTS ->
          ChecklistsSection(
            container = container,
            checklistRuns = checklistRuns,
            calendarPref = calendarPref,
            numeralStyle = numeralStyle,
            onOpenChecklist = onOpenChecklist,
          )
        KnowledgeHubTab.CASE_STUDIES ->
          CaseStudiesSection(
            container = container,
            progressList = progressList,
            numeralStyle = numeralStyle,
            onOpenCaseStudy = onOpenCaseStudy,
          )
        KnowledgeHubTab.DAILY_EXERCISES ->
          DailyExercisesSection(
            container = container,
            progressList = progressList,
            numeralStyle = numeralStyle,
            onOpenExercise = onOpenDailyExercise,
          )
        KnowledgeHubTab.RISK_GUIDES ->
          RiskGuidesSection(
            container = container,
            numeralStyle = numeralStyle,
            onOpenRiskGuide = onOpenRiskGuide,
            onOpenRiskLab = onOpenRiskLab,
          )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConceptDetailScreen(
  conceptId: String,
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onOpenDecisionLabForConcept: (String) -> Unit,
  onOpenLinkedFeature: (String) -> Unit,
  onBack: () -> Unit,
) {
  val concept = remember(conceptId) { container.contentRepository.getConceptById(conceptId) }
  val relatedConcepts = remember(conceptId) { container.contentRepository.getRelatedConcepts(conceptId) }
  val relatedQuestions = remember(conceptId) { container.contentRepository.getQuestionsForConcept(conceptId) }
  val relatedScenarios = remember(conceptId) { container.contentRepository.getScenariosForConcept(conceptId) }
  val sources = remember(concept) { container.contentRepository.getSourcesByIds(concept?.sourceIds.orEmpty()) }
  val (linkedFeatureLabel, linkedRouteKey) = remember(conceptId) { container.contentRepository.linkedFeatureForConcept(conceptId) }

  val bookmarks by container.repository.bookmarksFlow.collectAsState(initial = emptyList())
  val progressList by container.repository.learningProgressFlow.collectAsState(initial = emptyList())
  val isBookmarked = bookmarks.any { it.id == "CONCEPT:$conceptId" }
  val isCompleted = progressList.any { it.id == "CONCEPT:$conceptId" && it.completed }
  val scope = rememberCoroutineScope()

  LaunchedEffect(conceptId) {
    container.repository.recordConceptViewed(conceptId, completed = false)
  }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = concept?.titleFa ?: "جزئیات مفهوم",
        subtitle = concept?.titleEn,
        onBackClick = onBack,
        actions = {
          IconButton(onClick = { scope.launch { container.repository.toggleBookmark(conceptId, "CONCEPT") } }) {
            Icon(
              imageVector = if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
              contentDescription = "نشان‌گذاری",
              tint = if (isBookmarked) TradePauseTheme.colors.warning else MaterialTheme.colorScheme.onBackground,
            )
          }
        },
      )
    }
  ) { padding ->
    if (concept == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        Text("مفهوم مورد نظر یافت نشد.")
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
          StatusBadge(text = "${concept.conceptId} • ${concept.domain}", color = MaterialTheme.colorScheme.primary)
          if (isCompleted) StatusBadge(text = "مطالعه‌شده", color = TradePauseTheme.colors.success)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("تعریف و تبیین علمی", style = MaterialTheme.typography.titleMedium)
        Text(concept.definitionFa, style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(6.dp))
        Text(concept.contentNoteFa, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
      }

      TradePauseCard {
        Text("نمونه معاملاتی و محرک معمول", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text("نمونه: ${concept.tradingExampleFa}", style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text("محرک رایج: ${concept.triggerFa}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.warning)
        Spacer(modifier = Modifier.height(4.dp))
        Text("نشانه‌های هشدار: ${concept.warningSignsFa}", style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.danger)
      }

      TradePauseCard(borderColor = TradePauseTheme.colors.success) {
        Text("تمرین اصلاحی و کاربرد در تریدپاز", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.success)
        Spacer(modifier = Modifier.height(6.dp))
        Text(concept.practiceFa, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { onOpenLinkedFeature(linkedRouteKey) },
            modifier = Modifier.weight(1f),
          ) {
            Text(linkedFeatureLabel, maxLines = 1)
          }
          Button(
            onClick = { scope.launch { container.repository.recordConceptViewed(conceptId, completed = true) } },
            modifier = Modifier.weight(1f),
          ) {
            Text(if (isCompleted) "تکمیل شده" else "ثبت اتمام مطالعه")
          }
        }
      }

      TradePauseCard {
        Text("سناریوها و پرسش‌های مرتبط", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          "تعداد پرسش‌های مرتبط در بانک سؤال: ${relatedQuestions.size} | سناریوهای آزمایشگاه: ${relatedScenarios.size}",
          style = MaterialTheme.typography.bodySmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
          onClick = { onOpenDecisionLabForConcept(conceptId) },
          modifier = Modifier.fillMaxWidth().testTag("concept_open_scenarios_button"),
        ) {
          Text("تمرین سناریوهای تعاملی این مفهوم")
        }
      }

      if (sources.isNotEmpty()) {
        TradePauseCard {
          Text("منابع علمی و طبقه‌بندی شواهد", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          sources.forEach { src ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${src.title} (${src.year})", style = MaterialTheme.typography.bodySmall)
                Text(src.authors, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
              }
              StatusBadge(text = src.type, color = TradePauseTheme.colors.info)
            }
          }
        }
      }

      if (relatedConcepts.isNotEmpty()) {
        Text("مفاهیم مرتبط", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          relatedConcepts.forEach { rel ->
            OutlinedButton(onClick = { onOpenConcept(rel.conceptId) }) {
              Text(rel.titleFa)
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
