package com.example.core.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

enum class ReminderKind(
  val requestCode: Int,
  val channelId: String,
  val channelNameFa: String,
  val channelDescriptionFa: String,
  val titleFa: String,
  val bodyFa: String,
  val intervalMillis: Long,
  val targetHour: Int,
  val targetMinute: Int,
) {
  DAILY_REFLECTION(
    requestCode = 1001,
    channelId = "tradepause_daily_reflection",
    channelNameFa = "بازاندیشی روزانه",
    channelDescriptionFa = "یادآور محلی روزانه برای ثبت احساسات و مرور معاملات",
    titleFa = "بازاندیشی روزانه معاملات",
    bodyFa = "چند دقیقه برای ثبت احساسات، مرور قوانین و پایش تصمیم‌های امروز خود وقت بگذارید.",
    intervalMillis = AlarmManager.INTERVAL_DAY,
    targetHour = 20,
    targetMinute = 30,
  ),
  WEEKLY_REVIEW(
    requestCode = 1002,
    channelId = "tradepause_weekly_review",
    channelNameFa = "مرور هفتگی عملکرد",
    channelDescriptionFa = "یادآور محلی هفتگی برای بررسی روند و تحلیل ژورنال",
    titleFa = "مرور هفتگی عملکرد",
    bodyFa = "زمان بررسی روند هفتگی، پایبندی به قوانین و تحلیل نتایج ژورنال است.",
    intervalMillis = AlarmManager.INTERVAL_DAY * 7L,
    targetHour = 18,
    targetMinute = 0,
  ),
  LEARNING(
    requestCode = 1003,
    channelId = "tradepause_learning",
    channelNameFa = "تمرین‌های یادگیری",
    channelDescriptionFa = "یادآور محلی برای تمرین مفاهیم و سناریوهای تصمیم‌گیری",
    titleFa = "تمرین آزمایشگاه یادگیری",
    bodyFa = "یک مفهوم اقتصاد رفتاری یا سناریوی تصمیم‌گیری جدید را مرور کنید.",
    intervalMillis = AlarmManager.INTERVAL_DAY * 2L,
    targetHour = 17,
    targetMinute = 0,
  ),
  DISCIPLINE(
    requestCode = 1004,
    channelId = "tradepause_discipline",
    channelNameFa = "انضباط معاملاتی",
    channelDescriptionFa = "یادآور محلی برای مکث و بررسی بودجه ریسک پیش از ورود",
    titleFa = "مکث پیش از معامله",
    bodyFa = "پیش از هر ورود جدید، حد ضرر، بودجه ریسک و آرامش ذهنی خود را بررسی کنید.",
    intervalMillis = AlarmManager.INTERVAL_DAY,
    targetHour = 9,
    targetMinute = 30,
  ),
}

object NotificationChannels {
  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    ReminderKind.entries.forEach { kind ->
      if (manager.getNotificationChannel(kind.channelId) == null) {
        val channel =
          NotificationChannel(
            kind.channelId,
            kind.channelNameFa,
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = kind.channelDescriptionFa
          }
        manager.createNotificationChannel(channel)
      }
    }
  }
}
