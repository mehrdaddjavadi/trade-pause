package com.example.core.di

import android.app.Application
import android.content.Context
import com.example.core.content.ContentRepository
import com.example.core.database.TradePauseDatabase
import com.example.core.datastore.UserPreferencesRepository
import com.example.data.repository.TradePauseRepository
import com.example.domain.engines.AdaptiveQuestionnaireEngine
import com.example.domain.engines.AnalyticsEngine
import com.example.domain.engines.BackupManager
import com.example.domain.engines.RiskCalculatorEngine
import com.example.domain.engines.RuleEvaluationEngine
import com.example.domain.engines.ScoringEngine
import com.example.domain.engines.TiltDetectorEngine

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val contentRepository = ContentRepository(appContext)
  val database = TradePauseDatabase.getInstance(appContext)
  val prefsRepository = UserPreferencesRepository(appContext)
  val backupManager = BackupManager(appContext)

  val repository =
    TradePauseRepository(
      context = appContext,
      db = database,
      prefsRepo = prefsRepository,
      contentRepo = contentRepository,
      backupManager = backupManager,
    )

  val scoringEngine = ScoringEngine(contentRepository)
  val adaptiveQuestionnaireEngine = AdaptiveQuestionnaireEngine(contentRepository)
  val riskCalculatorEngine = RiskCalculatorEngine()
  val ruleEvaluationEngine = RuleEvaluationEngine()
  val tiltDetectorEngine = TiltDetectorEngine()
  val analyticsEngine = AnalyticsEngine()
}

class TradePauseApplication : Application() {
  val container: AppContainer by lazy { AppContainer(this) }

  override fun onCreate() {
    super.onCreate()
    // Pre-warm JSON content pack on background-friendly lazy init when accessed
  }
}
