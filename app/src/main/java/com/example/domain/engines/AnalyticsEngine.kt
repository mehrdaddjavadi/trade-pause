package com.example.domain.engines

import com.example.data.entities.TradeEntity
import kotlin.math.abs

enum class AnalyticsPeriod(val labelFa: String) {
  ALL("کل دوره"),
  DAILY("امروز"),
  WEEKLY("۷ روز اخیر"),
  MONTHLY("۳۰ روز اخیر"),
  CUSTOM("بازه دلخواه"),
}

data class BehavioralCorrelationInsight(
  val title: String,
  val summary: String,
  val sampleSize: Int,
  val caveat: String = "همبستگی مشاهده‌شده به معنای رابطه علت‌ومعلولی قطعی نیست.",
)

data class TradeAnalyticsReport(
  val totalTrades: Int,
  val draftCount: Int,
  val closedWithResultCount: Int,
  val winningTrades: Int,
  val losingTrades: Int,
  val winRatePercent: Double?,
  val averageProfit: Double?,
  val averageLoss: Double?,
  val averageRiskPercent: Double?,
  val profitFactor: Double?,
  val maxObservedDrawdown: Double?,
  val maxConsecutiveWins: Int,
  val maxConsecutiveLosses: Int,
  val ruleAdherencePercent: Double?,
  val totalNetPnl: Double,
  val cumulativePnlSeries: List<Double>,
  val emotionalPerformanceBars: List<Pair<String, Double>>,
  val correlations: List<BehavioralCorrelationInsight>,
  val periodDescription: String,
  val insufficientDataMessage: String?,
)

data class WhatIfReport(
  val actualNetPnl: Double,
  val hypotheticalNetPnl: Double,
  val difference: Double,
  val affectedTradesCount: Int,
  val scenarioTitle: String,
  val explanation: String,
  val disclaimer: String =
    "این نتیجه یک شبیه‌سازی فرضی بر اساس داده‌های تاریخی شماست و تضمین عملکرد واقعی در بازار نیست.",
)

class AnalyticsEngine {

  fun filterByPeriod(
    trades: List<TradeEntity>,
    period: AnalyticsPeriod,
    nowMillis: Long = System.currentTimeMillis(),
    customStartMillis: Long? = null,
    customEndMillis: Long? = null,
  ): List<TradeEntity> {
    val cutoff =
      when (period) {
        AnalyticsPeriod.ALL -> return trades
        AnalyticsPeriod.DAILY -> nowMillis - 24L * 3600_000L
        AnalyticsPeriod.WEEKLY -> nowMillis - 7L * 24L * 3600_000L
        AnalyticsPeriod.MONTHLY -> nowMillis - 30L * 24L * 3600_000L
        AnalyticsPeriod.CUSTOM -> {
          val start = customStartMillis ?: 0L
          val end = customEndMillis ?: nowMillis
          return trades.filter { it.entryDate in start..end }
        }
      }
    return trades.filter { it.entryDate >= cutoff }
  }

  fun computeReport(
    trades: List<TradeEntity>,
    periodLabel: String,
    defaultRiskLimitPct: Double,
  ): TradeAnalyticsReport {
    val drafts = trades.count { it.isDraft }
    val finalized = trades.filter { !it.isDraft }.sortedBy { it.entryDate }
    val withResult = finalized.filter { it.netResult != null }

    if (finalized.isEmpty()) {
      return TradeAnalyticsReport(
        totalTrades = 0,
        draftCount = drafts,
        closedWithResultCount = 0,
        winningTrades = 0,
        losingTrades = 0,
        winRatePercent = null,
        averageProfit = null,
        averageLoss = null,
        averageRiskPercent = null,
        profitFactor = null,
        maxObservedDrawdown = null,
        maxConsecutiveWins = 0,
        maxConsecutiveLosses = 0,
        ruleAdherencePercent = null,
        totalNetPnl = 0.0,
        cumulativePnlSeries = emptyList(),
        emotionalPerformanceBars = emptyList(),
        correlations = emptyList(),
        periodDescription = periodLabel,
        insufficientDataMessage =
          "در این بازه هنوز معامله نهایی‌شده‌ای ثبت نشده است. آمار فقط از داده‌های واقعی ژورنال محاسبه می‌شوند.",
      )
    }

    val wins = withResult.filter { (it.netResult ?: 0.0) > 0.0 }
    val losses = withResult.filter { (it.netResult ?: 0.0) < 0.0 }
    val winRate =
      if (withResult.isNotEmpty()) (wins.size.toDouble() / withResult.size) * 100.0 else null

    val avgWin = if (wins.isNotEmpty()) wins.mapNotNull { it.netResult }.average() else null
    val avgLoss = if (losses.isNotEmpty()) losses.mapNotNull { it.netResult }.average() else null

    val risks = finalized.mapNotNull { it.riskPercentage }
    val avgRisk = if (risks.isNotEmpty()) risks.average() else null

    val grossWins = wins.sumOf { it.netResult ?: 0.0 }
    val grossLossesAbs = abs(losses.sumOf { it.netResult ?: 0.0 })
    val profitFactor =
      if (wins.isNotEmpty() && grossLossesAbs > 1e-9) grossWins / grossLossesAbs else null

    // Streaks & Cumulative P&L series
    var curWins = 0
    var maxWins = 0
    var curLosses = 0
    var maxLosses = 0
    var runningPnl = 0.0
    val series = mutableListOf<Double>()

    for (t in withResult) {
      val net = t.netResult ?: continue
      runningPnl += net
      series.add(runningPnl)
      if (net > 0.0) {
        curWins++
        curLosses = 0
        if (curWins > maxWins) maxWins = curWins
      } else if (net < 0.0) {
        curLosses++
        curWins = 0
        if (curLosses > maxLosses) maxLosses = curLosses
      } else {
        curWins = 0
        curLosses = 0
      }
    }

    // Sequential maximum drawdown: prefer recorded account balanceAfter when >= 2 trades have it
    val sequentialBalances = finalized.mapNotNull { it.balanceAfter }
    val maxDrawdown =
      when {
        sequentialBalances.size >= 2 -> computeMaxDrawdownPercent(sequentialBalances)
        series.size >= 3 -> computeAbsoluteDrawdown(series)
        else -> null
      }

    val ruleAdherence = (finalized.count { it.ruleAdherence }.toDouble() / finalized.size) * 100.0

    val emotionalBars =
      withResult
        .groupBy { it.emotionalState.ifBlank { "ثبت‌نشده" } }
        .map { (emotion, group) ->
          emotion to group.mapNotNull { it.netResult }.average()
        }
        .sortedByDescending { it.second }

    val correlations = buildCorrelations(finalized, withResult, defaultRiskLimitPct)

    return TradeAnalyticsReport(
      totalTrades = finalized.size,
      draftCount = drafts,
      closedWithResultCount = withResult.size,
      winningTrades = wins.size,
      losingTrades = losses.size,
      winRatePercent = winRate,
      averageProfit = avgWin,
      averageLoss = avgLoss,
      averageRiskPercent = avgRisk,
      profitFactor = profitFactor,
      maxObservedDrawdown = maxDrawdown,
      maxConsecutiveWins = maxWins,
      maxConsecutiveLosses = maxLosses,
      ruleAdherencePercent = ruleAdherence,
      totalNetPnl = runningPnl,
      cumulativePnlSeries = series,
      emotionalPerformanceBars = emotionalBars,
      correlations = correlations,
      periodDescription = periodLabel,
      insufficientDataMessage =
        if (withResult.size < 3) {
          "برای تحلیل‌های همبستگی دقیق‌تر حداقل ۳ معامله با نتیجه ثبت‌شده نیاز است (تعداد فعلی: ${withResult.size})."
        } else {
          null
        },
    )
  }

  private fun computeMaxDrawdownPercent(balances: List<Double>): Double {
    var peak = balances.first()
    var maxDdPct = 0.0
    for (b in balances) {
      if (b > peak) peak = b
      if (peak > 1e-9) {
        val dd = ((peak - b) / peak) * 100.0
        if (dd > maxDdPct) maxDdPct = dd
      }
    }
    return maxDdPct
  }

  private fun computeAbsoluteDrawdown(cumulativePnl: List<Double>): Double {
    var peak = 0.0
    var maxDd = 0.0
    for (v in cumulativePnl) {
      if (v > peak) peak = v
      val dd = peak - v
      if (dd > maxDd) maxDd = dd
    }
    return maxDd
  }

  private fun buildCorrelations(
    finalized: List<TradeEntity>,
    withResult: List<TradeEntity>,
    defaultRiskLimitPct: Double,
  ): List<BehavioralCorrelationInsight> {
    if (withResult.size < 3) return emptyList()
    val insights = mutableListOf<BehavioralCorrelationInsight>()

    // 1. Rule violations vs performance
    val adhered = withResult.filter { it.ruleAdherence }
    val violated = withResult.filter { !it.ruleAdherence }
    if (adhered.isNotEmpty() && violated.isNotEmpty()) {
      val adheredAvg = adhered.mapNotNull { it.netResult }.average()
      val violatedAvg = violated.mapNotNull { it.netResult }.average()
      insights.add(
        BehavioralCorrelationInsight(
          title = "پایبندی به قوانین در برابر نتیجه معاملات",
          summary =
            "میانگین نتیجه معاملات منطبق با قوانین (${adhered.size} مورد): ${String.format("%.1f", adheredAvg)} | معاملات دارای نقض قانون (${violated.size} مورد): ${String.format("%.1f", violatedAvg)}.",
          sampleSize = withResult.size,
        )
      )
    }

    // 2. High risk vs losses
    val highRisk = withResult.filter { (it.riskPercentage ?: 0.0) > defaultRiskLimitPct }
    if (highRisk.size >= 2) {
      val lossRate = (highRisk.count { (it.netResult ?: 0.0) < 0.0 }.toDouble() / highRisk.size) * 100.0
      insights.add(
        BehavioralCorrelationInsight(
          title = "افزایش ریسک فراتر از سقف شخصی",
          summary =
            "در ${highRisk.size} معامله با ریسک بالاتر از ${defaultRiskLimitPct}٪، نرخ زیان برابر با ${String.format("%.0f", lossRate)}٪ بوده است.",
          sampleSize = highRisk.size,
        )
      )
    }

    // 3. Consecutive loss -> next trade size change
    var postLossIncreases = 0
    var postLossOpportunities = 0
    for (i in 0 until finalized.size - 1) {
      val currNet = finalized[i].netResult ?: continue
      if (currNet < 0.0) {
        val r1 = finalized[i].riskPercentage
        val r2 = finalized[i + 1].riskPercentage
        if (r1 != null && r2 != null) {
          postLossOpportunities++
          if (r2 > r1 * 1.15) postLossIncreases++
        }
      }
    }
    if (postLossOpportunities >= 2) {
      insights.add(
        BehavioralCorrelationInsight(
          title = "تغییر ریسک پس از معاملات زیان‌ده",
          summary =
            "از $postLossOpportunities معامله پس از ضرر، در $postLossIncreases مورد ریسک بیش از ۱۵٪ افزایش یافته است.",
          sampleSize = postLossOpportunities,
        )
      )
    }

    // 4. Calm vs distressed emotional states
    val calmStates = setOf("آرام و متمرکز", "خنثی", "منضبط")
    val calmTrades = withResult.filter { it.emotionalState in calmStates }
    val nonCalmTrades = withResult.filter { it.emotionalState !in calmStates }
    if (calmTrades.isNotEmpty() && nonCalmTrades.isNotEmpty()) {
      val calmWinRate = (calmTrades.count { (it.netResult ?: 0.0) > 0.0 }.toDouble() / calmTrades.size) * 100.0
      val nonCalmWinRate = (nonCalmTrades.count { (it.netResult ?: 0.0) > 0.0 }.toDouble() / nonCalmTrades.size) * 100.0
      insights.add(
        BehavioralCorrelationInsight(
          title = "وضعیت هیجانی و نرخ موفقیت",
          summary =
            "نرخ موفقیت در حالت آرام/منضبط (${calmTrades.size} معامله): ${String.format("%.0f", calmWinRate)}٪ در برابر سایر حالات (${nonCalmTrades.size} معامله): ${String.format("%.0f", nonCalmWinRate)}٪.",
          sampleSize = withResult.size,
        )
      )
    }

    return insights
  }

  fun simulateRespectStopLoss(trades: List<TradeEntity>): WhatIfReport {
    val withResult = trades.filter { !it.isDraft && it.netResult != null }
    var actual = 0.0
    var simulated = 0.0
    var affected = 0

    for (t in withResult) {
      val net = t.netResult ?: continue
      actual += net
      val entry = t.entryPrice
      val stop = t.stopLoss
      val size = t.positionSize
      if (net < 0.0 && entry != null && stop != null && size != null && size > 0.0) {
        val plannedMaxLoss = abs(entry - stop) * size + t.fees
        if (abs(net) > plannedMaxLoss * 1.05 && plannedMaxLoss > 0.0) {
          simulated -= plannedMaxLoss
          affected++
        } else {
          simulated += net
        }
      } else {
        simulated += net
      }
    }

    return WhatIfReport(
      actualNetPnl = actual,
      hypotheticalNetPnl = simulated,
      difference = simulated - actual,
      affectedTradesCount = affected,
      scenarioTitle = "اگر به حد ضرر اولیه پایبند می‌ماندم",
      explanation =
        "در این شبیه‌سازی فرضی، زیان معاملاتی که بیش از حد ضرر ثبت‌شده اولیه بسته شده‌اند به زیان برنامه‌ریزی‌شده اولیه محدود می‌شوند ($affected معامله متأثر).",
    )
  }

  fun simulateCapRiskToLimit(trades: List<TradeEntity>, targetRiskPct: Double): WhatIfReport {
    val withResult = trades.filter { !it.isDraft && it.netResult != null }
    var actual = 0.0
    var simulated = 0.0
    var affected = 0

    for (t in withResult) {
      val net = t.netResult ?: continue
      actual += net
      val risk = t.riskPercentage
      if (risk != null && risk > targetRiskPct && risk > 0.0) {
        val scale = targetRiskPct / risk
        simulated += net * scale
        affected++
      } else {
        simulated += net
      }
    }

    return WhatIfReport(
      actualNetPnl = actual,
      hypotheticalNetPnl = simulated,
      difference = simulated - actual,
      affectedTradesCount = affected,
      scenarioTitle = "اگر حجم/ریسک را به سقف ${targetRiskPct}٪ محدود می‌کردم",
      explanation =
        "نتیجه معاملاتی که درصد ریسک آن‌ها از ${targetRiskPct}٪ بیشتر بوده به‌صورت خطی متناسب با سقف ریسک مقیاس‌بندی شده‌اند ($affected معامله متأثر).",
    )
  }

  fun simulateRespectDailyMaxTrades(trades: List<TradeEntity>, maxDailyTrades: Int): WhatIfReport {
    val withResult = trades.filter { !it.isDraft && it.netResult != null }.sortedBy { it.entryDate }
    val dayCounts = mutableMapOf<String, Int>()
    val cal = java.util.Calendar.getInstance()
    var actual = 0.0
    var simulated = 0.0
    var skipped = 0

    for (t in withResult) {
      val net = t.netResult ?: continue
      actual += net
      cal.timeInMillis = t.entryDate
      val key = "${cal.get(java.util.Calendar.YEAR)}-${cal.get(java.util.Calendar.DAY_OF_YEAR)}"
      val currentCount = (dayCounts[key] ?: 0) + 1
      dayCounts[key] = currentCount
      if (currentCount <= maxDailyTrades) {
        simulated += net
      } else {
        skipped++
      }
    }

    return WhatIfReport(
      actualNetPnl = actual,
      hypotheticalNetPnl = simulated,
      difference = simulated - actual,
      affectedTradesCount = skipped,
      scenarioTitle = "اگر به سقف $maxDailyTrades معامله روزانه پایبند می‌ماندم",
      explanation =
        "معاملات مازاد بر سقف روزانه ($skipped معامله) از محاسبه فرضی حذف شده‌اند.",
    )
  }
}
