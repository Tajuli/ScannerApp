package com.tajuli.scanner.data

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.tajuli.scanner.MainActivity
import com.tajuli.scanner.R
import com.tajuli.scanner.ScannerApplication
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = (applicationContext as ScannerApplication).markets
        val config = store.settings.value
        if (!config.background || !config.alerts || !allowed(applicationContext)) return Result.success()
        return try {
            store.refresh()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val CHANNEL = "scanner-markets"

        fun schedule(context: Context, settings: Settings) {
            val manager = WorkManager.getInstance(context)
            if (settings.background && settings.alerts) {
                val request = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
                manager.enqueueUniquePeriodicWork(CHANNEL, ExistingPeriodicWorkPolicy.KEEP, request)
            } else manager.cancelUniqueWork(CHANNEL)
        }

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
}
