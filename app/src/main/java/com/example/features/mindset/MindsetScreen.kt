package com.example.features.mindset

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Psychology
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
import com.example.core.designsystem.TradePauseTheme
import com.example.core.di.AppContainer
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.domain.engines.AssessmentType
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MindsetScreen(
  container: AppContainer,
  onStartOrResumeQuiz: (String) -> Unit,
  onOpenDecisionLab: (String?) -> Unit = {},
  onOpenConcept: (String) -> Unit,
  onOpenSettings: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val assessments by container.repository.assessmentsFlow.collectAsState(initial = emptyList())
  val activeAssessment by container.repository.activeAssessmentFlow.collectAsState(initial = null)
  val allAnswers by container.repository.allAnswersFlow.collectAsState(initial = emptyList())
  val allIndicators by container.repository.allIndicatorsFlow.collectAsState(initial = emptyList())
  val trades by container.repository.tradesFlow.collectAsState(initial = emptyList())
  val learningProgress by container.repository.learningProgressFlow.collectAsState(initial = emptyList())

  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI
  val scope = rememberCoroutineScope()

  var selectedSubTab by remember { mutableIntStateOf(0) } // 0: مرکز ارزیابی, 1: پروفایل رفتار معاملاتی, 2: تاریخچه و عملکرد
  var selectedTopicConceptId by remember { mutableStateOf("TP-C018") }
  var topicMenuExpanded by remember { mutableStateOf(false) }

  val allConcepts = remember { container.contentRepository.getConcepts() }
  val allQuestions = remember { container.contentRepository.getQuestions() }
  val allScenarios = remember { container.contentRepository.getActiveScenarios() }
  val totalActiveItems = allQuestions.size + allScenarios.size

  val defaultRiskPct = prefs?.defaultRiskPercent ?: 1.0
  val behavioralSummary =
    remember(assessments, allAnswers, trades, defaultRiskPct) {
      container.scoringEngine.computeDisciplineScore(
        assessments = assessments,
        answers = allAnswers,
        trades = trades,
        defaultRiskLimitPct = defaultRiskPct,
      )
    }
  val situationalPerformance =
    remember(allScenarios, learningProgress) {
      container.scenarioSelectionEngine.computeSituationalJudgmentPerformance(
        allScenarios = allScenarios,
        progressHistory = learningProgress,
      )
    }
  val dimensions =
    remember(allAnswers, trades, defaultRiskPct) {
      container.scoringEngine.computeDimensionProfiles(
        answers = allAnswers,
        trades = trades,
        defaultRiskLimitPct = defaultRiskPct,
      )
    }
  val riskCoverage =
    remember(trades, defaultRiskPct) {
      container.scoringEngine.computeRiskAndStopLossCoverage(
        finalizedTrades = trades.filter { !it.isDraft },
        defaultRiskLimitPct = defaultRiskPct,
      )
    }

  val scannerSpotlightIds =
    remember {
      listOf(
        "TP-C018", "TP-C019", "TP-C009", "TP-C012",
        "TP-C008", "TP-C007", "TP-C016", "TP-C017",
        "TP-C020", "TP-C013", "TP-C025", "TP-C011",
      )
    }

  fun launchAssessment(type: AssessmentType, topicId: String? = null) {
    scope.launch {
      val selectedQuestions =
        container.adaptiveQuestionnaireEngine.selectInitialQuestions(
          type = type,
          preferredMarket = prefs?.preferredMarket ?: "رمزارز",
          experienceLevel = prefs?.experienceLevel ?: "متوسط",
          previousAnswers = allAnswers,
          observedIndicators = allIndicators,
          topicConceptId = topicId,
        )
      val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
      val listType = Types.newParameterizedType(List::class.java, String::class.java)
      val qIdsJson = moshi.adapter<List<String>>(listType).toJson(selectedQuestions.map { it.questionId })
      val newAssessment =
        BehavioralAssessmentEntity(
          id = UUID.randomUUID().toString(),
          assessmentType = type.id,
          topicConceptId = topicId,
          targetQuestionIdsJson = qIdsJson,
          startedAt = System.currentTimeMillis(),
          status = "IN_PROGRESS",
          contentVersion = container.contentRepository.getContentVersion(),
        )
      container.repository.saveAssessmentSession(newAssessment)
      onStartOrResumeQuiz(newAssessment.id)
    }
  }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "مرکز ارزیابی معامله‌گر",
        subtitle = "دو روش مکمل برای شناخت رفتار و ارزیابی فرایند تصمیم‌گیری",
        onSettingsClick = onOpenSettings,
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).testTag("assessment_center_list"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = selectedSubTab == 0,
            onClick = { selectedSubTab = 0 },
            label = { Text("مرکز ارزیابی") },
            modifier = Modifier.testTag("mindset_tab_center"),
          )
          FilterChip(
            selected = selectedSubTab == 1,
            onClick = { selectedSubTab = 1 },
            label = { Text("پروفایل رفتار معاملاتی") },
            modifier = Modifier.testTag("mindset_tab_profile"),
          )
          FilterChip(
            selected = selectedSubTab == 2,
            onClick = { selectedSubTab = 2 },
            label = { Text("تاریخچه و عملکرد") },
            modifier = Modifier.testTag("mindset_tab_history"),
          )
        }
      }

      if (selectedSubTab == 0) {
        // Unified Active Inventory Summary Banner
        item {
          TradePauseCard(
            borderColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("assessment_center_inventory_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${PersianUtils.formatInt(totalActiveItems, numeralStyle)} مورد فعال ارزیابی",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "یک بانک یکپارچه، دو روش مکمل سنجش",
                  style = MaterialTheme.typography.bodySmall,
                  color = TradePauseTheme.colors.secondaryText,
                )
              }
              StatusBadge(
                text = "غیربالینی • ۱۰۰٪ آفلاین",
                color = TradePauseTheme.colors.info,
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              StatusBadge(
                text = "${PersianUtils.formatInt(allQuestions.size, numeralStyle)} سؤال خودارزیابی رفتاری",
                color = MaterialTheme.colorScheme.primary,
              )
              StatusBadge(
                text = "${PersianUtils.formatInt(allScenarios.size, numeralStyle)} سناریوی تصمیم‌گیری",
                color = TradePauseTheme.colors.cognitivePurple,
              )
            }
          }
        }

        // Scientifically Separated Two Performance Cards
        item {
          TradePauseCard(modifier = Modifier.testTag("assessment_center_separation_card")) {
            Text(
              "تفکیک علمی دو سنجش (بدون ادغام امتیاز)",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              TradePauseCard(
                containerColor = TradePauseTheme.colors.cardSurfaceAlt,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.weight(1f).testTag("behavioral_profile_separate_card"),
              ) {
                Text("پروفایل رفتار معاملاتی", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  "الگوهای رفتاری گزارش‌شده توسط کاربر",
                  style = MaterialTheme.typography.labelSmall,
                  color = TradePauseTheme.colors.secondaryText,
                )
                Spacer(modifier = Modifier.height(6.dp))
                val behLabel =
                  behavioralSummary.assessmentSubscore?.let {
                    "${PersianUtils.formatInt(it, numeralStyle)}٪"
                  } ?: "داده ناکافی"
                StatusBadge(
                  text = behLabel,
                  color =
                    if (behavioralSummary.assessmentSubscore != null) MaterialTheme.colorScheme.primary
                    else TradePauseTheme.colors.disabled,
                )
              }

              TradePauseCard(
                containerColor = TradePauseTheme.colors.cardSurfaceAlt,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.weight(1f).testTag("situational_judgment_separate_card"),
              ) {
                Text("عملکرد در سناریوهای تصمیم‌گیری", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  "میزان انتخاب پاسخ‌های همسو با فرایند تصمیم‌گیری ترجیحی",
                  style = MaterialTheme.typography.labelSmall,
                  color = TradePauseTheme.colors.secondaryText,
                )
                Spacer(modifier = Modifier.height(6.dp))
                val sjLabel =
                  situationalPerformance.processAlignmentPercent?.let { pct ->
                    "${PersianUtils.formatPercent(pct, 0, numeralStyle)} (${
                      PersianUtils.formatInt(situationalPerformance.preferredProcessCount, numeralStyle)
                    }/${PersianUtils.formatInt(situationalPerformance.completedScenariosCount, numeralStyle)})"
                  } ?: "داده ناکافی"
                StatusBadge(
                  text = sjLabel,
                  color =
                    if (situationalPerformance.hasSufficientData) TradePauseTheme.colors.cognitivePurple
                    else TradePauseTheme.colors.disabled,
                )
              }
            }
          }
        }

        if (activeAssessment != null) {
          item {
            TradePauseCard(borderColor = TradePauseTheme.colors.warning) {
              Text("آزمون خودارزیابی ناتمام در حال انتظار", style = MaterialTheme.typography.titleMedium, color = TradePauseTheme.colors.warning)
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                "پاسخ‌های قبلی شما به‌صورت خودکار ذخیره شده‌اند. می‌توانید دقیقاً از ادامه آن بازگردید.",
                style = MaterialTheme.typography.bodySmall,
                color = TradePauseTheme.colors.secondaryText,
              )
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = { onStartOrResumeQuiz(activeAssessment!!.id) },
                modifier = Modifier.fillMaxWidth().testTag("resume_quiz_button"),
              ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                Text("ادامه آزمون ناتمام")
              }
            }
          }
        }

        // Method Card B — Decision Scenarios (200 scenarios)
        item {
          TradePauseCard(
            borderColor = TradePauseTheme.colors.cognitivePurple,
            modifier = Modifier.testTag("decision_scenarios_method_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Science,
                  contentDescription = "سناریوهای تصمیم‌گیری",
                  tint = TradePauseTheme.colors.cognitivePurple,
                )
                Text("سناریوهای تصمیم‌گیری", style = MaterialTheme.typography.titleMedium)
              }
              StatusBadge(
                text = "${PersianUtils.formatInt(allScenarios.size, numeralStyle)} سناریو",
                color = TradePauseTheme.colors.cognitivePurple,
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "بررسی کیفیت تصمیم‌گیری در موقعیت‌های مختلف بازارهای مالی",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text =
                if (situationalPerformance.hasSufficientData) {
                  "${PersianUtils.formatInt(situationalPerformance.completedScenariosCount, numeralStyle)} از ${
                    PersianUtils.formatInt(allScenarios.size, numeralStyle)
                  } سناریو تکمیل شده • همسویی با فرایند ترجیحی: ${
                    PersianUtils.formatPercent(situationalPerformance.processAlignmentPercent ?: 0.0, 0, numeralStyle)
                  }"
                } else {
                  "جلسات متوازن ۵، ۱۰، ۲۰ یا ۲۰۰ سناریویی با پوشش ۵۰ مفهوم، سطوح دشواری و زمینه‌های بازار"
                },
              style = MaterialTheme.typography.labelMedium,
              color = TradePauseTheme.colors.info,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
              onClick = { onOpenDecisionLab(null) },
              modifier = Modifier.fillMaxWidth().testTag("assessment_center_open_decision_lab"),
            ) {
              Icon(Icons.Outlined.Science, contentDescription = null)
              Text(" ورود به آزمایشگاه تصمیم‌گیری (${PersianUtils.formatInt(allScenarios.size, numeralStyle)} سناریو)")
            }
          }
        }

        // Method Card A — Behavioral Self-Assessment (450 questions)
        item {
          TradePauseCard(modifier = Modifier.testTag("behavioral_self_assessment_method_card")) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Psychology,
                  contentDescription = "خودارزیابی رفتاری",
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text("خودارزیابی رفتاری", style = MaterialTheme.typography.titleMedium)
              }
              StatusBadge(
                text = "${PersianUtils.formatInt(allQuestions.size, numeralStyle)} سؤال",
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "شناخت الگوهای رفتاری، سوگیری‌های شناختی و واکنش‌های معاملاتی",
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              "انتخاب تطبیقی بر اساس بازار (${prefs?.preferredMarket ?: "رمزارز"})، سطح تجربه (${prefs?.experienceLevel ?: "متوسط"}) و پاسخ‌های قبلی بدون تکرار.",
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            Spacer(modifier = Modifier.height(12.dp))
            listOf(
              AssessmentType.SHORT,
              AssessmentType.STANDARD,
              AssessmentType.COMPREHENSIVE,
              AssessmentType.PERIODIC,
            ).forEach { type ->
              TradePauseCard(
                containerColor = TradePauseTheme.colors.cardSurfaceAlt,
                contentPadding = PaddingValues(12.dp),
                onClick = { launchAssessment(type) },
                modifier = Modifier.padding(vertical = 4.dp).testTag("start_quiz_${type.id.lowercase()}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(type.titleFa, style = MaterialTheme.typography.titleSmall)
                    Text(type.descriptionFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
                  }
                  StatusBadge(
                    text = "${PersianUtils.formatInt(type.targetCount, numeralStyle)} سؤال",
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }

        // Topic-specific assessment
        item {
          val selectedTopic = allConcepts.firstOrNull { it.conceptId == selectedTopicConceptId }
          TradePauseCard {
            Text("آزمون موضوعی متمرکز (۹ سؤال)", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            ExposedDropdownMenuBox(
              expanded = topicMenuExpanded,
              onExpandedChange = { topicMenuExpanded = it },
            ) {
              OutlinedTextField(
                value = selectedTopic?.let { "${it.titleFa} (${it.titleEn})" } ?: "",
                onValueChange = {},
                readOnly = true,
                label = { Text("انتخاب مفهوم رفتاری") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = topicMenuExpanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(),
              )
              ExposedDropdownMenu(
                expanded = topicMenuExpanded,
                onDismissRequest = { topicMenuExpanded = false },
              ) {
                allConcepts.forEach { concept ->
                  DropdownMenuItem(
                    text = { Text("${concept.titleFa} (${concept.titleEn})") },
                    onClick = {
                      selectedTopicConceptId = concept.conceptId
                      topicMenuExpanded = false
                    },
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
              onClick = { launchAssessment(AssessmentType.TOPIC_SPECIFIC, selectedTopicConceptId) },
              modifier = Modifier.fillMaxWidth().testTag("start_topic_quiz_button"),
            ) {
              Text("شروع آزمون موضوعی")
            }
          }
        }

        // 8.1 Behavioral Scanner
        item {
          Text("اسکنر الگوهای رفتاری (غیرتشخیصی)", style = MaterialTheme.typography.titleMedium)
          Text(
            "نشانه‌های احتمالی مشاهده‌شده بر اساس میزان انطباق پاسخ‌های خودارزیابی شما نمایش داده می‌شوند.",
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        }

        items(scannerSpotlightIds, key = { it }) { conceptId ->
          val concept = container.contentRepository.getConceptById(conceptId)
          if (concept != null) {
            val latestIndicator = allIndicators.firstOrNull { it.conceptId == conceptId }
            val statusLabel =
              when {
                latestIndicator == null -> "نیازمند بررسی بیشتر"
                latestIndicator.score >= 60.0 -> "الگوی مشاهده‌شده (پرتکرار)"
                latestIndicator.score >= 30.0 -> "نشانه‌های احتمالی"
                else -> "فراوانی گزارش‌شده پایین"
              }
            val badgeColor =
              when {
                latestIndicator == null -> TradePauseTheme.colors.disabled
                latestIndicator.score >= 60.0 -> TradePauseTheme.colors.danger
                latestIndicator.score >= 30.0 -> TradePauseTheme.colors.warning
                else -> TradePauseTheme.colors.success
              }
            TradePauseCard(onClick = { onOpenConcept(concept.conceptId) }) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${concept.titleFa} (${concept.titleEn})", style = MaterialTheme.typography.titleSmall)
                  Text(
                    concept.definitionFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = TradePauseTheme.colors.secondaryText,
                  )
                }
                StatusBadge(text = statusLabel, color = badgeColor)
              }
              if (latestIndicator != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  "میزان انطباق پاسخ‌ها: ${PersianUtils.formatPercent(latestIndicator.score, 0, numeralStyle)} (${PersianUtils.formatInt(latestIndicator.evidenceCount, numeralStyle)} پرسش)",
                  style = MaterialTheme.typography.labelSmall,
                  color = badgeColor,
                )
              }
            }
          }
        }
      } else if (selectedSubTab == 1) {
        // Data coverage summary card for Risk & Stop-Loss
        item {
          TradePauseCard(
            borderColor =
              if (riskCoverage.unknownRiskTrades > 0 || riskCoverage.unknownStopLossTrades > 0)
                TradePauseTheme.colors.warning
              else TradePauseTheme.colors.divider,
            modifier = Modifier.testTag("mindset_data_coverage_card"),
          ) {
            Text("پوشش داده ریسک و حد ضرر در ژورنال", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = riskCoverage.dataCoverageMessage,
              style = MaterialTheme.typography.bodySmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            if (riskCoverage.totalRecordedTrades > 0) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  "ریسک: ${PersianUtils.formatInt(riskCoverage.evaluatedRiskTrades, numeralStyle)} ارزیابی‌شده (${PersianUtils.formatInt(riskCoverage.compliantRiskTrades, numeralStyle)} منطبق، ${PersianUtils.formatInt(riskCoverage.violatedRiskTrades, numeralStyle)} عبور از سقف) • ${PersianUtils.formatInt(riskCoverage.unknownRiskTrades, numeralStyle)} نامشخص • رعایت سقف: ${
                    riskCoverage.riskCompliancePercent?.let { PersianUtils.formatPercent(it, 0, numeralStyle) } ?: "نامشخص"
                  }",
                style = MaterialTheme.typography.labelSmall,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text =
                  "حد ضرر: ${PersianUtils.formatInt(riskCoverage.definedStopLossTrades, numeralStyle)} با حد ضرر • ${PersianUtils.formatInt(riskCoverage.noStopLossTrades, numeralStyle)} بدون حد ضرر • ${PersianUtils.formatInt(riskCoverage.unknownStopLossTrades, numeralStyle)} نامشخص • پوشش: ${
                    PersianUtils.formatPercent(riskCoverage.stopLossDataCoveragePercent, 0, numeralStyle)
                  }",
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.secondaryText,
              )
            }
          }
        }
        // 8.4 Multidimensional Behavioral Profile (8 dimensions)
        items(dimensions, key = { it.dimension.id }) { dim ->
          TradePauseCard {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${dim.dimension.titleFa} (${dim.dimension.titleEn})", style = MaterialTheme.typography.titleMedium)
                Text(dim.dimension.descriptionFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
              }
              StatusBadge(
                text = dim.score?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "بدون داده",
                color =
                  when {
                    dim.score == null -> TradePauseTheme.colors.disabled
                    dim.score >= 70 -> TradePauseTheme.colors.success
                    dim.score >= 45 -> TradePauseTheme.colors.warning
                    else -> TradePauseTheme.colors.danger
                  },
              )
            }
            if (dim.score != null) {
              Spacer(modifier = Modifier.height(8.dp))
              LinearProgressIndicator(
                progress = { dim.score / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = TradePauseTheme.colors.divider,
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                "خودارزیابی (۵۵٪): ${dim.selfReportScore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "—"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                "ژورنال (۴۵٪): ${dim.observedTradeScore?.let { "${PersianUtils.formatInt(it, numeralStyle)}٪" } ?: "—"}",
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.info,
              )
              Text(
                "شواهد معتبر: ${PersianUtils.formatInt(dim.evidenceCount, numeralStyle)}",
                style = MaterialTheme.typography.labelSmall,
                color = TradePauseTheme.colors.secondaryText,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(dim.calculationExplanation, style = MaterialTheme.typography.labelSmall, color = TradePauseTheme.colors.secondaryText)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              dim.recommendedConceptIds.forEach { cid ->
                val title = container.contentRepository.getConceptById(cid)?.titleFa ?: cid
                TextButton(onClick = { onOpenConcept(cid) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                  Text("مطالعه: $title", style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }
      } else {
        // Tab 2: Separate Situational Judgment Performance + Behavioral Self-Assessment History
        item {
          TradePauseCard(
            borderColor = TradePauseTheme.colors.cognitivePurple,
            modifier = Modifier.testTag("history_situational_judgment_card"),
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
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = situationalPerformance.statusMessageFa,
              style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = situationalPerformance.explanationFa,
              style = MaterialTheme.typography.labelSmall,
              color = TradePauseTheme.colors.secondaryText,
            )
            if (situationalPerformance.hasSufficientData) {
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                "تکمیل‌شده: ${PersianUtils.formatInt(situationalPerformance.completedScenariosCount, numeralStyle)} از ${
                  PersianUtils.formatInt(situationalPerformance.totalActiveScenarios, numeralStyle)
                } • انتخاب‌های همسو: ${PersianUtils.formatInt(situationalPerformance.preferredProcessCount, numeralStyle)}",
                style = MaterialTheme.typography.labelMedium,
                color = TradePauseTheme.colors.info,
              )
              if (situationalPerformance.breakdownByDifficulty.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  situationalPerformance.breakdownByDifficulty.forEach { item ->
                    StatusBadge(
                      text = "${item.label}: ${PersianUtils.formatPercent(item.alignmentPercent, 0, numeralStyle)}",
                      color = TradePauseTheme.colors.warning,
                    )
                  }
                }
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = { onOpenDecisionLab(null) },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("ادامه تمرین در آزمایشگاه تصمیم‌گیری")
            }
          }
        }

        // Behavioral History & Comparison
        val completed = assessments.filter { it.status == "COMPLETED" }
        if (completed.isEmpty()) {
          item {
            EmptyStateView(
              icon = Icons.Outlined.History,
              title = "هنوز خودارزیابی رفتاری تکمیل نشده است",
              description = "پس از تکمیل اولین آزمون خودارزیابی، سوابق و مقایسه روند تغییرات رفتاری شما در اینجا نمایش داده می‌شوند.",
              actionLabel = "شروع آزمون سریع",
              onAction = { launchAssessment(AssessmentType.SHORT) },
            )
          }
        } else {
          if (completed.size >= 2) {
            item {
              val latest = completed[0].totalScore ?: 0.0
              val previous = completed[1].totalScore ?: 0.0
              val delta = latest - previous
              TradePauseCard {
                Text("مقایسه دو خودارزیابی رفتاری اخیر", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text =
                    if (delta >= 0) "امتیاز انضباط نسبت به نوبت قبل ${PersianUtils.formatNumber(delta, 1, numeralStyle)}٪ بهبود داشته است."
                    else "امتیاز انضباط نسبت به نوبت قبل ${PersianUtils.formatNumber(-delta, 1, numeralStyle)}٪ کاهش نشان می‌دهد.",
                  style = MaterialTheme.typography.bodySmall,
                  color = if (delta >= 0) TradePauseTheme.colors.success else TradePauseTheme.colors.warning,
                )
              }
            }
          }
          items(completed, key = { it.id }) { ass ->
            val typeTitle = AssessmentType.entries.firstOrNull { it.id == ass.assessmentType }?.titleFa ?: ass.assessmentType
            TradePauseCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(typeTitle, style = MaterialTheme.typography.titleSmall)
                  Text(
                    PersianUtils.formatDate(ass.completedAt ?: ass.startedAt, calendarPref, numeralStyle, includeTime = true),
                    style = MaterialTheme.typography.labelSmall,
                    color = TradePauseTheme.colors.secondaryText,
                  )
                }
                StatusBadge(
                  text = "انضباط: ${PersianUtils.formatNumber(ass.totalScore ?: 0.0, 0, numeralStyle)}٪",
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }
}
