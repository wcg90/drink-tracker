package com.drinktracker.app.notifications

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
import com.drinktracker.app.MainActivity
import com.drinktracker.app.R
import java.time.LocalDate

object NotificationHelper {

    const val CHANNEL_ID = "daily_checkin_reminder"
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_CODE_DRY_DAY = 101
    private const val REQUEST_CODE_ADD_ONE = 102

    fun createNotificationChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_description)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun cancelCheckInReminder(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    fun showCheckInReminder(
        context: Context,
        title: String = context.getString(R.string.notification_checkin_title),
        body: String = context.getString(R.string.notification_checkin_body),
        targetDate: LocalDate? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        createNotificationChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dryDayIntent = Intent(context, CheckInNotificationActionReceiver::class.java).apply {
            action = CheckInNotificationActionReceiver.ACTION_LOG_DRY_DAY
            targetDate?.let {
                putExtra(CheckInNotificationActionReceiver.EXTRA_TARGET_DATE, it.toString())
            }
        }
        val dryDayPendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DRY_DAY,
            dryDayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val addOneIntent = Intent(context, CheckInNotificationActionReceiver::class.java).apply {
            action = CheckInNotificationActionReceiver.ACTION_ADD_ONE_DRINK
            targetDate?.let {
                putExtra(CheckInNotificationActionReceiver.EXTRA_TARGET_DATE, it.toString())
            }
        }
        val addOnePendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_ADD_ONE,
            addOneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                0,
                context.getString(R.string.notification_action_dry_day),
                dryDayPendingIntent,
            )
            .addAction(
                0,
                context.getString(R.string.notification_action_add_one),
                addOnePendingIntent,
            )
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
