package com.gannastro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifier {
    fun send(ctx: Context, id: Int, title: String, text: String) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("gann", "Gann alerts", NotificationManager.IMPORTANCE_HIGH))
            nm.notify(id, Notification.Builder(ctx, "gann").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(text).setAutoCancel(true).build())
        } catch (_: Exception) {}
    }
}
