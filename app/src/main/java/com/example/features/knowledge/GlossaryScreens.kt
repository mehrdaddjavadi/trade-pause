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
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.entities.BookmarkEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlossarySection(
  container: AppContainer,
  bookmarks: List<BookmarkEntity>,
  numeralStyle: NumeralStyle,
  onOpenGlossaryEntry: (String) -> Unit,
) {
  val allEntries = remember { container.contentRepository.getGlossaryEntries() }
  val categories = remember { container.contentRepository.getGlossaryCategories() }
  val scope = rememberCoroutineScope()

  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf<String?>(null) }
  var showBookmarksOnly by remember { mutableStateOf(false) }

  val bookmarkedIds =
    remember(bookmarks) {
      bookmarks.filter { it.contentType == "GLOSSARY" }.map { it.contentId }.toSet()
    }

  val filteredEntries =
    remember(allEntries, searchQuery, selectedCategory, showBookmarksOnly, bookmarkedIds) {
      container.contentRepository.searchGlossary(searchQuery, selectedCategory).filter { entry ->
        !showBookmarksOnly || entry.termId in bookmarkedIds
      }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      TradePauseCard(borderColor = MaterialTheme.colorScheme.primary) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("واژه‌نامه تخصصی تریدپاز", style = MaterialTheme.typography.titleMedium)
            Text(
              "${PersianUtils.formatInt(allEntries.size, numeralStyle)} اصطلاح روان‌پژوهی بازار، مدیریت ریسک و اقتصاد رفتاری",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
          StatusBadge(
            text = "${PersianUtils.formatInt(bookmarkedIds.size, numeralStyle)} نشان‌شده",
            color = TradePauseTheme.colors.warning,
          )
        }
      }
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("جستجو به فارسی یا انگلیسی (مثلاً FOMO یا زیان‌گریزی)...") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("glossary_search_input"),
      )
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
          selected = selectedCategory == null && !showBookmarksOnly,
          onClick = {
            selectedCategory = null
            showBookmarksOnly = false
          },
          label = { Text("همه (${PersianUtils.formatInt(allEntries.size, numeralStyle)})") },
        )
        FilterChip(
          selected = showBookmarksOnly,
          onClick = { showBookmarksOnly = !showBookmarksOnly },
          label = { Text("نشان‌شده‌ها (${PersianUtils.formatInt(bookmarkedIds.size, numeralStyle)})") },
        )
        categories.forEach { cat ->
          FilterChip(
            selected = selectedCategory == cat,
            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
            label = { Text(cat) },
          )
        }
      }
    }

    if (filteredEntries.isEmpty()) {
      item {
        EmptyStateView(
          icon = Icons.AutoMirrored.Outlined.MenuBook,
          title = "اصطلاحی یافت نشد",
          description = "واژه دیگری را به فارسی یا انگلیسی جستجو کنید یا فیلتر دسته‌بندی را بردارید.",
          actionLabel = "نمایش همه اصطلاحات",
          onAction = {
            searchQuery = ""
            selectedCategory = null
            showBookmarksOnly = false
          },
        )
      }
    } else {
      items(filteredEntries, key = { it.termId }) { entry ->
        val isBookmarked = entry.termId in bookmarkedIds
        TradePauseCard(
          modifier = Modifier.testTag("glossary_card_${entry.termId}"),
          onClick = { onOpenGlossaryEntry(entry.termId) },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${entry.termId} • ${entry.categoryFa}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(entry.termFa, style = MaterialTheme.typography.titleMedium)
              Text(entry.termEn, style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.secondaryText)
            }
            IconButton(
              onClick = { scope.launch { container.repository.toggleBookmark(entry.termId, "GLOSSARY") } },
              modifier = Modifier.testTag("glossary_bookmark_toggle_${entry.termId}"),
            ) {
              Icon(
                imageVector = if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = if (isBookmarked) "حذف نشان" else "نشان‌گذاری اصطلاح",
                tint = if (isBookmarked) TradePauseTheme.colors.warning else TradePauseTheme.colors.secondaryText,
              )
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(entry.definitionFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
        }
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlossaryDetailScreen(
  termId: String,
  container: AppContainer,
  onOpenConcept: (String) -> Unit,
  onOpenLesson: (String) -> Unit,
  onBack: () -> Unit,
) {
  val entry = remember(termId) { container.contentRepository.getGlossaryEntryById(termId) }
  val bookmarks by container.repository.bookmarksFlow.collectAsState(initial = emptyList())
  val isBookmarked = bookmarks.any { it.id == "GLOSSARY:$termId" }
  val scope = rememberCoroutineScope()

  val relatedConcepts =
    remember(entry) {
      entry?.relatedConceptIds?.mapNotNull { container.contentRepository.getConceptById(it) }.orEmpty()
    }
  val relatedLessons =
    remember(entry) {
      entry?.relatedLessonIds?.mapNotNull { container.contentRepository.getLessonById(it) }.orEmpty()
    }
  val sources =
    remember(entry) {
      container.contentRepository.getSourcesByIds(entry?.sourceIds.orEmpty())
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = entry?.termFa ?: "جزئیات اصطلاح",
        subtitle = entry?.termEn,
        onBackClick = onBack,
        actions = {
          if (entry != null) {
            IconButton(
              onClick = { scope.launch { container.repository.toggleBookmark(termId, "GLOSSARY") } },
              modifier = Modifier.testTag("glossary_detail_bookmark_button"),
            ) {
              Icon(
                imageVector = if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = "نشان‌گذاری",
                tint = if (isBookmarked) TradePauseTheme.colors.warning else MaterialTheme.colorScheme.onBackground,
              )
            }
          }
        },
      )
    }
  ) { padding ->
    if (entry == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        EmptyStateView(
          icon = Icons.AutoMirrored.Outlined.MenuBook,
          title = "اصطلاح مورد نظر یافت نشد",
          description = "شناسه واژه در واژه‌نامه آفلاین موجود نیست.",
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          StatusBadge(text = entry.termId, color = MaterialTheme.colorScheme.primary)
          StatusBadge(text = entry.categoryFa, color = TradePauseTheme.colors.info)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(entry.termFa, style = MaterialTheme.typography.titleLarge)
        Text(entry.termEn, style = MaterialTheme.typography.titleSmall, color = TradePauseTheme.colors.secondaryText)
        Spacer(modifier = Modifier.height(8.dp))
        Text("تعریف", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(entry.definitionFa, style = MaterialTheme.typography.bodyLarge)
      }

      if (entry.exampleFa.isNotBlank()) {
        TradePauseCard {
          Text("مثال کاربردی", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(4.dp))
          Text(entry.exampleFa, style = MaterialTheme.typography.bodyMedium)
        }
      }

      if (entry.formulaOrNoteFa.isNotBlank()) {
        TradePauseCard(borderColor = TradePauseTheme.colors.success) {
          Text("فرمول / نکته اجرایی", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.success)
          Spacer(modifier = Modifier.height(4.dp))
          Text(entry.formulaOrNoteFa, style = MaterialTheme.typography.bodyMedium)
        }
      }

      RelatedLinksCard(
        concepts = relatedConcepts,
        lessons = relatedLessons,
        onOpenConcept = onOpenConcept,
        onOpenLesson = onOpenLesson,
      )

      ContentSourcesListCard(sources = sources)

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
