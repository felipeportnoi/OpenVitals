package tech.mmarca.openvitals.features.strap

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.MainActivity
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.reminders.hasNotificationPermission
import tech.mmarca.openvitals.data.strap.StrapSettings
import tech.mmarca.openvitals.domain.strap.StrapBattery

/**
 * The strap's battery, kept in the notification shade without a sound. It shows what the last connection
 * brought and when, and never connects by itself: no service runs for it.
 */
@Singleton
class StrapBatteryNotification @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: StrapSettings,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        scope.launch { settings.notifiedBattery.collect(::show) }
    }

    @SuppressLint("MissingPermission")
    private fun show(battery: StrapBattery?) {
        val manager = NotificationManagerCompat.from(context)
        when {
            battery == null -> manager.cancel(NotificationId)
            hasNotificationPermission(context) -> {
                createChannel()
                manager.notify(NotificationId, notification(battery))
            }
        }
    }

    private fun notification(battery: StrapBattery) = NotificationCompat.Builder(context, ChannelId)
        .setSmallIcon(R.drawable.ic_stat_strap_battery)
        .setContentTitle(
            context.getString(
                if (battery.isCharging) R.string.strap_notification_charging else R.string.strap_notification_battery,
                battery.percent,
            ),
        )
        .setContentText(
            context.getString(
                R.string.strap_notification_read_at,
                DateTimeFormatterProvider().mediumDateTime().format(battery.at.atZone(ZoneId.systemDefault())),
            ),
        )
        .setContentIntent(openApp())
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setShowWhen(false)
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        RequestOpenApp,
        Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createChannel() {
        val channel = NotificationChannel(
            ChannelId,
            context.getString(R.string.strap_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { setShowBadge(false) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        const val ChannelId = "strap_battery"
        const val NotificationId = 4131
        const val RequestOpenApp = 4131
    }
}
