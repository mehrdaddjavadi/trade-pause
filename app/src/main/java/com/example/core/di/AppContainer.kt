package com.example.core.di

import android.app.Application
import android.content.Context
import com.example.core.content.ContentRepository
import com.example.core.database.TradePauseDatabase
import com.example.core.datastore.UserPreferencesRepository
import com.example.core.notifications.NotificationChannels
import com.example.core.notifications.ReminderScheduler
import com.example.data.repository.TradePauseRepository
import com.example.domain.engines.AdaptiveQuestionnaireEngine
import com.example.domain.engines.AnalyticsEngine
import com.example.domain.engines.BackupManager
import com.example.domain.engines.RiskCalculatorEngine
import com.example.domain.engines.RuleEvaluationEngine
import com.example.domain.engines.ScenarioSelectionEngine
import com.example.domain.engines.ScoringEngine
import com.example.domain.engines.TiltDetectorEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val contentRepository = ContentRepository(appContext)
  val database = TradePauseDatabase.getInstance(appContext)
  val prefsRepository = UserPreferencesRepository(appContext)
  val backupManager = BackupManager(appContext)
  val reminderScheduler = ReminderScheduler(appContext)

  val repository =
    TradePauseRepository(
      context = appContext,
      db = database,
      prefsRepo = prefsRepository,
      contentRepo = contentRepository,
      backupManager = backupManager,
      reminderScheduler = reminderScheduler,
    )

  val scoringEngine = ScoringEngine(contentRepository)
  val adaptiveQuestionnaireEngine = AdaptiveQuestionnaireEngine(contentRepository)
  val scenarioSelectionEngine = ScenarioSelectionEngine()
  val riskCalculatorEngine = RiskCalculatorEngine()
  val ruleEvaluationEngine = RuleEvaluationEngine()
  val tiltDetectorEngine = TiltDetectorEngine()
  val analyticsEngine = AnalyticsEngine()
}

class TradePauseApplication : Application() {
  val container: AppContainer by lazy { AppContainer(this) }
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  internal var initialSyncJob: kotlinx.coroutines.Job? = null
    private set

  override fun onCreate() {
    super.onCreate()
    NotificationChannels.ensureChannels(this)
    initialSyncJob =
      appScope.launch {
        runCatching {
          val prefs = container.prefsRepository.getCurrent()
          container.reminderScheduler.syncReminders(prefs)
        }
      }
  }
}
