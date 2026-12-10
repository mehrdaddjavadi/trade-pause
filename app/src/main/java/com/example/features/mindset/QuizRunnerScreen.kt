package com.example.features.mindset

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.content.QuestionItem
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import com.example.data.entities.AssessmentAnswerEntity
import com.example.data.entities.BehavioralAssessmentEntity
import com.example.data.entities.BehavioralIndicatorEntity
import com.example.ui.components.StatusBadge
import com.example.ui.components.TradePauseCard
import com.example.ui.components.TradePauseTopBar
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun QuizRunnerScreen(
  assessmentId: String,
  container: AppContainer,
  onFinished: () -> Unit,
  onBack: () -> Unit,
) {
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN
  val scope = rememberCoroutineScope()

  var assessment by remember { mutableStateOf<BehavioralAssessmentEntity?>(null) }
  val questionQueue = remember { mutableStateListOf<QuestionItem>() }
  var currentIndex by remember { mutableIntStateOf(0) }
  val selectedValues = remember { mutableMapOf<String, Int>() }
  var completedIndicators by remember { mutableStateOf<List<BehavioralIndicatorEntity>?>(null) }
  var completedDisciplineScore by remember { mutableStateOf<Double?>(null) }

  LaunchedEffect(assessmentId) {
    val db = container.database.assessmentDao()
    val loaded = db.getAssessmentById(assessmentId) ?: return@LaunchedEffect
    assessment = loaded
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val listType = Types.newParameterizedType(List::class.java, String::class.java)
    val qIds =
      runCatching { moshi.adapter<List<String>>(listType).fromJson(loaded.targetQuestionIdsJson) }
        .getOrNull()
        .orEmpty()
    val loadedQuestions = qIds.mapNotNull { container.contentRepository.getQuestionById(it) }
    questionQueue.clear()
    questionQueue.addAll(loadedQuestions)

    val existingAnswers = db.getAllAnswersOnce().filter { it.assessmentId == assessmentId }
    existingAnswers.forEach { selectedValues[it.questionId] = it.answerValue }
    val firstUnanswered = loadedQuestions.indexOfFirst { it.questionId !in selectedValues }
    currentIndex = if (firstUnanswered >= 0) firstUnanswered else (loadedQuestions.size - 1).coerceAtLeast(0)
  }

  Scaffold(
    topBar = {
      TradePauseTopBar(
        title = "ارزیابی رفتاری",
        subtitle = if (completedIndicators == null) "پیشرفت خودکار ذخیره می‌شود" else "گزارش خلاصه ارزیابی",
        onBackClick = onBack,
      )
    }
  ) { padding ->
    if (completedIndicators != null) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        TradePauseCard {
          Text("نتیجه خودارزیابی ثبت شد", style = MaterialTheme.typography.titleLarge)
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "شاخص انضباط در این نشست: ${
                PersianUtils.formatNumber(completedDisciplineScore ?: 0.0, 0, numeralStyle)
              }٪",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = container.contentRepository.getScoringRules().assessmentDesign.scoring.cautionFa,
            style = MaterialTheme.typography.bodySmall,
            color = TradePauseTheme.colors.secondaryText,
          )
        }

        completedIndicators!!.forEach { ind ->
          val title = container.contentRepository.getConceptById(ind.conceptId)?.titleFa ?: ind.conceptId
          val band = container.scoringEngine.findBandForScore(ind.score)
          TradePauseCard {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
              StatusBadge(
                text = "${PersianUtils.formatPercent(ind.score, 0, numeralStyle)} • ${ind.bandLabel}",
                color =
                  when {
                    ind.score >= 65 -> TradePauseTheme.colors.danger
                    ind.score >= 35 -> TradePauseTheme.colors.warning
                    else -> TradePauseTheme.colors.success
                  },
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(band.interpretationFa, style = MaterialTheme.typography.bodySmall, color = TradePauseTheme.colors.secondaryText)
          }
        }

        Button(onClick = onFinished, modifier = Modifier.fillMaxWidth().testTag("quiz_done_button")) {
          Text("بازگشت به ذهنیت")
        }
      }
      return@Scaffold
    }

    val currentQ = questionQueue.getOrNull(currentIndex)
    if (currentQ == null) {
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        Text("در حال بارگذاری پرسش‌ها...", style = MaterialTheme.typography.bodyLarge)
      }
      return@Scaffold
    }

    var currentSelection by remember(currentQ.questionId) {
      mutableStateOf(selectedValues[currentQ.questionId])
    }

    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "پرسش ${PersianUtils.formatInt(currentIndex + 1, numeralStyle)} از ${PersianUtils.formatInt(questionQueue.size, numeralStyle)}",
          style = MaterialTheme.typography.labelLarge,
        )
        Text(
          text = "${currentQ.stage} • ${currentQ.focus}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      LinearProgressIndicator(
        progress = { (currentIndex + 1).toFloat() / questionQueue.size.coerceAtLeast(1).toFloat() },
        modifier = Modifier.fillMaxWidth().height(6.dp),
      )

      TradePauseCard {
        Text(currentQ.conceptFa, style = MaterialTheme.typography.labelMedium, color = TradePauseTheme.colors.warning)
        Spacer(modifier = Modifier.height(6.dp))
        Text(currentQ.questionFa, style = MaterialTheme.typography.titleMedium)
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        currentQ.options.forEach { opt ->
          val isSelected = currentSelection == opt.value
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .clickable {
                  currentSelection = opt.value
                  selectedValues[currentQ.questionId] = opt.value
                  scope.launch {
                    container.repository.saveAssessmentAnswer(
                      AssessmentAnswerEntity(
                        id = "${assessmentId}_${currentQ.questionId}",
                        assessmentId = assessmentId,
                        questionId = currentQ.questionId,
                        conceptId = currentQ.conceptId,
                        selectedOptionLabel = opt.labelFa,
                        answerValue = opt.value,
                        answeredAt = System.currentTimeMillis(),
                      )
                    )
                  }
                }
                .testTag("quiz_option_${opt.value}"),
            shape = MaterialTheme.shapes.medium,
            color =
              if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
              else TradePauseTheme.colors.cardSurface,
            border =
              BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else TradePauseTheme.colors.divider,
              ),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(opt.labelFa, style = MaterialTheme.typography.bodyLarge)
              Text(
                PersianUtils.formatInt(opt.value, numeralStyle),
                style = MaterialTheme.typography.labelMedium,
                color = TradePauseTheme.colors.secondaryText,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (currentIndex > 0) {
          OutlinedButton(
            onClick = { currentIndex -= 1 },
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Text("قبلی")
          }
        }
        Button(
          onClick = {
            val chosenVal = currentSelection ?: return@Button
            // Adaptive follow-up: inject at most 1 follow-up if frequent risk signal and queue <= 28
            if (chosenVal >= 3 && questionQueue.size < 28 && currentIndex == questionQueue.lastIndex) {
              val followUp =
                container.adaptiveQuestionnaireEngine.selectFollowUpQuestion(
                  answeredQuestion = currentQ,
                  answerValue = chosenVal,
                  currentSessionQuestionIds = questionQueue.map { it.questionId },
                )
              if (followUp != null) {
                questionQueue.add(followUp)
                scope.launch {
                  val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
                  val listType = Types.newParameterizedType(List::class.java, String::class.java)
                  val updatedIdsJson =
                    moshi.adapter<List<String>>(listType).toJson(questionQueue.map { it.questionId })
                  assessment?.let {
                    val updated = it.copy(targetQuestionIdsJson = updatedIdsJson)
                    assessment = updated
                    container.repository.saveAssessmentSession(updated)
                  }
                }
                currentIndex += 1
                return@Button
              }
            }

            if (currentIndex < questionQueue.lastIndex) {
              currentIndex += 1
            } else {
              // Complete assessment
              scope.launch {
                val now = System.currentTimeMillis()
                val answersList =
                  container.database.assessmentDao().getAllAnswersOnce().filter {
                    it.assessmentId == assessmentId
                  }
                val riskPct =
                  container.scoringEngine.calculateNormalizedRiskPercent(
                    answersList.map { it.answerValue }
                  )
                val disciplinePct = (100.0 - riskPct).coerceIn(0.0, 100.0)
                val indicators =
                  container.scoringEngine.computeAssessmentIndicators(assessmentId, answersList, now)
                val baseAss =
                  assessment
                    ?: BehavioralAssessmentEntity(
                      id = assessmentId,
                      assessmentType = "STANDARD",
                      targetQuestionIdsJson = "[]",
                      startedAt = now,
                      status = "IN_PROGRESS",
                      contentVersion = container.contentRepository.getContentVersion(),
                    )
                container.repository.completeAssessment(
                  assessment =
                    baseAss.copy(
                      completedAt = now,
                      status = "COMPLETED",
                      totalScore = disciplinePct,
                      riskSignalPercent = riskPct,
                    ),
                  indicators = indicators,
                )
                completedDisciplineScore = disciplinePct
                completedIndicators = indicators
              }
            }
          },
          enabled = currentSelection != null,
          modifier = Modifier.weight(2f).height(48.dp).testTag("quiz_next_button"),
        ) {
          Text(if (currentIndex < questionQueue.lastIndex) "سؤال بعدی" else "تکمیل و محاسبه نتیجه")
        }
      }
    }
  }
}
