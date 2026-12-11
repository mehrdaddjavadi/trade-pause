package com.example.core.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.BuildConfig
import com.example.core.di.AppContainer
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.CalendarPreference
import com.example.core.localization.NumeralStyle
import com.example.features.analytics.AnalyticsScreen
import com.example.features.backup.BackupScreen
import com.example.features.cooldown.CooldownScreen
import com.example.features.dashboard.DashboardScreen
import com.example.features.decisionlab.DecisionLabScreen
import com.example.features.journal.JournalScreen
import com.example.features.journal.TradeDetailScreen
import com.example.features.journal.TradeEditorScreen
import com.example.features.knowledge.CaseStudyDetailScreen
import com.example.features.knowledge.ChecklistDetailScreen
import com.example.features.knowledge.ConceptDetailScreen
import com.example.features.knowledge.DailyExerciseDetailScreen
import com.example.features.knowledge.GlossaryDetailScreen
import com.example.features.knowledge.KnowledgeScreen
import com.example.features.knowledge.LessonDetailScreen
import com.example.features.knowledge.RiskGuideDetailScreen
import com.example.features.legal.AboutScreen
import com.example.features.legal.FaqScreen
import com.example.features.legal.LegalDocumentScreen
import com.example.features.legal.LegalDocumentTexts
import com.example.features.legal.ScientificSourcesScreen
import com.example.features.legal.SupportScreen
import com.example.features.mindset.MindsetScreen
import com.example.features.mindset.QuizRunnerScreen
import com.example.features.onboarding.OnboardingScreen
import com.example.features.risklab.RiskLabScreen
import com.example.features.rules.PersonalRulesScreen
import com.example.features.settings.SettingsScreen
import com.example.features.tradeguard.TradeGuardScreen

private data class BottomNavTab(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

@Composable
fun TradePauseAppRoot(
  container: AppContainer,
  onboardingCompleted: Boolean,
) {
  val navController = rememberNavController()
  val prefs by container.repository.prefsRepo.preferencesFlow.collectAsState(initial = null)
  val legalAcceptances by container.repository.legalAcceptancesFlow.collectAsState(initial = emptyList())

  val tabs = remember {
    listOf(
      BottomNavTab(Routes.DASHBOARD, "خانه", Icons.Filled.Home, Icons.Outlined.Home, "tab_dashboard"),
      BottomNavTab(Routes.MINDSET, "ذهنیت", Icons.Filled.Psychology, Icons.Outlined.Psychology, "tab_mindset"),
      BottomNavTab(Routes.TRADE_GUARD, "محافظ معامله", Icons.Filled.Shield, Icons.Outlined.Shield, "tab_trade_guard"),
      BottomNavTab(Routes.JOURNAL, "ژورنال", Icons.Filled.Book, Icons.Outlined.Book, "tab_journal"),
      BottomNavTab(Routes.KNOWLEDGE, "دانش", Icons.Filled.School, Icons.Outlined.School, "tab_knowledge"),
    )
  }

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route
  val showPrimaryNav = currentRoute in tabs.map { it.route }

  val startDest = if (onboardingCompleted) Routes.DASHBOARD else Routes.ONBOARDING

  fun switchTab(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 840.dp
    Scaffold(
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (showPrimaryNav && !useRail) {
          NavigationBar(
            containerColor = TradePauseTheme.colors.cardSurface,
            tonalElevation = 0.dp,
          ) {
            tabs.forEach { tab ->
              val selected = currentRoute == tab.route
              NavigationBarItem(
                selected = selected,
                onClick = { switchTab(tab.route) },
                modifier = Modifier.testTag(tab.testTag),
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = {
                  Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    unselectedIconColor = TradePauseTheme.colors.secondaryText,
                    unselectedTextColor = TradePauseTheme.colors.secondaryText,
                  ),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (showPrimaryNav && useRail) {
          NavigationRail(containerColor = TradePauseTheme.colors.cardSurface) {
            tabs.forEach { tab ->
              val selected = currentRoute == tab.route
              NavigationRailItem(
                selected = selected,
                onClick = { switchTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label, maxLines = 1) },
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = startDest,
          modifier = Modifier.weight(1f).fillMaxSize(),
        ) {
          composable(Routes.ONBOARDING) {
            OnboardingScreen(
              repository = container.repository,
              onCompleted = {
                navController.navigate(Routes.DASHBOARD) {
                  popUpTo(Routes.ONBOARDING) { inclusive = true }
                }
              },
            )
          }

          composable(Routes.DASHBOARD) {
            DashboardScreen(
              container = container,
              onNavigateTradeGuard = { switchTab(Routes.TRADE_GUARD) },
              onNavigateAddTrade = { navController.navigate(Routes.tradeEditor()) },
              onNavigateRiskLab = { navController.navigate(Routes.RISK_LAB) },
              onNavigateMindset = { switchTab(Routes.MINDSET) },
              onNavigateAnalytics = { navController.navigate(Routes.ANALYTICS) },
              onNavigateKnowledge = { switchTab(Routes.KNOWLEDGE) },
              onNavigateCooldown = { navController.navigate(Routes.COOLDOWN) },
              onNavigateSettings = { navController.navigate(Routes.SETTINGS) },
            )
          }

          composable(Routes.MINDSET) {
            MindsetScreen(
              container = container,
              onStartOrResumeQuiz = { assId -> navController.navigate(Routes.quizRunner(assId)) },
              onOpenDecisionLab = { cid -> navController.navigate(Routes.decisionLab(cid)) },
              onOpenConcept = { cid -> navController.navigate(Routes.conceptDetail(cid)) },
              onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
          }

          composable(
            route = Routes.QUIZ_RUNNER,
            arguments = listOf(navArgument("assessmentId") { type = NavType.StringType }),
          ) { entry ->
            val assId = entry.arguments?.getString("assessmentId").orEmpty()
            QuizRunnerScreen(
              assessmentId = assId,
              container = container,
              onFinished = { navController.popBackStack() },
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.TRADE_GUARD) {
            TradeGuardScreen(
              container = container,
              onOpenRiskLab = { navController.navigate(Routes.RISK_LAB) },
              onOpenPersonalRules = { navController.navigate(Routes.PERSONAL_RULES) },
              onOpenCooldown = { navController.navigate(Routes.COOLDOWN) },
              onCreateTradeFromPlan = { planId -> navController.navigate(Routes.tradeEditor(planId = planId)) },
              onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
          }

          composable(Routes.RISK_LAB) {
            RiskLabScreen(container = container, onBack = { navController.popBackStack() })
          }

          composable(Routes.PERSONAL_RULES) {
            PersonalRulesScreen(container = container, onBack = { navController.popBackStack() })
          }

          composable(Routes.COOLDOWN) {
            CooldownScreen(container = container, onBack = { navController.popBackStack() })
          }

          composable(Routes.JOURNAL) {
            JournalScreen(
              container = container,
              onAddTrade = { navController.navigate(Routes.tradeEditor()) },
              onOpenTradeDetail = { id -> navController.navigate(Routes.tradeDetail(id)) },
              onOpenAnalytics = { navController.navigate(Routes.ANALYTICS) },
              onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
          }

          composable(
            route = Routes.TRADE_EDITOR,
            arguments =
              listOf(
                navArgument("tradeId") {
                  type = NavType.StringType
                  nullable = true
                  defaultValue = null
                },
                navArgument("planId") {
                  type = NavType.StringType
                  nullable = true
                  defaultValue = null
                },
              ),
          ) { entry ->
            TradeEditorScreen(
              tradeId = entry.arguments?.getString("tradeId"),
              planId = entry.arguments?.getString("planId"),
              container = container,
              onSaved = { savedId ->
                navController.popBackStack()
                navController.navigate(Routes.tradeDetail(savedId))
              },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.TRADE_DETAIL,
            arguments = listOf(navArgument("tradeId") { type = NavType.StringType }),
          ) { entry ->
            val tradeId = entry.arguments?.getString("tradeId").orEmpty()
            TradeDetailScreen(
              tradeId = tradeId,
              container = container,
              onEditTrade = { id -> navController.navigate(Routes.tradeEditor(tradeId = id)) },
              onDeleted = { navController.popBackStack() },
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.ANALYTICS) {
            AnalyticsScreen(container = container, onBack = { navController.popBackStack() })
          }

          composable(Routes.KNOWLEDGE) {
            KnowledgeScreen(
              container = container,
              onOpenConcept = { cid -> navController.navigate(Routes.conceptDetail(cid)) },
              onOpenDecisionLab = { cid -> navController.navigate(Routes.decisionLab(cid)) },
              onOpenLesson = { lid -> navController.navigate(Routes.lessonDetail(lid)) },
              onOpenGlossaryEntry = { tid -> navController.navigate(Routes.glossaryDetail(tid)) },
              onOpenChecklist = { clid -> navController.navigate(Routes.checklistDetail(clid)) },
              onOpenCaseStudy = { csid -> navController.navigate(Routes.caseStudyDetail(csid)) },
              onOpenDailyExercise = { exid -> navController.navigate(Routes.dailyExerciseDetail(exid)) },
              onOpenRiskGuide = { rgid -> navController.navigate(Routes.riskGuideDetail(rgid)) },
              onOpenRiskLab = { navController.navigate(Routes.RISK_LAB) },
              onOpenSources = { navController.navigate(Routes.SOURCES) },
              onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
          }

          composable(
            route = Routes.CONCEPT_DETAIL,
            arguments = listOf(navArgument("conceptId") { type = NavType.StringType }),
          ) { entry ->
            val cid = entry.arguments?.getString("conceptId").orEmpty()
            ConceptDetailScreen(
              conceptId = cid,
              container = container,
              onOpenConcept = { nextId -> navController.navigate(Routes.conceptDetail(nextId)) },
              onOpenDecisionLabForConcept = { c -> navController.navigate(Routes.decisionLab(c)) },
              onOpenLinkedFeature = { featureKey ->
                when (featureKey) {
                  "trade_guard" -> switchTab(Routes.TRADE_GUARD)
                  "journal" -> switchTab(Routes.JOURNAL)
                  "mindset" -> switchTab(Routes.MINDSET)
                  "risk_lab" -> navController.navigate(Routes.RISK_LAB)
                  "cooldown" -> navController.navigate(Routes.COOLDOWN)
                  "rules" -> navController.navigate(Routes.PERSONAL_RULES)
                }
              },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.DECISION_LAB,
            arguments =
              listOf(
                navArgument("conceptId") {
                  type = NavType.StringType
                  nullable = true
                  defaultValue = null
                }
              ),
          ) { entry ->
            DecisionLabScreen(
              conceptFilterId = entry.arguments?.getString("conceptId"),
              container = container,
              onOpenConcept = { cid -> navController.navigate(Routes.conceptDetail(cid)) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.LESSON_DETAIL,
            arguments = listOf(navArgument("lessonId") { type = NavType.StringType }),
          ) { entry ->
            LessonDetailScreen(
              lessonId = entry.arguments?.getString("lessonId").orEmpty(),
              container = container,
              onOpenConcept = { cid -> navController.navigate(Routes.conceptDetail(cid)) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.GLOSSARY_DETAIL,
            arguments = listOf(navArgument("termId") { type = NavType.StringType }),
          ) { entry ->
            GlossaryDetailScreen(
              termId = entry.arguments?.getString("termId").orEmpty(),
              container = container,
              onOpenConcept = { cid -> navController.navigate(Routes.conceptDetail(cid)) },
              onOpenLesson = { lid -> navController.navigate(Routes.lessonDetail(lid)) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.CHECKLIST_DETAIL,
            arguments = listOf(navArgument("checklistId") { type = NavType.StringType }),
          ) { entry ->
            ChecklistDetailScreen(
              checklistId = entry.arguments?.getString("checklistId").orEmpty(),
              container = container,
              onOpenLesson = { lid -> navController.navigate(Routes.lessonDetail(lid)) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.CASE_STUDY_DETAIL,
            arguments = listOf(navArgument("caseId") { type = NavType.StringType }),
          ) { entry ->
            CaseStudyDetailScreen(
              caseId = entry.arguments?.getString("caseId").orEmpty(),
              container = container,
              onOpenConcept = { cid -> navController.navigate(Routes.conceptDetail(cid)) },
              onOpenLesson = { lid -> navController.navigate(Routes.lessonDetail(lid)) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.DAILY_EXERCISE_DETAIL,
            arguments = listOf(navArgument("exerciseId") { type = NavType.StringType }),
          ) { entry ->
            DailyExerciseDetailScreen(
              exerciseId = entry.arguments?.getString("exerciseId").orEmpty(),
              container = container,
              onOpenConcept = { cid -> navController.navigate(Routes.conceptDetail(cid)) },
              onOpenLesson = { lid -> navController.navigate(Routes.lessonDetail(lid)) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(
            route = Routes.RISK_GUIDE_DETAIL,
            arguments = listOf(navArgument("guideId") { type = NavType.StringType }),
          ) { entry ->
            RiskGuideDetailScreen(
              guideId = entry.arguments?.getString("guideId").orEmpty(),
              container = container,
              onOpenRiskLab = { navController.navigate(Routes.RISK_LAB) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.SETTINGS) {
            SettingsScreen(
              container = container,
              onOpenBackup = { navController.navigate(Routes.BACKUP) },
              onOpenAbout = { navController.navigate(Routes.ABOUT) },
              onOpenPrivacy = { navController.navigate(Routes.PRIVACY) },
              onOpenTerms = { navController.navigate(Routes.TERMS) },
              onOpenDisclaimer = { navController.navigate(Routes.DISCLAIMER) },
              onOpenSources = { navController.navigate(Routes.SOURCES) },
              onOpenFaq = { navController.navigate(Routes.FAQ) },
              onOpenSupport = { navController.navigate(Routes.SUPPORT) },
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.BACKUP) {
            BackupScreen(
              container = container,
              onResetCompleted = {
                navController.navigate(Routes.ONBOARDING) {
                  popUpTo(0) { inclusive = true }
                }
              },
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.ABOUT) {
            AboutScreen(
              appVersion = BuildConfig.VERSION_NAME,
              contentVersion = container.contentRepository.getContentVersion(),
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.PRIVACY) {
            LegalDocumentScreen(
              title = "سیاست حریم خصوصی",
              body = LegalDocumentTexts.PRIVACY_POLICY,
              acceptance = legalAcceptances.firstOrNull { it.documentType == "PRIVACY" },
              calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI,
              numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN,
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.TERMS) {
            LegalDocumentScreen(
              title = "شرایط استفاده",
              body = LegalDocumentTexts.TERMS_OF_USE,
              acceptance = legalAcceptances.firstOrNull { it.documentType == "TERMS" },
              calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI,
              numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN,
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.DISCLAIMER) {
            LegalDocumentScreen(
              title = "سلب مسئولیت مالی",
              body = LegalDocumentTexts.FINANCIAL_DISCLAIMER,
              acceptance = legalAcceptances.firstOrNull { it.documentType == "DISCLAIMER" },
              calendarPref = prefs?.calendarPreference ?: CalendarPreference.SHAMSI,
              numeralStyle = prefs?.numeralStyle ?: NumeralStyle.PERSIAN,
              isDisclaimerWarning = true,
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.SOURCES) {
            ScientificSourcesScreen(
              sources = container.contentRepository.getAllSources(),
              onBack = { navController.popBackStack() },
            )
          }

          composable(Routes.FAQ) {
            FaqScreen(onBack = { navController.popBackStack() })
          }

          composable(Routes.SUPPORT) {
            SupportScreen(
              configuredSupportEmail = prefs?.supportEmail ?: "",
              onBack = { navController.popBackStack() },
            )
          }
        }
      }
    }
  }
}
