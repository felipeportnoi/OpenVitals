package tech.mmarca.openvitals.data.strap

import tech.mmarca.openvitals.core.period.currentDay
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SkinTemperatureRecord
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureDao
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap
import tech.mmarca.openvitals.domain.strap.TemperatureBaselineNights
import tech.mmarca.openvitals.domain.strap.skinTemperatureGap
import tech.mmarca.openvitals.healthconnect.HealthConnectManager

internal val TemperatureReadPermission: String = HealthPermission.getReadPermission(SkinTemperatureRecord::class)

/** Says why a night has no skin temperature. Only reads what the app already keeps: nothing is asked of the strap. */
@Singleton
class SkinTemperatureGaps internal constructor(
    private val nights: StrapNightTemperatureDao,
    private val strapIsRead: () -> Boolean,
    private val isSupported: () -> Boolean,
    private val grantedPermissions: suspend () -> Set<String>,
) {
    @Inject
    internal constructor(nights: StrapNightTemperatureDao, settings: StrapSettings, healthConnect: HealthConnectManager) : this(
        nights, { settings.enabled }, healthConnect::isSkinTemperatureAvailable, healthConnect::grantedPermissions,
    )

    /** Null when the reason is not known: the phone has no such record, or the strap is not read directly. */
    suspend fun of(night: LocalDate, today: LocalDate = currentDay()): SkinTemperatureGap? {
        if (!isSupported()) return null
        val granted = grantedPermissions()
        if (TemperatureReadPermission !in granted) return SkinTemperatureGap.NoPermission
        if (!strapIsRead()) return null
        if (TemperatureWritePermission !in granted) return SkinTemperatureGap.NoPermission
        val measured = nights.since(minOf(night, today).minusDays(TemperatureBaselineNights.toLong()).toEpochDay())
        return skinTemperatureGap(night, today, measured.mapTo(mutableSetOf()) { LocalDate.ofEpochDay(it.epochDay) })
    }
}
