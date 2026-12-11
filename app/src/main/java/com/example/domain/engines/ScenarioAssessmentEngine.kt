package com.example.domain.engines

import com.example.core.content.ScenarioItem
import com.example.data.entities.LearningProgressEntity
import com.squareup.moshi.JsonClass
import kotlin.math.floor
import kotlin.random.Random

@JsonClass(generateAdapter = true)
data class DecisionLabSessionState(
  val sessionId: String,
  val requestedCount: Int,
  val scenarioIds: List<String>,
  val currentIndex: Int = 0,
  val filterSummaryFa: String = "",
  val shortfallNoticeFa: String? = null,
  val startedAt: Long = System.currentTimeMillis(),
)

data class ScenarioFilterCriteria(
  val conceptId: String? = null,
  val difficulty: String? = null,
  val marketContext: String? = null,
  val onlyUncompleted: Boolean = false,
)

data class ScenarioSelectionResult(
  val selectedScenarios: List<ScenarioItem>,
  val requestedCount: Int,
  val availablePoolSize: Int,
  val isShortfall: Boolean,
  val shortfallExplanationFa: String? = null,
  val uniqueConceptsCount: Int = selectedScenarios.map { it.conceptId }.distinct().size,
  val difficultyDistribution: Map<String, Int> =
    selectedScenarios.groupingBy { normalizeMeta(it.difficulty) }.eachCount(),
  val marketContextDistribution: Map<String, Int> =
    selectedScenarios.groupingBy { normalizeMeta(it.marketContext) }.eachCount(),
)

data class SituationalBreakdownItem(
  val label: String,
  val completedCount: Int,
  val preferredCount: Int,
  val alignmentPercent: Double,
)

data class SituationalJudgmentPerformance(
  val hasSufficientData: Boolean,
  val totalActiveScenarios: Int,
  val completedScenariosCount: Int,
  val preferredProcessCount: Int,
  val processAlignmentPercent: Double?,
  val statusMessageFa: String,
  val explanationFa: String,
  val breakdownByDifficulty: List<SituationalBreakdownItem>,
  val breakdownByMarketContext: List<SituationalBreakdownItem>,
  val breakdownByConcept: List<SituationalBreakdownItem>,
)

private fun normalizeMeta(value: String?): String =
  value?.trim()?.takeIf { it.isNotEmpty() } ?: "نامشخص"

class ScenarioSelectionEngine {

  companion object {
    val SESSION_SIZES = listOf(5, 10, 20, 200)
  }

  fun selectBalancedScenarios(
    allScenarios: List<ScenarioItem>,
    requestedCount: Int,
    criteria: ScenarioFilterCriteria = ScenarioFilterCriteria(),
    progressHistory: List<LearningProgressEntity> = emptyList(),
    seed: Long? = null,
    random: Random? = null,
  ): ScenarioSelectionResult {
    val distinctScenarios = allScenarios.distinctBy { it.scenarioId }
    val completedIds =
      progressHistory
        .filter { it.contentType == "SCENARIO" && it.completed }
        .map { it.contentId }
        .toSet()

    val filteredPool =
      distinctScenarios.filter { scenario ->
        val matchesConcept =
          criteria.conceptId.isNullOrBlank() || scenario.conceptId == criteria.conceptId
        val matchesDifficulty =
          criteria.difficulty.isNullOrBlank() ||
            criteria.difficulty == "همه" ||
            normalizeMeta(scenario.difficulty) == criteria.difficulty
        val matchesMarket =
          criteria.marketContext.isNullOrBlank() ||
            criteria.marketContext == "همه" ||
            normalizeMeta(scenario.marketContext) == criteria.marketContext
        val matchesUncompleted = !criteria.onlyUncompleted || scenario.scenarioId !in completedIds
        matchesConcept && matchesDifficulty && matchesMarket && matchesUncompleted
      }

    if (requestedCount <= 0 || filteredPool.isEmpty()) {
      return ScenarioSelectionResult(
        selectedScenarios = emptyList(),
        requestedCount = requestedCount.coerceAtLeast(0),
        availablePoolSize = filteredPool.size,
        isShortfall = requestedCount > 0 && filteredPool.isEmpty(),
        shortfallExplanationFa =
          if (requestedCount > 0 && filteredPool.isEmpty()) {
            "هیچ سناریویی با فیلترهای انتخاب‌شده یافت نشد. فیلترها را تغییر دهید."
          } else {
            null
          },
      )
    }

    val rng = random ?: seed?.let { Random(it) } ?: Random.Default

    if (requestedCount >= filteredPool.size) {
      val shuffledAll = filteredPool.shuffled(rng)
      val shortfall = filteredPool.size < requestedCount
      val explanation =
        if (shortfall) {
          "با فیلترهای انتخاب‌شده تنها ${filteredPool.size} سناریو در بانک فعال موجود است؛ همه موارد موجود بدون تکرار یا افزودن سناریوی ساختگی انتخاب شدند."
        } else {
          null
        }
      return ScenarioSelectionResult(
        selectedScenarios = shuffledAll,
        requestedCount = requestedCount,
        availablePoolSize = filteredPool.size,
        isShortfall = shortfall,
        shortfallExplanationFa = explanation,
      )
    }

    val difficultyCounts = filteredPool.groupingBy { normalizeMeta(it.difficulty) }.eachCount()
    val contextCounts = filteredPool.groupingBy { normalizeMeta(it.marketContext) }.eachCount()

    val difficultyTargets = allocateLargestRemainder(difficultyCounts, requestedCount, rng)
    val contextTargets = allocateLargestRemainder(contextCounts, requestedCount, rng)

    val lastViewedById =
      progressHistory
        .filter { it.contentType == "SCENARIO" }
        .associate { it.contentId to it.lastViewedAt }
    val seenTimes = filteredPool.mapNotNull { lastViewedById[it.scenarioId] }
    val minTime = seenTimes.minOrNull() ?: 0L
    val maxTime = seenTimes.maxOrNull() ?: 0L

    val remaining = filteredPool.shuffled(rng).toMutableList()
    val selected = ArrayList<ScenarioItem>(requestedCount)
    val selectedConcepts = HashMap<String, Int>()
    val selectedDifficulties = HashMap<String, Int>()
    val selectedContexts = HashMap<String, Int>()

    while (selected.size < requestedCount && remaining.isNotEmpty()) {
      var bestIdx = 0
      var bestScore = Double.NEGATIVE_INFINITY

      for (i in remaining.indices) {
        val candidate = remaining[i]
        val diffKey = normalizeMeta(candidate.difficulty)
        val ctxKey = normalizeMeta(candidate.marketContext)

        val conceptUsed = selectedConcepts[candidate.conceptId] ?: 0
        val conceptScore =
          if (conceptUsed == 0) {
            1000.0
          } else {
            -(conceptUsed * 300.0)
          }

        val diffTarget = difficultyTargets[diffKey] ?: 0
        val diffUsed = selectedDifficulties[diffKey] ?: 0
        val diffScore =
          if (diffUsed < diffTarget) {
            120.0 + (120.0 * (diffTarget - diffUsed).toDouble() / diffTarget.coerceAtLeast(1))
          } else {
            -25.0
          }

        val ctxTarget = contextTargets[ctxKey] ?: 0
        val ctxUsed = selectedContexts[ctxKey] ?: 0
        val ctxScore =
          if (ctxUsed < ctxTarget) {
            120.0 + (120.0 * (ctxTarget - ctxUsed).toDouble() / ctxTarget.coerceAtLeast(1))
          } else {
            -25.0
          }

        val lastViewed = lastViewedById[candidate.scenarioId]
        val recencyScore =
          when {
            lastViewed == null -> 12.0
            maxTime > minTime -> 10.0 * (maxTime - lastViewed).toDouble() / (maxTime - minTime).toDouble()
            else -> 4.0
          }

        val jitter = rng.nextDouble() * 4.0
        val totalScore = conceptScore + diffScore + ctxScore + recencyScore + jitter
        if (totalScore > bestScore) {
          bestScore = totalScore
          bestIdx = i
        }
      }

      val chosen = remaining.removeAt(bestIdx)
      selected.add(chosen)
      selectedConcepts[chosen.conceptId] = (selectedConcepts[chosen.conceptId] ?: 0) + 1
      val dKey = normalizeMeta(chosen.difficulty)
      selectedDifficulties[dKey] = (selectedDifficulties[dKey] ?: 0) + 1
      val cKey = normalizeMeta(chosen.marketContext)
      selectedContexts[cKey] = (selectedContexts[cKey] ?: 0) + 1
    }

    return ScenarioSelectionResult(
      selectedScenarios = selected,
      requestedCount = requestedCount,
      availablePoolSize = filteredPool.size,
      isShortfall = false,
      shortfallExplanationFa = null,
    )
  }

  private fun allocateLargestRemainder(
    counts: Map<String, Int>,
    targetTotal: Int,
    rng: Random,
  ): Map<String, Int> {
    val totalPool = counts.values.sum()
    if (totalPool <= 0 || targetTotal <= 0) return emptyMap()

    val quotas = HashMap<String, Int>(counts.size)
    val remainders = mutableListOf<Triple<String, Double, Double>>()
    var allocated = 0

    for ((key, count) in counts) {
      val exact = (count.toDouble() * targetTotal.toDouble()) / totalPool.toDouble()
      val base = floor(exact).toInt().coerceAtMost(count)
      quotas[key] = base
      allocated += base
      remainders.add(Triple(key, exact - base, rng.nextDouble()))
    }

    var leftover = (targetTotal - allocated).coerceAtLeast(0)
    if (leftover > 0) {
      val sorted =
        remainders.sortedWith(
          compareByDescending<Triple<String, Double, Double>> { it.second }
            .thenByDescending { it.third }
        )
      var idx = 0
      while (leftover > 0 && idx < sorted.size) {
        val key = sorted[idx].first
        val maxAvail = counts[key] ?: 0
        val current = quotas[key] ?: 0
        if (current < maxAvail) {
          quotas[key] = current + 1
          leftover--
        }
        idx++
      }
    }
    return quotas
  }

  fun computeSituationalJudgmentPerformance(
    allScenarios: List<ScenarioItem>,
    progressHistory: List<LearningProgressEntity>,
  ): SituationalJudgmentPerformance {
    val scenariosById = allScenarios.distinctBy { it.scenarioId }.associateBy { it.scenarioId }
    val validCompletions =
      progressHistory
        .filter { it.contentType == "SCENARIO" && it.completed }
        .associateBy { it.contentId }
        .mapNotNull { (scenarioId, progress) ->
          val scenario = scenariosById[scenarioId] ?: return@mapNotNull null
          val selectedId = progress.selectedOptionId?.takeIf { optId ->
            scenario.options.any { it.optionId == optId }
          } ?: return@mapNotNull null
          scenario to (selectedId == scenario.processPreferredOption)
        }

    val completedCount = validCompletions.size
    val preferredCount = validCompletions.count { it.second }

    if (completedCount == 0) {
      return SituationalJudgmentPerformance(
        hasSufficientData = false,
        totalActiveScenarios = scenariosById.size,
        completedScenariosCount = 0,
        preferredProcessCount = 0,
        processAlignmentPercent = null,
        statusMessageFa = "داده کافی برای ارزیابی عملکرد تصمیم‌گیری ثبت نشده است.",
        explanationFa =
          "عملکرد در سناریوهای تصمیم‌گیری به‌طور مستقل از خودارزیابی رفتاری محاسبه می‌شود. پس از تکمیل اولین سناریو و انتخاب گزینه، درصد همسویی با فرایند ترجیحی نمایش داده خواهد شد.",
        breakdownByDifficulty = emptyList(),
        breakdownByMarketContext = emptyList(),
        breakdownByConcept = emptyList(),
      )
    }

    val alignmentPercent = (preferredCount.toDouble() / completedCount.toDouble()) * 100.0

    fun buildBreakdown(keySelector: (ScenarioItem) -> String): List<SituationalBreakdownItem> =
      validCompletions
        .groupBy { keySelector(it.first) }
        .map { (label, list) ->
          val pref = list.count { it.second }
          SituationalBreakdownItem(
            label = label,
            completedCount = list.size,
            preferredCount = pref,
            alignmentPercent = (pref.toDouble() / list.size.toDouble()) * 100.0,
          )
        }
        .sortedByDescending { it.completedCount }

    val statusMsg =
      when {
        alignmentPercent >= 75.0 -> "همسویی بالا با فرایند تصمیم‌گیری ترجیحی"
        alignmentPercent >= 50.0 -> "عملکرد متعادل با فرصت تقویت فرایند تصمیم‌گیری"
        else -> "نیاز به تمرین بیشتر برای تشخیص گزینه‌های فرایندمحور"
      }

    return SituationalJudgmentPerformance(
      hasSufficientData = true,
      totalActiveScenarios = scenariosById.size,
      completedScenariosCount = completedCount,
      preferredProcessCount = preferredCount,
      processAlignmentPercent = alignmentPercent,
      statusMessageFa = statusMsg,
      explanationFa =
        "این شاخص صرفاً نسبت انتخاب گزینه‌های همسو با فرایند تصمیم‌گیری ترجیحی در سناریوهای تکمیل‌شده است و با امتیاز خودارزیابی رفتاری ادغام نمی‌شود.",
      breakdownByDifficulty = buildBreakdown { normalizeMeta(it.difficulty) },
      breakdownByMarketContext = buildBreakdown { normalizeMeta(it.marketContext) },
      breakdownByConcept = buildBreakdown { it.conceptFa.ifBlank { it.conceptId } },
    )
  }
}
