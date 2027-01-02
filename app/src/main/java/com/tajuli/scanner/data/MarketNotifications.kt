package com.tajuli.scanner.data

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.tajuli.scanner.MainActivity
import com.tajuli.scanner.R

object MarketNotifications {
    private const val CHANNEL = "scanner-markets"

    fun allowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            manager.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 26 ||
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)
    }
    fun post(context: Context, lines: List<String>) {
        if (lines.isEmpty() || !allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Market changes", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.alert).setContentIntent(open).setAutoCancel(true)
            .setContentTitle("ScannerApp · ${lines.size} market alerts").setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.take(8).joinToString("\n")))
            .build()
        try {
            manager.notify(21, notification)
        } catch (_: SecurityException) {
            // Permission was revoked between the check and delivery.
        }
    }
}
