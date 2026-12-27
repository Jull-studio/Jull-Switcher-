package com.example.muse

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker firing a local reminder notification when a Muse account's
 * recorded quota reset date arrives. Never switches accounts automatically.
 */
class MuseResetReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val accountName = inputData.getString(KEY_ACCOUNT_NAME) ?: return Result.success()
        val accountId = inputData.getLong(KEY_ACCOUNT_ID, -1L)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
            ?: return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.muse_notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = applicationContext.getString(R.string.muse_notif_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            applicationContext,
            accountId.toInt().coerceAtLeast(1),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_session_switcher)
            .setContentTitle(applicationContext.getString(R.string.muse_notif_title))
            .setContentText(applicationContext.getString(R.string.muse_notif_body, accountName))
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val notifId = NOTIF_ID_BASE + (accountId.toInt().and(0x0FFF))
        manager.notify(notifId, notification)
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "muse_reset_reminder_channel"
        private const val NOTIF_ID_BASE = 3000
        private const val KEY_ACCOUNT_ID = "key_account_id"
        private const val KEY_ACCOUNT_NAME = "key_account_name"

        private fun uniqueWorkName(accountId: Long) = "muse_reset_acct_$accountId"

        fun schedule(
            context: Context,
            accountId: Long,
            accountName: String,
            resetEpochMs: Long,
        ): Boolean {
            val delayMs = resetEpochMs - System.currentTimeMillis()
            if (delayMs <= 60_000L) return false

            val request = OneTimeWorkRequestBuilder<MuseResetReminderWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(
                    workDataOf(
                        KEY_ACCOUNT_ID to accountId,
                        KEY_ACCOUNT_NAME to accountName,
                    ),
                )
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueWorkName(accountId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
            return true
        }

        fun cancel(context: Context, accountId: Long) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(accountId))
        }

        fun showTestNotification(context: Context, accountName: String): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }

            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.muse_notif_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.muse_notif_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                999,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_session_switcher)
                .setContentTitle(context.getString(R.string.muse_test_notif_title))
                .setContentText(context.getString(R.string.muse_test_notif_body, accountName))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            manager.notify(NOTIF_ID_BASE + 999, notification)
            return true
        }
    }
}
