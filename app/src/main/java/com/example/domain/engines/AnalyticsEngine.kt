package com.example.domain.engines

import com.example.core.localization.PersianUtils
import com.example.data.entities.DailyEquitySnapshotEntity
import com.example.data.entities.TradeEntity
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max

enum class AnalyticsPeriod(val labelFa: String) {
  ALL("کل دوره"),
  DAILY("امروز"),
  WEEKLY("۷ روز اخیر"),
  MONTHLY("۳۰ روز اخیر"),
  CUSTOM("بازه دلخواه"),
}

enum class DrawdownDataStatus(val labelFa: String) {
  COMPLETE_EQUITY_CURVE("منحنی کامل سرمایه بازسازی شد"),
  INCOMPLETE_EQUITY_DATA("اطلاعات سرمایه اولیه یا مانده میانی ناقص است"),
  INSUFFICIENT_TRADES("معامله بسته‌شده با نتیجه معتبر برای محاسبه افت وجود ندارد"),
  INCONSISTENT_EQUITY_OR_CURRENCY("ناسازگاری در ارز پایه یا تداوم مانده حساب"),
  NO_DATA("داده‌ای برای محاسبه افت وجود ندارد"),
}

enum class DrawdownMethod(val labelFa: String) {
  RECONSTRUCTED_EQUITY_CURVE("بازسازی پیوسته منحنی سرمایه حساب"),
  CUMULATIVE_PNL_FALLBACK("افت تجمعی سود و زیان تحقق‌یافته (بدون درصد سرمایه)"),
  UNAVAILABLE("غیرقابل محاسبه"),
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
  val maxDrawdownAmount: Double?,
  val maxDrawdownPercent: Double?,
  val cumulativePnlDrawdownAmount: Double?,
  val drawdownDataStatus: DrawdownDataStatus,
  val drawdownMethod: DrawdownMethod,
  val drawdownCurrency: String? = null,
  val drawdownStatusMessage: String = "",
  val initialEquityUsed: Double? = null,
  val equityCurvePoints: List<Double> = emptyList(),
  @Deprecated("Use maxDrawdownPercent instead; never holds currency amounts.")
  val maxObservedDrawdown: Double? = maxDrawdownPercent,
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
          return trades.filter { (it.exitDate ?: it.entryDate) in start..end }
        }
      }
    return trades.filter { (it.exitDate ?: it.entryDate) >= cutoff }
  }

  fun computeReport(
    trades: List<TradeEntity>,
    periodLabel: String,
    defaultRiskLimitPct: Double,
    initialEquity: Double? = null,
    dailySnapshots: List<DailyEquitySnapshotEntity> = emptyList(),
    expectedBaseCurrency: String? = null,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): TradeAnalyticsReport {
    val drafts = trades.count { it.isDraft }
    val finalized =
      trades
        .filter { !it.isDraft }
        .sortedWith(
          compareBy<TradeEntity>(
            { it.exitDate ?: it.entryDate },
            { it.entryDate },
            { it.createdAt },
            { it.id },
          )
        )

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
        maxDrawdownAmount = null,
        maxDrawdownPercent = null,
        cumulativePnlDrawdownAmount = null,
        drawdownDataStatus = DrawdownDataStatus.NO_DATA,
        drawdownMethod = DrawdownMethod.UNAVAILABLE,
        drawdownCurrency = expectedBaseCurrency?.trim()?.takeIf { it.isNotEmpty() },
        drawdownStatusMessage = "در این بازه معامله نهایی‌شده‌ای ثبت نشده است.",
        initialEquityUsed = null,
        equityCurvePoints = emptyList(),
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

    val closedTrades = finalized.filter { isClosedTrade(it) }
    val withValidResult = closedTrades.filter { it.netResult != null && it.netResult.isFinite() }
    val wins = withValidResult.filter { (it.netResult ?: 0.0) > 0.0 }
    val losses = withValidResult.filter { (it.netResult ?: 0.0) < 0.0 }
    val winRate =
      if (withValidResult.isNotEmpty()) (wins.size.toDouble() / withValidResult.size) * 100.0 else null

    val avgWin = if (wins.isNotEmpty()) wins.mapNotNull { it.netResult }.average() else null
    val avgLoss = if (losses.isNotEmpty()) losses.mapNotNull { it.netResult }.average() else null

    val risks = finalized.mapNotNull { it.riskPercentage?.takeIf { r -> r.isFinite() && r > 0.0 } }
    val avgRisk = if (risks.isNotEmpty()) risks.average() else null

    val grossWins = wins.sumOf { it.netResult ?: 0.0 }
    val grossLossesAbs = abs(losses.sumOf { it.netResult ?: 0.0 })
    val profitFactor =
      if (wins.isNotEmpty() && grossLossesAbs > 1e-9) grossWins / grossLossesAbs else null

    // Streaks & Cumulative P&L series (finite realized netResult only)
    var curWins = 0
    var maxWins = 0
    var curLosses = 0
    var maxLosses = 0
    var runningPnl = 0.0
    val series = mutableListOf<Double>()

    for (t in withValidResult) {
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

    val drawdownOutcome =
      evaluateDrawdownAndEquity(
        closedTrades = closedTrades,
        initialEquity = initialEquity,
        dailySnapshots = dailySnapshots,
        expectedBaseCurrency = expectedBaseCurrency,
        timeZone = timeZone,
      )

    val ruleAdherence = (finalized.count { it.ruleAdherence }.toDouble() / finalized.size) * 100.0

    val emotionalBars =
      withValidResult
        .groupBy { it.emotionalState.ifBlank { "ثبت‌نشده" } }
        .map { (emotion, group) ->
          emotion to group.mapNotNull { it.netResult }.average()
        }
        .sortedByDescending { it.second }

    val correlations = buildCorrelations(finalized, withValidResult, defaultRiskLimitPct)

    return TradeAnalyticsReport(
      totalTrades = finalized.size,
      draftCount = drafts,
      closedWithResultCount = withValidResult.size,
      winningTrades = wins.size,
      losingTrades = losses.size,
      winRatePercent = winRate,
      averageProfit = avgWin,
      averageLoss = avgLoss,
      averageRiskPercent = avgRisk,
      profitFactor = profitFactor,
      maxDrawdownAmount = drawdownOutcome.maxDrawdownAmount,
      maxDrawdownPercent = drawdownOutcome.maxDrawdownPercent,
      cumulativePnlDrawdownAmount = drawdownOutcome.cumulativePnlDrawdownAmount,
      drawdownDataStatus = drawdownOutcome.status,
      drawdownMethod = drawdownOutcome.method,
      drawdownCurrency = drawdownOutcome.currency,
      drawdownStatusMessage = drawdownOutcome.statusMessage,
      initialEquityUsed = drawdownOutcome.initialEquityUsed,
      equityCurvePoints = drawdownOutcome.equityCurvePoints,
      maxConsecutiveWins = maxWins,
      maxConsecutiveLosses = maxLosses,
      ruleAdherencePercent = ruleAdherence,
      totalNetPnl = runningPnl,
      cumulativePnlSeries = series,
      emotionalPerformanceBars = emotionalBars,
      correlations = correlations,
      periodDescription = periodLabel,
      insufficientDataMessage =
        if (withValidResult.size < 3) {
          "برای تحلیل‌های همبستگی دقیق‌تر حداقل ۳ معامله با نتیجه ثبت‌شده نیاز است (تعداد فعلی: ${withValidResult.size})."
        } else {
          null
        },
    )
  }

  private fun isClosedTrade(trade: TradeEntity): Boolean {
    return trade.netResult != null ||
      trade.exitDate != null ||
      trade.balanceAfter != null ||
      trade.exitPrice != null
  }

  private data class DrawdownEvaluationOutcome(
    val maxDrawdownAmount: Double?,
    val maxDrawdownPercent: Double?,
    val cumulativePnlDrawdownAmount: Double?,
    val status: DrawdownDataStatus,
    val method: DrawdownMethod,
    val currency: String?,
    val statusMessage: String,
    val initialEquityUsed: Double?,
    val equityCurvePoints: List<Double>,
  )

  private fun evaluateDrawdownAndEquity(
    closedTrades: List<TradeEntity>,
    initialEquity: Double?,
    dailySnapshots: List<DailyEquitySnapshotEntity>,
    expectedBaseCurrency: String?,
    timeZone: TimeZone,
  ): DrawdownEvaluationOutcome {
    val normalizedExpectedCurrency = expectedBaseCurrency?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

    if (closedTrades.isEmpty()) {
      return DrawdownEvaluationOutcome(
        maxDrawdownAmount = null,
        maxDrawdownPercent = null,
        cumulativePnlDrawdownAmount = null,
        status = DrawdownDataStatus.INSUFFICIENT_TRADES,
        method = DrawdownMethod.UNAVAILABLE,
        currency = normalizedExpectedCurrency,
        statusMessage = "هنوز معامله بسته‌شده‌ای با نتیجه نهایی ثبت نشده است؛ فقط معاملات باز وجود دارند.",
        initialEquityUsed = null,
        equityCurvePoints = emptyList(),
      )
    }

    // 1. Validate currency homogeneity across all closed trades
    val distinctCurrencies =
      closedTrades
        .mapNotNull { it.baseCurrency.trim().uppercase().takeIf { c -> c.isNotEmpty() } }
        .distinct()
    val hasCurrencyConflict =
      distinctCurrencies.size > 1 ||
        (normalizedExpectedCurrency != null && distinctCurrencies.any { it != normalizedExpectedCurrency })
    if (hasCurrencyConflict) {
      val foundList = (distinctCurrencies + listOfNotNull(normalizedExpectedCurrency)).distinct().joinToString(" / ")
      return DrawdownEvaluationOutcome(
        maxDrawdownAmount = null,
        maxDrawdownPercent = null,
        cumulativePnlDrawdownAmount = null,
        status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
        method = DrawdownMethod.UNAVAILABLE,
        currency = null,
        statusMessage =
          "ارز پایه معاملات در این بازه یکسان نیست ($foundList). برای جلوگیری از جمع یا درصد گمراه‌کننده، افت سرمایه و افت تجمعی سود و زیان محاسبه نشد.",
        initialEquityUsed = null,
        equityCurvePoints = emptyList(),
      )
    }
    var resolvedCurrency = distinctCurrencies.firstOrNull() ?: normalizedExpectedCurrency

    // 2. Validate chronological timestamp sanity (exitDate must not precede entryDate)
    val invalidTimestampTrades = closedTrades.filter { it.exitDate != null && it.exitDate < it.entryDate }
    if (invalidTimestampTrades.isNotEmpty()) {
      return DrawdownEvaluationOutcome(
        maxDrawdownAmount = null,
        maxDrawdownPercent = null,
        cumulativePnlDrawdownAmount = null,
        status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
        method = DrawdownMethod.UNAVAILABLE,
        currency = resolvedCurrency,
        statusMessage =
          "در ${invalidTimestampTrades.size} معامله، زمان بسته شدن پیش از زمان ورود ثبت شده است؛ توالی زمانی منحنی سرمایه و سود/زیان قابل اتکا نیست.",
        initialEquityUsed = null,
        equityCurvePoints = emptyList(),
      )
    }

    // 3. Validate realized netResult completeness (never silently drop closed trades with missing/non-finite netResult)
    val invalidOrMissingNetCount = closedTrades.count { it.netResult == null || !it.netResult.isFinite() }
    if (invalidOrMissingNetCount > 0) {
      return DrawdownEvaluationOutcome(
        maxDrawdownAmount = null,
        maxDrawdownPercent = null,
        cumulativePnlDrawdownAmount = null,
        status = DrawdownDataStatus.INCOMPLETE_EQUITY_DATA,
        method = DrawdownMethod.UNAVAILABLE,
        currency = resolvedCurrency,
        statusMessage =
          "$invalidOrMissingNetCount معامله بسته‌شده فاقد سود/زیان خالص معتبر است؛ بدون حذف رکوردهای ناقص، افت سرمایه و افت تجمعی قابل محاسبه نیست.",
        initialEquityUsed = null,
        equityCurvePoints = emptyList(),
      )
    }

    // All closed trades have valid finite netResult and consistent currency -> cumulative P&L decline is valid.
    val cumulativePnlDrawdown = computeCumulativePnlDrawdown(closedTrades)

    // 4. Identify and validate initial equity before the first closed trade
    val firstTrade = closedTrades.first()
    val firstBalanceBefore = firstTrade.balanceBefore
    val firstTradeDateKey = PersianUtils.formatLocalDateKey(firstTrade.exitDate ?: firstTrade.entryDate, timeZone)
    val matchingSnapshot =
      dailySnapshots
        .firstOrNull { it.tradingDate == firstTradeDateKey && it.isConfirmed }

    if (initialEquity != null && (!initialEquity.isFinite() || initialEquity <= 0.0)) {
      return DrawdownEvaluationOutcome(
        maxDrawdownAmount = null,
        maxDrawdownPercent = null,
        cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
        status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
        method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
        currency = resolvedCurrency,
        statusMessage =
          "مقدار سرمایه اولیه نامعتبر یا غیرمثبت است؛ درصد افت سرمایه محاسبه نشد و فقط افت تجمعی سود و زیان نمایش داده می‌شود.",
        initialEquityUsed = null,
        equityCurvePoints = emptyList(),
      )
    }

    if (firstBalanceBefore != null && (!firstBalanceBefore.isFinite() || firstBalanceBefore <= 0.0)) {
      return DrawdownEvaluationOutcome(
        maxDrawdownAmount = null,
        maxDrawdownPercent = null,
        cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
        status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
        method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
        currency = resolvedCurrency,
        statusMessage =
          "موجودی قبل از اولین معامله نامعتبر یا غیرمثبت است؛ درصد افت سرمایه محاسبه نشد و فقط افت تجمعی سود و زیان نمایش داده می‌شود.",
        initialEquityUsed = null,
        equityCurvePoints = emptyList(),
      )
    }

    val snapshotEquity: Double? =
      if (initialEquity == null && firstTrade.balanceBefore == null && matchingSnapshot != null) {
        val snapCurrency = matchingSnapshot.baseCurrency.trim().uppercase().takeIf { it.isNotEmpty() }
        if (snapCurrency != null && resolvedCurrency != null && snapCurrency != resolvedCurrency) {
          return DrawdownEvaluationOutcome(
            maxDrawdownAmount = null,
            maxDrawdownPercent = null,
            cumulativePnlDrawdownAmount = null,
            status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
            method = DrawdownMethod.UNAVAILABLE,
            currency = null,
            statusMessage =
              "ارز اسنپ‌شات سرمایه روزانه ($snapCurrency) با ارز معاملات ($resolvedCurrency) مغایرت دارد.",
            initialEquityUsed = null,
            equityCurvePoints = emptyList(),
          )
        }
        if (resolvedCurrency == null && snapCurrency != null) {
          resolvedCurrency = snapCurrency
        }
        matchingSnapshot.startingEquity.takeIf { it.isFinite() && it > 0.0 }
      } else {
        null
      }

    val resolvedInitialEquity: Double =
      (initialEquity ?: firstTrade.balanceBefore ?: snapshotEquity)
        ?: return DrawdownEvaluationOutcome(
          maxDrawdownAmount = null,
          maxDrawdownPercent = null,
          cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
          status = DrawdownDataStatus.INCOMPLETE_EQUITY_DATA,
          method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
          currency = resolvedCurrency,
          statusMessage =
            "سرمایه اولیه پیش از اولین معامله ثبت نشده است؛ برای جلوگیری از درصد افت ساختگی، درصد افت سرمایه محاسبه نشد و فقط افت تجمعی سود و زیان نمایش داده می‌شود.",
          initialEquityUsed = null,
          equityCurvePoints = emptyList(),
        )

    // 5. Reconstruct and validate the complete chronological equity curve
    val equityPoints = mutableListOf(resolvedInitialEquity)
    var currentEquity: Double = resolvedInitialEquity

    for ((index, trade) in closedTrades.withIndex()) {
      val net = trade.netResult!!
      val balBefore = trade.balanceBefore
      if (balBefore != null) {
        if (!balBefore.isFinite() || balBefore <= 0.0) {
          return DrawdownEvaluationOutcome(
            maxDrawdownAmount = null,
            maxDrawdownPercent = null,
            cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
            status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
            method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
            currency = resolvedCurrency,
            statusMessage =
              "در معامله «${trade.symbol}» مقدار موجودی قبل نامعتبر است؛ درصد افت سرمایه قابل محاسبه نیست.",
            initialEquityUsed = null,
            equityCurvePoints = emptyList(),
          )
        }
        val beforeTolerance = max(0.01, abs(currentEquity) * 1e-4)
        if (abs(balBefore - currentEquity) > beforeTolerance) {
          val reason =
            if (index == 0) "موجودی قبل از اولین معامله با سرمایه اولیه هم‌خوانی ندارد"
            else "بین معاملات گسستگی مانده حساب (واریز/برداشت یا پایه سرمایه متفاوت) وجود دارد"
          return DrawdownEvaluationOutcome(
            maxDrawdownAmount = null,
            maxDrawdownPercent = null,
            cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
            status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
            method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
            currency = resolvedCurrency,
            statusMessage =
              "$reason؛ درصد افت سرمایه واقعی محاسبه نشد و فقط افت تجمعی سود و زیان نمایش داده می‌شود.",
            initialEquityUsed = null,
            equityCurvePoints = emptyList(),
          )
        }
      }

      val balAfter = trade.balanceAfter
      if (balAfter == null) {
        return DrawdownEvaluationOutcome(
          maxDrawdownAmount = null,
          maxDrawdownPercent = null,
          cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
          status = DrawdownDataStatus.INCOMPLETE_EQUITY_DATA,
          method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
          currency = resolvedCurrency,
          statusMessage =
            "در معامله «${trade.symbol}» مانده حساب پس از معامله ثبت نشده است؛ بدون حذف رکوردهای ناقص، درصد افت سرمایه محاسبه نشد و فقط افت تجمعی سود و زیان گزارش می‌شود.",
          initialEquityUsed = null,
          equityCurvePoints = emptyList(),
        )
      }
      if (!balAfter.isFinite() || balAfter < 0.0) {
        return DrawdownEvaluationOutcome(
          maxDrawdownAmount = null,
          maxDrawdownPercent = null,
          cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
          status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
          method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
          currency = resolvedCurrency,
          statusMessage =
            "مقدار مانده حساب پس از معامله «${trade.symbol}» نامعتبر است؛ درصد افت سرمایه محاسبه نشد.",
          initialEquityUsed = null,
          equityCurvePoints = emptyList(),
        )
      }

      val expectedAfter = currentEquity + net
      val afterTolerance = max(0.01, max(abs(currentEquity), abs(balAfter)) * 1e-4)
      if (abs(expectedAfter - balAfter) > afterTolerance) {
        return DrawdownEvaluationOutcome(
          maxDrawdownAmount = null,
          maxDrawdownPercent = null,
          cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
          status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
          method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
          currency = resolvedCurrency,
          statusMessage =
            "مانده بعد از معامله «${trade.symbol}» با جمع موجودی قبلی و سود/زیان خالص هم‌خوانی ندارد؛ درصد افت سرمایه محاسبه نشد.",
          initialEquityUsed = null,
          equityCurvePoints = emptyList(),
        )
      }

      currentEquity = balAfter
      equityPoints.add(currentEquity)
    }

    // 6. Calculate PeakEquity, MaxDrawdownAmount, and MaxDrawdownPercent independently
    var peakEquity = equityPoints.first()
    var maxDdAmount = 0.0
    var maxDdPercent = 0.0

    for (equity in equityPoints) {
      if (!equity.isFinite()) {
        return DrawdownEvaluationOutcome(
          maxDrawdownAmount = null,
          maxDrawdownPercent = null,
          cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
          status = DrawdownDataStatus.INCONSISTENT_EQUITY_OR_CURRENCY,
          method = DrawdownMethod.CUMULATIVE_PNL_FALLBACK,
          currency = resolvedCurrency,
          statusMessage = "مقدار غیرمعتبر در منحنی سرمایه شناسایی شد.",
          initialEquityUsed = null,
          equityCurvePoints = emptyList(),
        )
      }
      if (equity > peakEquity) {
        peakEquity = equity
      }
      if (peakEquity > 0.0) {
        val ddAmount = (peakEquity - equity).coerceAtLeast(0.0)
        val ddPercent = (ddAmount / peakEquity) * 100.0
        if (ddAmount > maxDdAmount) maxDdAmount = ddAmount
        if (ddPercent > maxDdPercent) maxDdPercent = ddPercent
      }
    }

    return DrawdownEvaluationOutcome(
      maxDrawdownAmount = maxDdAmount,
      maxDrawdownPercent = maxDdPercent,
      cumulativePnlDrawdownAmount = cumulativePnlDrawdown,
      status = DrawdownDataStatus.COMPLETE_EQUITY_CURVE,
      method = DrawdownMethod.RECONSTRUCTED_EQUITY_CURVE,
      currency = resolvedCurrency,
      statusMessage =
        "منحنی پیوسته سرمایه بر اساس سرمایه اولیه و ترتیب زمانی ${closedTrades.size} معامله بسته‌شده بازسازی و راستی‌آزمایی شد.",
      initialEquityUsed = resolvedInitialEquity,
      equityCurvePoints = equityPoints,
    )
  }

  private fun computeCumulativePnlDrawdown(closedTrades: List<TradeEntity>): Double {
    var peak = 0.0
    var running = 0.0
    var maxDecline = 0.0
    for (t in closedTrades) {
      running += t.netResult ?: 0.0
      if (running > peak) peak = running
      val decline = (peak - running).coerceAtLeast(0.0)
      if (decline > maxDecline) maxDecline = decline
    }
    return maxDecline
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
    val withResult = trades.filter { !it.isDraft && it.netResult != null && it.netResult.isFinite() }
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
    val withResult = trades.filter { !it.isDraft && it.netResult != null && it.netResult.isFinite() }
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
    val withResult =
      trades
        .filter { !it.isDraft && it.netResult != null && it.netResult.isFinite() }
        .sortedBy { it.exitDate ?: it.entryDate }
    val dayCounts = mutableMapOf<String, Int>()
    val cal = java.util.Calendar.getInstance()
    var actual = 0.0
    var simulated = 0.0
    var skipped = 0

    for (t in withResult) {
      val net = t.netResult ?: continue
      actual += net
      cal.timeInMillis = t.exitDate ?: t.entryDate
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
