package com.galaxybuds.client.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.galaxybuds.client.R
import com.galaxybuds.client.log.AppLog

/**
 * Posts a real notification from this app so the user can verify the whole
 * read-aloud pipeline (message extraction -> language detection -> matching
 * voice) without waiting for a message from another app.
 *
 * The notification is tagged so [NotificationListener] can recognise it and
 * bypass the filters that normally keep the app from reading its own
 * notifications.
 */
object NotificationTest {
    /** Tag of the test notification; [NotificationListener] checks this. */
    const val TAG = "gb-reading-test"

    private const val NOTIFICATION_ID = 1
    private const val CHANNEL_ID = "notification_reading_test"
    private const val TIMEOUT_MS = 10_000L

    /**
     * Short on-screen diagnostic. The read-aloud path runs inside a system
     * service, where a failure is otherwise invisible without logcat. Also
     * written to the built-in log so it survives the toast.
     */
    fun toast(context: Context, message: String) {
        AppLog.info("Test", message)
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
        }
    }

    /** Logs and shows [message]; [error] marks it as a failure in the log. */
    fun report(context: Context, message: String, error: Boolean = false) {
        if (error) AppLog.error("Test", message) else AppLog.info("Test", message)
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Caller must have POST_NOTIFICATIONS (API 33+) and notifications enabled.
     * @return null on success, or a short reason the notification was rejected.
     */
    fun post(context: Context, message: String): String? = try {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.test_notification_title),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(context.applicationInfo.icon)
            .setContentTitle(context.getString(R.string.test_notification_title))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(TIMEOUT_MS)
            .build()

        manager.notify(TAG, NOTIFICATION_ID, notification)
        null
    } catch (e: SecurityException) {
        AppLog.error("Test", "post denied by system", e)
        "denied by system: ${e.message}"
    } catch (e: Exception) {
        AppLog.error("Test", "post failed", e)
        "failed: ${e.message}"
    }
}
