package dev.ridho.agdnsc.core.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dev.ridho.agdnsc.MainActivity
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.Limit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Pemeriksaan kuota bulanan di latar belakang (opt-in).
 *
 * Notifikasi hanya dikirim sekali per level (80% lalu 95%) per bulan, supaya tidak
 * mengganggu. Data diambil dari endpoint limits yang sama dengan Home.
 */
object QuotaAlerts {

    private const val CHANNEL_ID = "quota_alerts"
    private const val WORK_NAME = "quota-alerts"
    private const val PREFS = "quota_alert_state"
    private const val KEY_PERIOD = "period"
    private const val KEY_LEVEL = "level"
    private const val NOTIFICATION_ID = 4102

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<QuotaWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun notifyIfNeeded(context: Context, requests: Limit) {
        if (requests.limit <= 0) return

        val level = when {
            requests.fraction >= 0.95f -> 2
            requests.fraction >= 0.8f -> 1
            else -> 0
        }
        if (level == 0) return

        val period = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastPeriod = prefs.getString(KEY_PERIOD, null)
        val lastLevel = prefs.getInt(KEY_LEVEL, 0)
        if (lastPeriod == period && lastLevel >= level) return

        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val percent = (requests.fraction * 100).toInt()
        val title = context.getString(
            if (level >= 2) R.string.quota_notif_full_title else R.string.quota_notif_title
        )
        val text = context.getString(R.string.quota_notif_text, percent)

        val intent = Intent(context, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        prefs.edit().putString(KEY_PERIOD, period).putInt(KEY_LEVEL, level).apply()
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.quota_notif_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.quota_notif_channel_sub)
            }
        )
    }
}
