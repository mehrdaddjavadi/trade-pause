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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.content.LessonItem
import com.example.core.content.LessonProgressStatus
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.LearningProgressEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AcademySection(
  container: AppContainer,
  progressList: List<LearningProgressEntity>,
  numeralStyle: NumeralStyle,
  onOpenLesson: (String) -> Unit,
) {
  val allLessons = remember { container.contentRepository.getLessons() }
  val modules = remember { container.contentRepository.getLessonModules() }
  val difficulties = remember(allLessons) { allLessons.map { it.difficulty }.distinct() }

  var searchQuery by remember { mutableStateOf("") }
  var selectedModule by remember { mutableStateOf<String?>(null) }
  var selectedDifficulty by remember { mutableStateOf<String?>(null) }
  var maxMinutes by remember { mutableStateOf<Int?>(null) }

  val statusByLessonId =
    remember(progressList) {
      progressList
        .filter { it.contentType == "LESSON" }
        .associate { entity ->
          val status =
            when {
              entity.completed || entity.selectedOptionId == LessonProgressStatus.COMPLETED.name ->
                LessonProgressStatus.COMPLETED
              entity.progress > 0 || entity.selectedOptionId == LessonProgressStatus.IN_PROGRESS.name ->
                LessonProgressStatus.IN_PROGRESS
              else -> LessonProgressStatus.NOT_STARTED
            }
          entity.contentId to status
        }
    }

  val completedCount = remember(statusByLessonId) { statusByLessonId.values.count { it == LessonProgressStatus.COMPLETED } }
  val filteredLessons =
    remember(allLessons, searchQuery, selectedModule, selectedDifficulty, maxMinutes) {
      container.contentRepository.searchLessons(
        query = searchQuery,
        difficulty = selectedDifficulty,
        maxMinutes = maxMinutes,
        moduleFa = selectedModule,
      )
    }
  val groupedLessons = remember(filteredLessons) { filteredLessons.groupBy { it.moduleFa } }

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
            Text("آکادمی معامله‌گری رفتاری", style = MaterialTheme.typography.titleMedium)
            Text(
              "${PersianUtils.formatInt(completedCount, numeralStyle)} از ${PersianUtils.formatInt(allLessons.size, numeralStyle)} درس تکمیل‌شده",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
          StatusBadge(
            text = "${PersianUtils.formatInt(allLessons.size, numeralStyle)} درس",
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("جستجو در عنوان یا خلاصه درس...") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("academy_search_input"),
      )
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
          selected = selectedModule == null && selectedDifficulty == null && maxMinutes == null,
          onClick = {
            selectedModule = null
            selectedDifficulty = null
            maxMinutes = null
          },
          label = { Text("همه (${PersianUtils.formatInt(allLessons.size, numeralStyle)})") },
        )
        difficulties.forEach { diff ->
          FilterChip(
            selected = selectedDifficulty == diff,
            onClick = { selectedDifficulty = if (selectedDifficulty == diff) null else diff },
            label = { Text(diff) },
          )
        }
        FilterChip(
          selected = maxMinutes == 6,
          onClick = { maxMinutes = if (maxMinutes == 6) null else 6 },
          label = { Text("≤ ${PersianUtils.formatInt(6, numeralStyle)} دقیقه") },
        )
        FilterChip(
          selected = maxMinutes == 8,
          onClick = { maxMinutes = if (maxMinutes == 8) null else 8 },
          label = { Text("≤ ${PersianUtils.formatInt(8, numeralStyle)} دقیقه") },
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        modules.forEach { mod ->
          FilterChip(
            selected = selectedModule == mod,
            onClick = { selectedModule = if (selectedModule == mod) null else mod },
            label = { Text(mod) },
          )
        }
      }
    }

    if (filteredLessons.isEmpty()) {
      item {
        EmptyStateView(
          icon = Icons.AutoMirrored.Outlined.MenuBook,
          title = "درسی با این فیلتر یافت نشد",
          description = "عبارت جستجو یا فیلترهای ماژول، سطح و زمان مطالعه را تغییر دهید.",
          actionLabel = "پاک کردن فیلترها",
          onAction = {
            searchQuery = ""
            selectedModule = null
            selectedDifficulty = null
            maxMinutes = null
          },
        )
      }
    } else {
      groupedLessons.forEach { (moduleName, moduleLessons) ->
        item(key = "module_$moduleName") {
          Text(
            text = "$moduleName (${PersianUtils.formatInt(moduleLessons.size, numeralStyle)})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp),
          )
        }
        items(moduleLessons, key = { it.lessonId }) { lesson ->
          val status = statusByLessonId[lesson.lessonId] ?: LessonProgressStatus.NOT_STARTED
          LessonListCard(
            lesson = lesson,
            status = status,
            numeralStyle = numeralStyle,
            onClick = { onOpenLesson(lesson.lessonId) },
          )
        }
      }
    }

    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@Composable
private fun LessonListCard(
  lesson: LessonItem,
  status: LessonProgressStatus,
  numeralStyle: NumeralStyle,
  onClick: () -> Unit,
) {
  val statusColor =
    when (status) {
      LessonProgressStatus.COMPLETED -> TradePauseTheme.colors.success
      LessonProgressStatus.IN_PROGRESS -> TradePauseTheme.colors.warning
      LessonProgressStatus.NOT_STARTED -> TradePauseTheme.colors.secondaryText
    }
  TradePauseCard(
    modifier = Modifier.testTag("lesson_card_${lesson.lessonId}"),
    onClick = onClick,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${lesson.lessonId} • ${lesson.difficulty}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        StatusBadge(
          text = "${PersianUtils.formatInt(lesson.estimatedMinutes, numeralStyle)} دقیقه",
          color = TradePauseTheme.colors.info,
        )
        StatusBadge(text = status.labelFa, color = statusColor)
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(lesson.titleFa, style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(4.dp))
    Text(lesson.summaryFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LessonDetailScreen(
  lessonId: String,
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onBack: () -> Unit,
) {
  val lesson = remember(lessonId) { container.contentRepository.getLessonById(lessonId) }
  val prefs by container.repository.preferencesFlow.collectAsState(initial = null)
  val progressList by container.repository.learningProgressFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val scope = rememberCoroutineScope()

  val currentProgress = progressList.firstOrNull { it.id == "LESSON:$lessonId" }
  val status =
    when {
      currentProgress?.completed == true -> LessonProgressStatus.COMPLETED
      (currentProgress?.progress ?: 0) > 0 -> LessonProgressStatus.IN_PROGRESS
      else -> LessonProgressStatus.NOT_STARTED
    }

  LaunchedEffect(lessonId) {
    if (lesson != null && status == LessonProgressStatus.NOT_STARTED) {
      container.repository.saveLessonStatus(lessonId, LessonProgressStatus.IN_PROGRESS)
    }
  }

  val relatedConcepts =
    remember(lesson) {
      lesson?.relatedConceptIds?.mapNotNull { container.contentRepository.getConceptById(it) }.orEmpty()
    }
  val sources =
    remember(lesson) {
      container.contentRepository.getSourcesByIds(lesson?.sourceIds.orEmpty())
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = lesson?.titleFa ?: "جزئیات درس",
        subtitle = lesson?.moduleFa,
        onBackClick = onBack,
      )
    }
  ) { padding ->
    if (lesson == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        EmptyStateView(
          icon = Icons.AutoMirrored.Outlined.MenuBook,
          title = "درس مورد نظر یافت نشد",
          description = "شناسه درس در بسته محتوای آفلاین موجود نیست.",
          actionLabel = "بازگشت",
          onAction = onBack,
        )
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
      TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusBadge(text = lesson.lessonId, color = MaterialTheme.colorScheme.primary)
          StatusBadge(text = lesson.difficulty, color = TradePauseTheme.colors.warning)
          StatusBadge(
            text = "${PersianUtils.formatInt(lesson.estimatedMinutes, numeralStyle)} دقیقه مطالعه",
            color = TradePauseTheme.colors.info,
          )
          StatusBadge(
            text = status.labelFa,
            color =
              when (status) {
                LessonProgressStatus.COMPLETED -> TradePauseTheme.colors.success
                LessonProgressStatus.IN_PROGRESS -> TradePauseTheme.colors.warning
                LessonProgressStatus.NOT_STARTED -> TradePauseTheme.colors.secondaryText
              },
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(lesson.titleFa, style = MaterialTheme.typography.titleLarge)
        if (lesson.titleEn.isNotBlank()) {
          Text(lesson.titleEn, style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.secondaryText)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(lesson.summaryFa, style = MaterialTheme.typography.bodyLarge)
      }

      if (lesson.learningObjectivesFa.isNotEmpty()) {
        TradePauseCard {
          Text("اهداف یادگیری", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.height(6.dp))
          lesson.learningObjectivesFa.forEach { obj ->
            Text("• $obj", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
          }
        }
      }

      lesson.sections.forEach { section ->
        TradePauseCard {
          Text(section.headingFa, style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          Text(section.bodyFa, style = MaterialTheme.typography.bodyLarge)
        }
      }

      if (lesson.keyTakeawaysFa.isNotEmpty()) {
        TradePauseCard(borderColor = TradePauseTheme.colors.success) {
          Text("نکات کلیدی", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.success)
          Spacer(modifier = Modifier.height(6.dp))
          lesson.keyTakeawaysFa.forEach { point ->
            Text("✓ $point", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
          }
        }
      }

      TradePauseCard {
        Text("وضعیت مطالعه شما", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { scope.launch { container.repository.saveLessonStatus(lessonId, LessonProgressStatus.IN_PROGRESS) } },
            modifier = Modifier.weight(1f).testTag("lesson_mark_in_progress_button"),
          ) {
            Icon(Icons.Outlined.Schedule, contentDescription = null)
            Text(" در حال مطالعه")
          }
          Button(
            onClick = { scope.launch { container.repository.saveLessonStatus(lessonId, LessonProgressStatus.COMPLETED) } },
            modifier = Modifier.weight(1f).testTag("lesson_mark_completed_button"),
          ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null)
            Text(if (status == LessonProgressStatus.COMPLETED) " تکمیل‌شده" else " ثبت تکمیل درس")
          }
        }
      }

      RelatedLinksCard(
        concepts = relatedConcepts,
        lessons = emptyList(),
        onOpenConcept = onOpenConcept,
        onOpenLesson = {},
      )

      ContentSourcesListCard(sources = sources)

      TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
        Text(lesson.cautionFa, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
