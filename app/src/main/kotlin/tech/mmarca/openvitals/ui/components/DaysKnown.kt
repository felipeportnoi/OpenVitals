package tech.mmarca.openvitals.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.withTimeoutOrNull
import tech.mmarca.openvitals.core.period.PersonalDays

/**
 * Whether the screens can tell which day it is. In the small hours that hangs on the sleep: an app just started
 * waits a moment for it, so that no screen opens on an empty new day while the user is still up.
 */
@Composable
internal fun rememberDaysKnown(readDays: suspend () -> Unit): Boolean {
    val isKnown by produceState(initialValue = !PersonalDays.current.isTodayUnknown()) {
        if (!value) withTimeoutOrNull(LongestWaitMillis) { readDays() }
        value = true
    }
    return isKnown
}

private const val LongestWaitMillis = 2_000L
