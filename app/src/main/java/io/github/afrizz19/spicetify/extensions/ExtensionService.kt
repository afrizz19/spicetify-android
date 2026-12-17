package io.github.afrizz19.spicetify.extensions

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import io.github.afrizz19.spicetify.MainActivity
import io.github.afrizz19.spicetify.R
import io.github.afrizz19.spicetify.SpicetifyApp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps [PlaybackMonitor] polling while the app is in the background so Trash Bin,
 * Auto Skip Explicit and Loopy Loop keep working when you're in the Spotify app.
 */
class ExtensionService : LifecycleService() {

    companion object {
        private const val CHANNEL = "extensions"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, ExtensionService::class.java))

        fun stop(context: Context) = context.stopService(Intent(context, ExtensionService::class.java))
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.service_channel), NotificationManager.IMPORTANCE_MIN)
            )
        }
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification("Extensions running", null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        val monitor = (application as SpicetifyApp).container.monitor
        lifecycleScope.launch {
            monitor.snapshot
                .map { it.state?.item?.let { t -> "${t.name} · ${t.artistLine}" } to it.lastAction }
                .distinctUntilChanged()
                .collect { (track, action) ->
                    nm.notify(NOTIFICATION_ID, notification(track ?: "Nothing playing", action))
                }
        }
    }

    private fun notification(title: String, text: String?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text ?: "Spicetify extensions are active")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }
}
