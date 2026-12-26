package tech.mmarca.openvitals.features.today

import android.app.AlarmManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject

/** The phone's next alarm clock, which needs no permission to read. */
fun interface NextAlarmSource {
    fun nextAlarm(): Instant?
}

class SystemNextAlarmSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : NextAlarmSource {
    override fun nextAlarm(): Instant? =
        context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime?.let(Instant::ofEpochMilli)
}
