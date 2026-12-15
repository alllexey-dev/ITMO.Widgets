package dev.alllexey.itmowidgets.core.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.ui.withAppLocale

fun AppNotificationChannels.create(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java)
    val localized = context.withAppLocale()
    manager.createNotificationChannels(listOf(
        NotificationChannel(SPORT, localized.getString(R.string.notification_channel_sport), NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(FRIENDS, localized.getString(R.string.notification_channel_friends), NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(SCHEDULE_CHANGES, localized.getString(R.string.notification_channel_schedule_changes),
            NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(MARKS, localized.getString(R.string.notification_channel_marks), NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(CONNECTIONS, localized.getString(R.string.notification_channel_connections),
            NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(DORMITORY_PAYMENTS, localized.getString(R.string.notification_channel_dormitory_payments),
            NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(REQUESTS, localized.getString(R.string.notification_channel_requests), NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(MODERATION, localized.getString(R.string.notification_channel_moderation),
            NotificationManager.IMPORTANCE_DEFAULT)
    ))
    manager.deleteNotificationChannel("fcm_default_channel")
}
