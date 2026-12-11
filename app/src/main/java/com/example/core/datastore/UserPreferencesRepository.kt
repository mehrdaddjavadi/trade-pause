package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.designsystem.TradePauseThemeMode
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tradePauseDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "tradepause_prefs")

data class AppPreferencesState(
  val onboardingCompleted: Boolean = false,
  val onboardingCompletedAt: Long? = null,
  val onboardingVersion: Int = 1,
  val themeMode: TradePauseThemeMode = TradePauseThemeMode.DARK,
  val numeralStyle: NumeralStyle = NumeralStyle.PERSIAN,
  val calendarPreference: CalendarPreference = CalendarPreference.SHAMSI,
  val baseCurrency: String = "USDT",
  val defaultBalance: Double? = null,
  val defaultRiskPercent: Double = 1.0,
  val dailyMaxLossPercent: Double = 3.0,
  val maxDailyTrades: Int = 3,
  val defaultCooldownMinutes: Int = 30,
  val maxConsecutiveLossesAlert: Int = 2,
  val preferredMarket: String = "رمزارز",
  val experienceLevel: String = "متوسط",
  val tradingStyle: String = "معامله روزانه (Day Trading)",
  val dailyReflectionReminder: Boolean = false,
  val weeklyReviewReminder: Boolean = false,
  val learningReminder: Boolean = false,
  val disciplineReminder: Boolean = false,
  val lastViewedConceptId: String? = null,
  val lastViewedScenarioId: String? = null,
  val supportEmail: String = "",
  val activeDecisionLabSessionJson: String? = null,
)

class UserPreferencesRepository(private val context: Context) {

  private object Keys {
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val ONBOARDING_COMPLETED_AT = longPreferencesKey("onboarding_completed_at")
    val ONBOARDING_VERSION = intPreferencesKey("onboarding_version")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val NUMERAL_STYLE = stringPreferencesKey("numeral_style")
    val CALENDAR_PREF = stringPreferencesKey("calendar_pref")
    val BASE_CURRENCY = stringPreferencesKey("base_currency")
    val DEFAULT_BALANCE = doublePreferencesKey("default_balance")
    val HAS_DEFAULT_BALANCE = booleanPreferencesKey("has_default_balance")
    val DEFAULT_RISK_PERCENT = doublePreferencesKey("default_risk_percent")
    val DAILY_MAX_LOSS_PERCENT = doublePreferencesKey("daily_max_loss_percent")
    val MAX_DAILY_TRADES = intPreferencesKey("max_daily_trades")
    val DEFAULT_COOLDOWN_MINUTES = intPreferencesKey("default_cooldown_minutes")
    val MAX_CONSECUTIVE_LOSSES = intPreferencesKey("max_consecutive_losses_alert")
    val PREFERRED_MARKET = stringPreferencesKey("preferred_market")
    val EXPERIENCE_LEVEL = stringPreferencesKey("experience_level")
    val TRADING_STYLE = stringPreferencesKey("trading_style")
    val REMINDER_DAILY_REFLECTION = booleanPreferencesKey("reminder_daily_reflection")
    val REMINDER_WEEKLY_REVIEW = booleanPreferencesKey("reminder_weekly_review")
    val REMINDER_LEARNING = booleanPreferencesKey("reminder_learning")
    val REMINDER_DISCIPLINE = booleanPreferencesKey("reminder_discipline")
    val LAST_VIEWED_CONCEPT = stringPreferencesKey("last_viewed_concept")
    val LAST_VIEWED_SCENARIO = stringPreferencesKey("last_viewed_scenario")
    val SUPPORT_EMAIL = stringPreferencesKey("support_email")
    val ACTIVE_DECISION_LAB_SESSION = stringPreferencesKey("active_decision_lab_session")
  }

  val preferencesFlow: Flow<AppPreferencesState> =
    context.tradePauseDataStore.data.map { prefs ->
      AppPreferencesState(
        onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        onboardingCompletedAt = prefs[Keys.ONBOARDING_COMPLETED_AT],
        onboardingVersion = prefs[Keys.ONBOARDING_VERSION] ?: 1,
        themeMode =
          runCatching { TradePauseThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "DARK") }
            .getOrDefault(TradePauseThemeMode.DARK),
        numeralStyle =
          runCatching { NumeralStyle.valueOf(prefs[Keys.NUMERAL_STYLE] ?: "PERSIAN") }
            .getOrDefault(NumeralStyle.PERSIAN),
        calendarPreference =
          runCatching { CalendarPreference.valueOf(prefs[Keys.CALENDAR_PREF] ?: "SHAMSI") }
            .getOrDefault(CalendarPreference.SHAMSI),
        baseCurrency = prefs[Keys.BASE_CURRENCY] ?: "USDT",
        defaultBalance =
          if (prefs[Keys.HAS_DEFAULT_BALANCE] == true) prefs[Keys.DEFAULT_BALANCE] else null,
        defaultRiskPercent = prefs[Keys.DEFAULT_RISK_PERCENT] ?: 1.0,
        dailyMaxLossPercent = prefs[Keys.DAILY_MAX_LOSS_PERCENT] ?: 3.0,
        maxDailyTrades = prefs[Keys.MAX_DAILY_TRADES] ?: 3,
        defaultCooldownMinutes = prefs[Keys.DEFAULT_COOLDOWN_MINUTES] ?: 30,
        maxConsecutiveLossesAlert = prefs[Keys.MAX_CONSECUTIVE_LOSSES] ?: 2,
        preferredMarket = prefs[Keys.PREFERRED_MARKET] ?: "رمزارز",
        experienceLevel = prefs[Keys.EXPERIENCE_LEVEL] ?: "متوسط",
        tradingStyle = prefs[Keys.TRADING_STYLE] ?: "معامله روزانه (Day Trading)",
        dailyReflectionReminder = prefs[Keys.REMINDER_DAILY_REFLECTION] ?: false,
        weeklyReviewReminder = prefs[Keys.REMINDER_WEEKLY_REVIEW] ?: false,
        learningReminder = prefs[Keys.REMINDER_LEARNING] ?: false,
        disciplineReminder = prefs[Keys.REMINDER_DISCIPLINE] ?: false,
        lastViewedConceptId = prefs[Keys.LAST_VIEWED_CONCEPT],
        lastViewedScenarioId = prefs[Keys.LAST_VIEWED_SCENARIO],
        supportEmail = prefs[Keys.SUPPORT_EMAIL] ?: "",
        activeDecisionLabSessionJson = prefs[Keys.ACTIVE_DECISION_LAB_SESSION],
      )
    }

  suspend fun getCurrent(): AppPreferencesState = preferencesFlow.first()

  suspend fun completeOnboarding(
    market: String,
    experience: String,
    style: String,
    baseCurrency: String,
    defaultBalance: Double?,
    defaultRiskPercent: Double,
    dailyMaxLossPercent: Double,
    maxDailyTrades: Int,
    dailyReflectionReminder: Boolean,
    weeklyReviewReminder: Boolean,
    learningReminder: Boolean,
    disciplineReminder: Boolean,
  ) {
    context.tradePauseDataStore.edit { prefs ->
      prefs[Keys.ONBOARDING_COMPLETED] = true
      prefs[Keys.ONBOARDING_COMPLETED_AT] = System.currentTimeMillis()
      prefs[Keys.ONBOARDING_VERSION] = 1
      prefs[Keys.PREFERRED_MARKET] = market
      prefs[Keys.EXPERIENCE_LEVEL] = experience
      prefs[Keys.TRADING_STYLE] = style
      prefs[Keys.BASE_CURRENCY] = baseCurrency
      if (defaultBalance != null && defaultBalance > 0.0) {
        prefs[Keys.HAS_DEFAULT_BALANCE] = true
        prefs[Keys.DEFAULT_BALANCE] = defaultBalance
      } else {
        prefs[Keys.HAS_DEFAULT_BALANCE] = false
        prefs.remove(Keys.DEFAULT_BALANCE)
      }
      prefs[Keys.DEFAULT_RISK_PERCENT] = defaultRiskPercent
      prefs[Keys.DAILY_MAX_LOSS_PERCENT] = dailyMaxLossPercent
      prefs[Keys.MAX_DAILY_TRADES] = maxDailyTrades
      prefs[Keys.REMINDER_DAILY_REFLECTION] = dailyReflectionReminder
      prefs[Keys.REMINDER_WEEKLY_REVIEW] = weeklyReviewReminder
      prefs[Keys.REMINDER_LEARNING] = learningReminder
      prefs[Keys.REMINDER_DISCIPLINE] = disciplineReminder
    }
  }

  suspend fun updateAppearance(mode: TradePauseThemeMode) {
    context.tradePauseDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun updateRegionalSettings(
    numeralStyle: NumeralStyle,
    calendarPreference: CalendarPreference,
    baseCurrency: String,
  ) {
    context.tradePauseDataStore.edit {
      it[Keys.NUMERAL_STYLE] = numeralStyle.name
      it[Keys.CALENDAR_PREF] = calendarPreference.name
      it[Keys.BASE_CURRENCY] = baseCurrency
    }
  }

  suspend fun updateTradingConfig(
    baseCurrency: String,
    defaultBalance: Double?,
    defaultRiskPercent: Double,
    dailyMaxLossPercent: Double,
    maxDailyTrades: Int,
    defaultCooldownMinutes: Int,
    maxConsecutiveLossesAlert: Int,
    preferredMarket: String,
    experienceLevel: String,
    tradingStyle: String,
  ) {
    context.tradePauseDataStore.edit { prefs ->
      prefs[Keys.BASE_CURRENCY] = baseCurrency
      if (defaultBalance != null && defaultBalance > 0.0) {
        prefs[Keys.HAS_DEFAULT_BALANCE] = true
        prefs[Keys.DEFAULT_BALANCE] = defaultBalance
      } else {
        prefs[Keys.HAS_DEFAULT_BALANCE] = false
        prefs.remove(Keys.DEFAULT_BALANCE)
      }
      prefs[Keys.DEFAULT_RISK_PERCENT] = defaultRiskPercent
      prefs[Keys.DAILY_MAX_LOSS_PERCENT] = dailyMaxLossPercent
      prefs[Keys.MAX_DAILY_TRADES] = maxDailyTrades
      prefs[Keys.DEFAULT_COOLDOWN_MINUTES] = defaultCooldownMinutes
      prefs[Keys.MAX_CONSECUTIVE_LOSSES] = maxConsecutiveLossesAlert
      prefs[Keys.PREFERRED_MARKET] = preferredMarket
      prefs[Keys.EXPERIENCE_LEVEL] = experienceLevel
      prefs[Keys.TRADING_STYLE] = tradingStyle
    }
  }

  suspend fun updateNotificationPreferences(
    dailyReflection: Boolean,
    weeklyReview: Boolean,
    learning: Boolean,
    discipline: Boolean,
  ) {
    context.tradePauseDataStore.edit { prefs ->
      prefs[Keys.REMINDER_DAILY_REFLECTION] = dailyReflection
      prefs[Keys.REMINDER_WEEKLY_REVIEW] = weeklyReview
      prefs[Keys.REMINDER_LEARNING] = learning
      prefs[Keys.REMINDER_DISCIPLINE] = discipline
    }
  }

  suspend fun setLastViewedConcept(conceptId: String) {
    context.tradePauseDataStore.edit { it[Keys.LAST_VIEWED_CONCEPT] = conceptId }
  }

  suspend fun setLastViewedScenario(scenarioId: String) {
    context.tradePauseDataStore.edit { it[Keys.LAST_VIEWED_SCENARIO] = scenarioId }
  }

  suspend fun setActiveDecisionLabSessionJson(sessionJson: String?) {
    context.tradePauseDataStore.edit { prefs ->
      if (sessionJson.isNullOrBlank()) {
        prefs.remove(Keys.ACTIVE_DECISION_LAB_SESSION)
      } else {
        prefs[Keys.ACTIVE_DECISION_LAB_SESSION] = sessionJson
      }
    }
  }

  suspend fun restoreFromState(state: AppPreferencesState) {
    context.tradePauseDataStore.edit { prefs ->
      prefs[Keys.ONBOARDING_COMPLETED] = state.onboardingCompleted
      state.onboardingCompletedAt?.let { prefs[Keys.ONBOARDING_COMPLETED_AT] = it }
      prefs[Keys.ONBOARDING_VERSION] = state.onboardingVersion
      prefs[Keys.THEME_MODE] = state.themeMode.name
      prefs[Keys.NUMERAL_STYLE] = state.numeralStyle.name
      prefs[Keys.CALENDAR_PREF] = state.calendarPreference.name
      prefs[Keys.BASE_CURRENCY] = state.baseCurrency
      if (state.defaultBalance != null && state.defaultBalance > 0.0) {
        prefs[Keys.HAS_DEFAULT_BALANCE] = true
        prefs[Keys.DEFAULT_BALANCE] = state.defaultBalance
      } else {
        prefs[Keys.HAS_DEFAULT_BALANCE] = false
        prefs.remove(Keys.DEFAULT_BALANCE)
      }
      prefs[Keys.DEFAULT_RISK_PERCENT] = state.defaultRiskPercent
      prefs[Keys.DAILY_MAX_LOSS_PERCENT] = state.dailyMaxLossPercent
      prefs[Keys.MAX_DAILY_TRADES] = state.maxDailyTrades
      prefs[Keys.DEFAULT_COOLDOWN_MINUTES] = state.defaultCooldownMinutes
      prefs[Keys.MAX_CONSECUTIVE_LOSSES] = state.maxConsecutiveLossesAlert
      prefs[Keys.PREFERRED_MARKET] = state.preferredMarket
      prefs[Keys.EXPERIENCE_LEVEL] = state.experienceLevel
      prefs[Keys.TRADING_STYLE] = state.tradingStyle
      prefs[Keys.REMINDER_DAILY_REFLECTION] = state.dailyReflectionReminder
      prefs[Keys.REMINDER_WEEKLY_REVIEW] = state.weeklyReviewReminder
      prefs[Keys.REMINDER_LEARNING] = state.learningReminder
      prefs[Keys.REMINDER_DISCIPLINE] = state.disciplineReminder
      state.lastViewedConceptId?.let { prefs[Keys.LAST_VIEWED_CONCEPT] = it }
      state.lastViewedScenarioId?.let { prefs[Keys.LAST_VIEWED_SCENARIO] = it }
      prefs[Keys.SUPPORT_EMAIL] = state.supportEmail
    }
  }

  suspend fun clearAll() {
    context.tradePauseDataStore.edit { it.clear() }
  }
}
