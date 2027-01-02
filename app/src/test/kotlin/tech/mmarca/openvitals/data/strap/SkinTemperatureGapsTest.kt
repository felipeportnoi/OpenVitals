package tech.mmarca.openvitals.data.strap

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureDao
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureEntity
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap

class SkinTemperatureGapsTest {

    private val today = LocalDate.of(2027, 1, 2)
    private val nights = object : StrapNightTemperatureDao {
        override suspend fun since(startEpochDay: Long) = (0L..1L)
            .map { StrapNightTemperatureEntity(today.toEpochDay() - it, 0, 1, 34.0, recorded = false) }
            .filter { it.epochDay >= startEpochDay }
        override suspend fun replace(nights: List<StrapNightTemperatureEntity>) = error("only reads")
    }

    private suspend fun gap(
        strapIsRead: Boolean = true,
        isSupported: Boolean = true,
        granted: Set<String> = setOf(TemperatureReadPermission, TemperatureWritePermission),
    ) = SkinTemperatureGaps(nights, { strapIsRead }, { isSupported }, { granted }).of(today, today)

    @Test fun `a missing grant comes before the nights still missing`() = runTest {
        assertThat(gap()).isEqualTo(SkinTemperatureGap.NightsMissing(2))
        assertThat(gap(granted = setOf(TemperatureReadPermission))).isEqualTo(SkinTemperatureGap.NoPermission)
        assertThat(gap(granted = setOf(TemperatureWritePermission))).isEqualTo(SkinTemperatureGap.NoPermission)
    }

    @Test fun `without the strap or such a record nothing is said of its nights`() = runTest {
        assertThat(gap(strapIsRead = false)).isNull()
        assertThat(gap(isSupported = false, granted = emptySet())).isNull()
    }
}
