package tech.mmarca.openvitals.features.journal

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tech.mmarca.openvitals.domain.daily.ScreenStateChange

/**
 * The phone's own screen-on and screen-off events, for the journal's
 * "screen before bed". Read on demand through Usage access and never stored.
 */
interface ScreenUseSource {
    /** Whether the events can be read: Usage access granted, on Android 9 or later. */
    fun hasAccess(): Boolean

    /** The screen changes from [from] to [to], oldest first; empty without access. */
    suspend fun screenChanges(from: Instant, to: Instant): List<ScreenStateChange>
}

@Singleton
class UsageStatsScreenUseSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : ScreenUseSource {

    override fun hasAccess(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    override suspend fun screenChanges(from: Instant, to: Instant): List<ScreenStateChange> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !hasAccess()) return emptyList()
        return withContext(Dispatchers.IO) { readScreenChanges(from, to) }
    }

    private fun readScreenChanges(from: Instant, to: Instant): List<ScreenStateChange> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val events = manager.queryEvents(from.toEpochMilli(), to.toEpochMilli()) ?: return emptyList()
        val changes = mutableListOf<ScreenStateChange>()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE ->
                    changes += ScreenStateChange(Instant.ofEpochMilli(event.timeStamp), interactive = true)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE ->
                    changes += ScreenStateChange(Instant.ofEpochMilli(event.timeStamp), interactive = false)
            }
        }
        return changes
    }
}
