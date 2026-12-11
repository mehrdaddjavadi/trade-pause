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
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.content.ConceptItem
import com.example.core.content.LessonItem
import com.example.core.content.SourceReference
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar

@Composable
fun RiskGuidesSection(
  container: AppContainer,
  numeralStyle: NumeralStyle,
  onOpenRiskGuide: (String) -> Unit,
  onOpenRiskLab: () -> Unit,
) {
  val guides = remember { container.contentRepository.getRiskGuides() }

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
            Text("راهنماهای عملی مدیریت ریسک", style = MaterialTheme.typography.titleMedium)
            Text(
              "${PersianUtils.formatInt(guides.size, numeralStyle)} راهنمای فرمول، مثال عددی، محدودیت‌ها و بررسی‌های عملی با واحد و مفروضات شفاف",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
          }
          StatusBadge(text = "آموزشی", color = TradePauseTheme.colors.warning)
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = onOpenRiskLab,
          modifier = Modifier.fillMaxWidth().testTag("risk_guides_open_risk_lab_button"),
        ) {
          Icon(Icons.Outlined.Calculate, contentDescription = null)
          Text(" باز کردن آزمایشگاه محاسبه ریسک")
        }
      }
    }

    items(guides, key = { it.guideId }) { guide ->
      TradePauseCard(
        modifier = Modifier.testTag("risk_guide_card_${guide.guideId}"),
        onClick = { onOpenRiskGuide(guide.guideId) },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(guide.guideId, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          StatusBadge(
            text = "${PersianUtils.formatInt(guide.practicalChecksFa.size, numeralStyle)} بررسی عملی",
            color = TradePauseTheme.colors.info,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(guide.titleFa, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(guide.overviewFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@Composable
fun RiskGuideDetailScreen(
  guideId: String,
  container: AppContainer,
  onOpenRiskLab: () -> Unit,
  onBack: () -> Unit,
) {
  val guide = remember(guideId) { container.contentRepository.getRiskGuideById(guideId) }
  val sources =
    remember(guide) {
      container.contentRepository.getSourcesByIds(guide?.sourceIds.orEmpty())
    }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = guide?.titleFa ?: "راهنمای ریسک",
        subtitle = guide?.guideId,
        onBackClick = onBack,
      )
    }
  ) { padding ->
    if (guide == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        EmptyStateView(
          icon = Icons.Outlined.Shield,
          title = "راهنما یافت نشد",
          description = "شناسه راهنمای ریسک در بسته محتوای آفلاین موجود نیست.",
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
        StatusBadge(text = guide.guideId, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))
        Text("نمای کلی", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(guide.overviewFa, style = MaterialTheme.typography.bodyLarge)
      }

      TradePauseCard {
        Text("فرمول و روش محاسبه", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(guide.formulaOrMethodFa, style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(10.dp))
        Text("مثال عددی", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.success)
        Spacer(modifier = Modifier.height(4.dp))
        Text(guide.workedExampleFa, style = MaterialTheme.typography.bodyMedium)
      }

      TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = TradePauseTheme.colors.warning)
          Text("محدودیت‌ها، واحدها و مفروضات", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.warning)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(guide.limitationsFa, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          "توجه: قواعد مارجین، ضریب قرارداد، نرخ بهره و بستن اجباری بسته به کارگزار، صرافی و حوزه قضایی متفاوت است و باید پیش از معامله با قرارداد ارائه‌دهنده تطبیق داده شود.",
          style = MaterialTheme.typography.labelSmall,
          color = TradePauseTheme.colors.secondaryText,
        )
      }

      if (guide.practicalChecksFa.isNotEmpty()) {
        TradePauseCard {
          Text("بررسی‌های عملی", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          guide.practicalChecksFa.forEach { chk ->
            Text("✓ $chk", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
          }
          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = onOpenRiskLab,
            modifier = Modifier.fillMaxWidth().testTag("risk_guide_detail_open_risk_lab"),
          ) {
            Icon(Icons.Outlined.Calculate, contentDescription = null)
            Text(" تمرین در آزمایشگاه محاسبه ریسک")
          }
        }
      }

      ContentSourcesListCard(sources = sources)

      TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
        Text(guide.disclaimerFa, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
fun ContentSourcesListCard(sources: List<SourceReference>) {
  if (sources.isEmpty()) return
  TradePauseCard {
    Text("منابع علمی و مرجع", style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(6.dp))
    sources.forEach { src ->
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("${src.sourceId} • ${src.title} (${src.year})", style = MaterialTheme.typography.bodySmall)
          Text(src.authors, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
        }
        StatusBadge(text = src.type, color = TradePauseTheme.colors.info)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RelatedLinksCard(
  concepts: List<ConceptItem>,
  lessons: List<LessonItem>,
  onOpenConcept: (String) -> Unit,
  onOpenLesson: (String) -> Unit,
) {
  if (concepts.isEmpty() && lessons.isEmpty()) return
  TradePauseCard {
    if (concepts.isNotEmpty()) {
      Text("مفاهیم مرتبط", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        concepts.forEach { c ->
          OutlinedButton(onClick = { onOpenConcept(c.conceptId) }) {
            Text(c.titleFa)
          }
        }
      }
    }
    if (lessons.isNotEmpty()) {
      if (concepts.isNotEmpty()) Spacer(modifier = Modifier.height(10.dp))
      Text("درس‌های مرتبط آکادمی", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lessons.forEach { l ->
          OutlinedButton(onClick = { onOpenLesson(l.lessonId) }) {
            Text("${l.lessonId}: ${l.titleFa}")
          }
        }
      }
    }
  }
}
