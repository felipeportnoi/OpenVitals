package tech.mmarca.openvitals.domain.strap

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openstrap.protocol.ProtocolTimeoutException
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.services.RealtimeSteps
import org.openstrap.protocol.services.StepTotals

/**
 * The day's steps, distance and calories as the strap counts them, asked for the way Zepp does while it is in front.
 * The strap counts them anyway; this has it tell each change, and stop telling when it ends. No setting changes.
 */
class StrapLiveSteps(private val messages: StrapMessages) {

    /** Runs until cancelled. */
    suspend fun stream(onTotals: suspend (StepTotals) -> Unit): Unit = coroutineScope {
        launch(start = CoroutineStart.UNDISPATCHED) {
            messages.from(Endpoints.REALTIME_ACTIVITY).mapNotNull(RealtimeSteps::parseMessage).collect { if (it.isReadable) onTotals(it) }
        }
        try {
            try {
                messages.request(Endpoints.REALTIME_ACTIVITY, RealtimeSteps.NOTIFY_ON, ReplyTimeoutMillis, NotifyReply)
            } catch (_: ProtocolTimeoutException) {
                // The totals can be asked for all the same.
            }
            messages.send(Endpoints.REALTIME_ACTIVITY, RealtimeSteps.QUERY)
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { withTimeoutOrNull(StopTimeoutMillis) { stop() } }
        }
    }

    private suspend fun stop() {
        try {
            messages.send(Endpoints.REALTIME_ACTIVITY, RealtimeSteps.NOTIFY_OFF)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The link is gone, and what it was telling with it.
        }
    }

    /** Numbers past what an Int holds come out negative. */
    private val StepTotals.isReadable: Boolean
        get() = steps >= 0 && (distanceMeters ?: 0) >= 0 && (calories ?: 0) >= 0

    private companion object {
        const val NotifyReply = 0x06
        const val ReplyTimeoutMillis = 5_000L
        const val StopTimeoutMillis = 2_000L
    }
}

/** The day's steps in the history, which goes as far as [until]. */
data class KnownSteps(val count: Long, val until: Instant)

/**
 * The strap's own total, when it agrees with the history. On some firmware it starts the day with a large number
 * that is not steps, while each new step is still counted right: then the history's count and what came since.
 */
class LiveStepCount {
    private var judged: KnownSteps? = null
    private var isJudged = false
    private var start: Int? = null
    private var last = 0

    /** Null while there is nothing to trust: a total that cannot be right, and no history of the day. */
    fun of(totals: StepTotals, history: KnownSteps?, dayStart: Instant, now: Instant): Long? {
        // Judged once for each reading of the history, so that the figure does not jump between the two counts.
        // A total that went down began again.
        if (!isJudged || history != judged || totals.steps < last) {
            judged = history
            isJudged = true
            start = totals.steps.takeUnless { agrees(totals, history ?: KnownSteps(0, dayStart), now) }
        }
        last = totals.steps
        val from = start ?: return totals.steps.toLong()
        return history?.let { it.count + (totals.steps - from) }
    }

    private fun agrees(totals: StepTotals, history: KnownSteps, now: Instant): Boolean {
        val minutes = Duration.between(history.until, now).toMinutes().coerceAtLeast(0) + 1
        return totals.isPlausible && totals.steps - history.count in 0..minutes * FastestPerMinute
    }

    private companion object {
        /** A run's cadence. */
        const val FastestPerMinute = 200L
    }
}
