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
import androidx.compose.material.icons.outlined.Cases
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
fun CaseStudiesSection(
  container: AppContainer,
  progressList: List<LearningProgressEntity>,
  numeralStyle: NumeralStyle,
  onOpenCaseStudy: (String) -> Unit,
) {
  val allCases = remember { container.contentRepository.getCaseStudies() }
  val topics = remember { container.contentRepository.getCaseStudyTopics() }
  val markets = remember { container.contentRepository.getCaseStudyMarketContexts() }

  var searchQuery by remember { mutableStateOf("") }
  var selectedTopic by remember { mutableStateOf<String?>(null) }
  var selectedMarket by remember { mutableStateOf<String?>(null) }

  val reflectionCaseIds =
    remember(progressList) {
      progressList
        .filter { it.contentType == "CASE_STUDY" && it.reflectionNote.isNotBlank() }
        .map { it.contentId }
        .toSet()
    }

  val filtered =
    remember(allCases, searchQuery, selectedTopic, selectedMarket) {
      container.contentRepository.filterCaseStudies(
        query = searchQuery,
        topicFa = selectedTopic,
        marketContext = selectedMarket,
      )
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      TradePauseCard(borderColor = TradePauseTheme.colors.cognitivePurple) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("مطالعات موردی فرضی و آموزشی", style = MaterialTheme.typography.titleMedium)
            Text(
              "تمام ${PersianUtils.formatInt(allCases.size, numeralStyle)} پرونده صرفاً سناریوهای فرضی برای تمرین تفکر فرایندی هستند و معامله واقعی یا توصیه مالی نیستند.",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
          StatusBadge(
            text = "${PersianUtils.formatInt(reflectionCaseIds.size, numeralStyle)} بازاندیشی",
            color = TradePauseTheme.colors.cognitivePurple,
          )
        }
      }
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("جستجو در موضوع یا داستان پرونده...") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("case_study_search_input"),
      )
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
          selected = selectedTopic == null && selectedMarket == null,
          onClick = {
            selectedTopic = null
            selectedMarket = null
          },
          label = { Text("همه (${PersianUtils.formatInt(allCases.size, numeralStyle)})") },
        )
        markets.forEach { m ->
          FilterChip(
            selected = selectedMarket == m,
            onClick = { selectedMarket = if (selectedMarket == m) null else m },
            label = { Text(m) },
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        topics.forEach { t ->
          FilterChip(
            selected = selectedTopic == t,
            onClick = { selectedTopic = if (selectedTopic == t) null else t },
            label = { Text(t) },
          )
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        EmptyStateView(
          icon = Icons.Outlined.Cases,
          title = "پرونده‌ای با این فیلتر یافت نشد",
          description = "فیلترهای بازار یا موضوع را تغییر دهید.",
          actionLabel = "نمایش همه پرونده‌ها",
          onAction = {
            searchQuery = ""
            selectedTopic = null
            selectedMarket = null
          },
        )
      }
    } else {
      items(filtered, key = { it.caseId }) { cs ->
        val hasReflection = cs.caseId in reflectionCaseIds
        TradePauseCard(
          modifier = Modifier.testTag("case_study_card_${cs.caseId}"),
          onClick = { onOpenCaseStudy(cs.caseId) },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              "${cs.caseId} • ${cs.marketContext}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              StatusBadge(text = cs.caseType, color = TradePauseTheme.colors.warning)
              if (hasReflection) {
                StatusBadge(text = "بازاندیشی‌شده", color = TradePauseTheme.colors.success)
              }
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(cs.titleFa, style = MaterialTheme.typography.titleMedium)
          Text(cs.topicFa, style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.cognitivePurple)
          Spacer(modifier = Modifier.height(4.dp))
          Text(cs.storyFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        }
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaseStudyDetailScreen(
  caseId: String,
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onOpenLesson: (String) -> Unit,
  onBack: () -> Unit,
) {
  val caseStudy = remember(caseId) { container.contentRepository.getCaseStudyById(caseId) }
  val progressList by container.repository.learningProgressFlow.collectAsState(initial = emptyList())
  val existing = progressList.firstOrNull { it.id == "CASE_STUDY:$caseId" }
  var reflectionNote by remember(caseId, existing?.reflectionNote) { mutableStateOf(existing?.reflectionNote ?: "") }
  var savedMsg by remember(caseId) { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  val relatedConcepts =
    remember(caseStudy) {
      caseStudy?.relatedConceptIds?.mapNotNull { container.contentRepository.getConceptById(it) }.orEmpty()
    }
  val relatedLessons =
    remember(caseStudy) {
      caseStudy?.relatedLessonIds?.mapNotNull { container.contentRepository.getLessonById(it) }.orEmpty()
    }
  val sources =
    remember(caseStudy) {
      container.contentRepository.getSourcesByIds(caseStudy?.sourceIds.orEmpty())
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = caseStudy?.titleFa ?: "مطالعه موردی",
        subtitle = caseStudy?.topicFa,
        onBackClick = onBack,
      )
    }
  ) { padding ->
    if (caseStudy == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        EmptyStateView(
          icon = Icons.Outlined.Cases,
          title = "پرونده مورد نظر یافت نشد",
          description = "شناسه پرونده در بسته محتوای آفلاین موجود نیست.",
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
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusBadge(text = caseStudy.caseId, color = MaterialTheme.colorScheme.primary)
          StatusBadge(text = caseStudy.caseType, color = TradePauseTheme.colors.warning)
          StatusBadge(text = caseStudy.marketContext, color = TradePauseTheme.colors.info)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("شرح سناریوی فرضی", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(caseStudy.storyFa, style = MaterialTheme.typography.bodyLarge)
      }

      if (caseStudy.discussionQuestionsFa.isNotEmpty()) {
        TradePauseCard {
          Text("پرسش‌های تحلیل و گفتگو", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.height(6.dp))
          caseStudy.discussionQuestionsFa.forEachIndexed { idx, q ->
            Text("${idx + 1}. $q", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
          }
        }
      }

      TradePauseCard {
        Text("تحلیل رفتاری", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(caseStudy.analysisFa, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(10.dp))
        Text("فرایند پیشنهادی", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.success)
        Spacer(modifier = Modifier.height(4.dp))
        Text(caseStudy.recommendedProcessFa, style = MaterialTheme.typography.bodyMedium)
      }

      TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
        Text("یادداشت و بازاندیشی شخصی شما", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          "این یادداشت صرفاً برای خودبازبینی شخصی شما در حافظه محلی ذخیره می‌شود و هیچ نمره بالینی یا قضاوت خودکار ندارد.",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = reflectionNote,
          onValueChange = { reflectionNote = it },
          label = { Text("برداشت یا قاعده شخصی شما از این پرونده فرضی") },
          minLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("case_study_reflection_input"),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
          onClick = {
            scope.launch {
              container.repository.saveCaseStudyReflection(caseId, reflectionNote)
              savedMsg = "یادداشت بازاندیشی در دستگاه ذخیره شد."
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("case_study_save_reflection_button"),
        ) {
          Icon(Icons.Outlined.Save, contentDescription = null)
          Text(" ذخیره بازاندیشی")
        }
        savedMsg?.let { msg ->
          Spacer(modifier = Modifier.height(4.dp))
          Text(msg, style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.success)
        }
      }

      RelatedLinksCard(
        concepts = relatedConcepts,
        lessons = relatedLessons,
        onOpenConcept = onOpenConcept,
        onOpenLesson = onOpenLesson,
      )

      ContentSourcesListCard(sources = sources)

      TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
        Text(caseStudy.disclaimerFa, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
fun DailyExercisesSection(
  container: AppContainer,
  progressList: List<LearningProgressEntity>,
  numeralStyle: NumeralStyle,
  onOpenExercise: (String) -> Unit,
) {
  val exercises = remember { container.contentRepository.getDailyExercises() }
  val todayKey = remember { PersianUtils.todayLocalDateKey() }
  val todayExercise = remember(todayKey, exercises) { container.contentRepository.getDailyExerciseForDate(todayKey) }

  val progressMap =
    remember(progressList) {
      progressList.filter { it.contentType == "DAILY_EXERCISE" }.associateBy { it.contentId }
    }
  val completedCount = remember(progressMap) { progressMap.values.count { it.completed } }

  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (todayExercise != null) {
      val isTodayDone = progressMap[todayExercise.exerciseId]?.completed == true
      item {
        TradePauseCard(
          borderColor = TradePauseTheme.colors.success,
          modifier = Modifier.testTag("today_daily_exercise_card"),
          onClick = { onOpenExercise(todayExercise.exerciseId) },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Outlined.Today, contentDescription = null, tint = TradePauseTheme.colors.success)
              Text("تمرین پیشنهادی امروز", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.success)
            }
            StatusBadge(
              text = if (isTodayDone) "تکمیل‌شده" else "${PersianUtils.formatInt(todayExercise.estimatedMinutes, numeralStyle)} دقیقه",
              color = if (isTodayDone) TradePauseTheme.colors.success else TradePauseTheme.colors.info,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(todayExercise.titleFa, style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(4.dp))
          Text(todayExercise.goalFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        }
      }
    }

    item {
      TradePauseCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("فهرست کامل تمرین‌های بازاندیشی", style = MaterialTheme.typography.titleSmall)
            Text(
              "این تمرین‌ها بدون فشار رکوردشکنی (Streak) و صرفاً برای خودآگاهی آفلاین طراحی شده‌اند.",
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
          StatusBadge(
            text = "${PersianUtils.formatInt(completedCount, numeralStyle)} / ${PersianUtils.formatInt(exercises.size, numeralStyle)}",
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    items(exercises, key = { it.exerciseId }) { ex ->
      val p = progressMap[ex.exerciseId]
      val badgeText =
        when {
          p?.completed == true -> "تکمیل‌شده"
          p != null -> "در حال انجام"
          else -> "آغازنشده"
        }
      val badgeColor =
        when {
          p?.completed == true -> TradePauseTheme.colors.success
          p != null -> TradePauseTheme.colors.warning
          else -> TradePauseTheme.colors.secondaryText
        }
      TradePauseCard(
        modifier = Modifier.testTag("daily_exercise_card_${ex.exerciseId}"),
        onClick = { onOpenExercise(ex.exerciseId) },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "${ex.exerciseId} • ${PersianUtils.formatInt(ex.estimatedMinutes, numeralStyle)} دقیقه",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          StatusBadge(text = badgeText, color = badgeColor)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(ex.titleFa, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(ex.goalFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyExerciseDetailScreen(
  exerciseId: String,
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onOpenLesson: (String) -> Unit,
  onBack: () -> Unit,
) {
  val exercise = remember(exerciseId) { container.contentRepository.getDailyExerciseById(exerciseId) }
  val prefs by container.repository.preferencesFlow.collectAsState(initial = null)
  val progressList by container.repository.learningProgressFlow.collectAsState(initial = emptyList())
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val scope = rememberCoroutineScope()

  val existing = progressList.firstOrNull { it.id == "DAILY_EXERCISE:$exerciseId" }
  var reflectionNote by remember(exerciseId, existing?.reflectionNote) { mutableStateOf(existing?.reflectionNote ?: "") }
  var savedMsg by remember(exerciseId) { mutableStateOf<String?>(null) }

  val relatedConcepts =
    remember(exercise) {
      exercise?.relatedConceptIds?.mapNotNull { container.contentRepository.getConceptById(it) }.orEmpty()
    }
  val relatedLessons =
    remember(exercise) {
      exercise?.relatedLessonIds?.mapNotNull { container.contentRepository.getLessonById(it) }.orEmpty()
    }
  val sources =
    remember(exercise) {
      container.contentRepository.getSourcesByIds(exercise?.sourceIds.orEmpty())
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = exercise?.titleFa ?: "تمرین روزانه",
        subtitle = exercise?.exerciseId,
        onBackClick = onBack,
      )
    }
  ) { padding ->
    if (exercise == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        EmptyStateView(
          icon = Icons.Outlined.FitnessCenter,
          title = "تمرین یافت نشد",
          description = "شناسه تمرین در بسته محتوای آفلاین موجود نیست.",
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
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusBadge(text = exercise.exerciseId, color = MaterialTheme.colorScheme.primary)
          StatusBadge(
            text = "${PersianUtils.formatInt(exercise.estimatedMinutes, numeralStyle)} دقیقه",
            color = TradePauseTheme.colors.info,
          )
          if (existing?.completed == true) {
            StatusBadge(text = "تکمیل‌شده", color = TradePauseTheme.colors.success)
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("هدف تمرین", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(exercise.goalFa, style = MaterialTheme.typography.bodyLarge)
      }

      TradePauseCard {
        Text("مراحل انجام", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        exercise.instructionsFa.forEachIndexed { idx, step ->
          Text("${idx + 1}. $step", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("معیار تکمیل", style = MaterialTheme.typography.titleSmall, color = TradePauseTheme.colors.success)
        Text(exercise.completionCriteriaFa, style = MaterialTheme.typography.bodySmall)
      }

      TradePauseCard {
        Text("پرسش‌های بازاندیشی", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.warning)
        Spacer(modifier = Modifier.height(6.dp))
        exercise.reflectionQuestionsFa.forEach { q ->
          Text("• $q", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = reflectionNote,
          onValueChange = { reflectionNote = it },
          label = { Text("پاسخ و یادداشت بازاندیشی شما") },
          minLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("daily_exercise_reflection_input"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              scope.launch {
                container.repository.saveDailyExerciseProgress(
                  exerciseId = exerciseId,
                  completed = false,
                  reflectionNote = reflectionNote,
                )
                savedMsg = "پیش‌نویس تمرین ذخیره شد."
              }
            },
            modifier = Modifier.weight(1f).testTag("daily_exercise_save_draft_button"),
          ) {
            Text("ذخیره در حال انجام")
          }
          Button(
            onClick = {
              scope.launch {
                container.repository.saveDailyExerciseProgress(
                  exerciseId = exerciseId,
                  completed = true,
                  reflectionNote = reflectionNote,
                )
                savedMsg = "تمرین با موفقیت ثبت و تکمیل شد."
              }
            },
            modifier = Modifier.weight(1f).testTag("daily_exercise_complete_button"),
          ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null)
            Text(" ثبت تکمیل")
          }
        }
        savedMsg?.let { msg ->
          Spacer(modifier = Modifier.height(4.dp))
          Text(msg, style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.success)
        }
      }

      RelatedLinksCard(
        concepts = relatedConcepts,
        lessons = relatedLessons,
        onOpenConcept = onOpenConcept,
        onOpenLesson = onOpenLesson,
      )

      ContentSourcesListCard(sources = sources)

      TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
        Text(exercise.disclaimerFa, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
