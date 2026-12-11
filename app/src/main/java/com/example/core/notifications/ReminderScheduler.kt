package com.example.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.core.datastore.AppPreferencesState
import java.util.Calendar
import java.util.TimeZone

class ReminderScheduler(private val context: Context) {

  private val appContext = context.applicationContext

  @Synchronized
  fun syncReminders(
    prefs: AppPreferencesState,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    NotificationChannels.ensureChannels(appContext)
    syncSingle(ReminderKind.DAILY_REFLECTION, prefs.dailyReflectionReminder, nowMillis)
    syncSingle(ReminderKind.WEEKLY_REVIEW, prefs.weeklyReviewReminder, nowMillis)
    syncSingle(ReminderKind.LEARNING, prefs.learningReminder, nowMillis)
    syncSingle(ReminderKind.DISCIPLINE, prefs.disciplineReminder, nowMillis)
  }

  @Synchronized
  fun cancelAllReminders() {
    ReminderKind.entries.forEach { cancelSingle(it) }
  }

  @Synchronized
  fun isScheduled(kind: ReminderKind): Boolean {
    return buildPendingIntent(kind, createIfMissing = false) != null
  }

  fun computeNextTriggerMillis(
    kind: ReminderKind,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Long {
    val cal =
      Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, kind.targetHour)
        set(Calendar.MINUTE, kind.targetMinute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    if (cal.timeInMillis <= nowMillis) {
      cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return cal.timeInMillis
  }

  private fun syncSingle(kind: ReminderKind, enabled: Boolean, nowMillis: Long) {
    if (!enabled) {
      cancelSingle(kind)
      return
    }
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pi = buildPendingIntent(kind, createIfMissing = true) ?: return
    val triggerAt = computeNextTriggerMillis(kind, nowMillis)
    alarmManager.setInexactRepeating(
      AlarmManager.RTC_WAKEUP,
      triggerAt,
      kind.intervalMillis,
      pi,
    )
  }

  private fun cancelSingle(kind: ReminderKind) {
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val existing = buildPendingIntent(kind, createIfMissing = false) ?: return
    alarmManager.cancel(existing)
    existing.cancel()
  }

  private fun buildPendingIntent(kind: ReminderKind, createIfMissing: Boolean): PendingIntent? {
    val intent =
      Intent(appContext, ReminderReceiver::class.java).apply {
        action = ACTION_TRIGGER_REMINDER
        putExtra(EXTRA_REMINDER_KIND, kind.name)
      }
    val baseFlags =
      if (createIfMissing) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        baseFlags or PendingIntent.FLAG_IMMUTABLE
      } else {
        baseFlags
      }
    return PendingIntent.getBroadcast(appContext, kind.requestCode, intent, flags)
  }

  companion object {
    const val ACTION_TRIGGER_REMINDER = "com.example.ACTION_TRIGGER_LOCAL_REMINDER"
    const val EXTRA_REMINDER_KIND = "extra_reminder_kind"
  }
}
