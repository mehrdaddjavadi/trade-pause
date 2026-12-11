package com.example.core.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val kindName = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_KIND) ?: return
    val kind = runCatching { ReminderKind.valueOf(kindName) }.getOrNull() ?: return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val manager = NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return

    NotificationChannels.ensureChannels(context)

    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val contentFlags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT
      }
    val contentPi =
      PendingIntent.getActivity(context, kind.requestCode, launchIntent, contentFlags)

    val notification =
      NotificationCompat.Builder(context, kind.channelId)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(kind.titleFa)
        .setContentText(kind.bodyFa)
        .setStyle(NotificationCompat.BigTextStyle().bigText(kind.bodyFa))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setContentIntent(contentPi)
        .setAutoCancel(true)
        .build()

    runCatching { manager.notify(kind.requestCode, notification) }
  }
}
