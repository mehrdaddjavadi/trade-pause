package com.example.core.navigation

object Routes {
  // Top-level 5 bottom navigation destinations
  const val DASHBOARD = "dashboard"
  const val MINDSET = "mindset"
  const val TRADE_GUARD = "trade_guard"
  const val JOURNAL = "journal"
  const val KNOWLEDGE = "knowledge"

  // Onboarding
  const val ONBOARDING = "onboarding"

  // Secondary screens
  const val QUIZ_RUNNER = "quiz_runner/{assessmentId}"
  fun quizRunner(assessmentId: String) = "quiz_runner/$assessmentId"

  const val RISK_LAB = "risk_lab"
  const val PERSONAL_RULES = "personal_rules"
  const val COOLDOWN = "cooldown"
  const val ANALYTICS = "analytics"

  const val TRADE_EDITOR = "trade_editor?tradeId={tradeId}&planId={planId}"
  fun tradeEditor(tradeId: String? = null, planId: String? = null): String {
    val parts = mutableListOf<String>()
    if (!tradeId.isNullOrBlank()) parts.add("tradeId=$tradeId")
    if (!planId.isNullOrBlank()) parts.add("planId=$planId")
    return if (parts.isEmpty()) "trade_editor" else "trade_editor?${parts.joinToString("&")}"
  }

  const val TRADE_DETAIL = "trade_detail/{tradeId}"
  fun tradeDetail(tradeId: String) = "trade_detail/$tradeId"

  const val CONCEPT_DETAIL = "concept_detail/{conceptId}"
  fun conceptDetail(conceptId: String) = "concept_detail/$conceptId"

  const val DECISION_LAB = "decision_lab?conceptId={conceptId}"
  fun decisionLab(conceptId: String? = null) =
    if (conceptId.isNullOrBlank()) "decision_lab" else "decision_lab?conceptId=$conceptId"

  const val SETTINGS = "settings"
  const val BACKUP = "backup"
  const val ABOUT = "about"
  const val PRIVACY = "privacy"
  const val TERMS = "terms"
  const val DISCLAIMER = "disclaimer"
  const val SOURCES = "sources"
  const val FAQ = "faq"
  const val SUPPORT = "support"
}
