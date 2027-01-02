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
            // Without an answer to the first the totals can be asked for all the same.
            attempt { messages.request(Endpoints.REALTIME_ACTIVITY, RealtimeSteps.NOTIFY_ON, ReplyTimeoutMillis, NotifyReply) }
            attempt { messages.send(Endpoints.REALTIME_ACTIVITY, RealtimeSteps.QUERY) }
            awaitCancellation()
        } finally {
            withContext(NonCancellable) {
                withTimeoutOrNull(StopTimeoutMillis) { attempt { messages.send(Endpoints.REALTIME_ACTIVITY, RealtimeSteps.NOTIFY_OFF) } }
            }
        }
    }

    /** The heart rate shares this connection, and goes on whatever becomes of the steps. */
    private suspend fun attempt(say: suspend () -> Unit) {
        try {
            say()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // No steps to show, then.
        }
    }

    /** Numbers past what an Int holds come out negative. */
    private val StepTotals.isReadable: Boolean
        get() = steps >= 0 && (distanceMeters ?: 0) >= 0 && (calories ?: 0) >= 0

    private companion object {
        const val NotifyReply = 0x06
        const val ReplyTimeoutMillis = 5_000L

        /** Long enough for the heart rate's own goodbyes, which may be sent first. */
        const val StopTimeoutMillis = 6_000L
    }
}

/** The day's steps in the history, which goes as far as [until]. */
data class KnownSteps(val count: Long, val until: Instant)

/**
 * The strap's own total, once the history bears it out. On some firmware it starts the day with a large number
 * that is not steps, while each new step is still counted right: then the history's count and what came since.
 */
class LiveStepCount {
    private var day: Instant? = null
    private var judged: KnownSteps? = null
    private var isBorneOut = false
    private var last: Total? = null

    /** Where counting on from the history began: the figure then, and the strap's total then. */
    private var base: Pair<Long, Int>? = null
    private var isUnknown = false
    private var shown: Long? = null

    private class Total(val steps: Int, val at: Instant)

    /** The figure for a total the strap just sent. Null while there is nothing to trust. */
    fun live(totals: StepTotals, history: KnownSteps?, dayStart: Instant, now: Instant): Long? {
        startDay(dayStart)
        val before = last
        val goesOn = before != null && (totals.isPlausible || base != null) && totals.steps - before.steps in 0..walkable(before.at, now)
        // Once borne out it stays so: the history may lag behind a count that only went on.
        if (before == null || !goesOn || (!isBorneOut && history != judged)) {
            val agrees = totals.isPlausible && totals.steps - (history?.count ?: 0) in 0..walkable(history?.until ?: dayStart, now)
            val counted = base?.let { (count, from) -> if (goesOn) count + (totals.steps - from) else shown }
            isBorneOut = agrees && history != null
            base = if (agrees) null else listOfNotNull(history?.count, counted).maxOrNull()?.let { it to totals.steps }
            judged = history
            isUnknown = !agrees && base == null
        }
        last = Total(totals.steps, now)
        if (isUnknown) return null.also { shown = null }
        return (base?.let { (count, from) -> count + (totals.steps - from) } ?: totals.steps.toLong()).also { shown = it }
    }

    /** The figure while the strap sends nothing: the history's, or the last one shown when that is further. */
    fun resting(history: KnownSteps?, dayStart: Instant): Long? {
        startDay(dayStart)
        return listOfNotNull(history?.count, shown).maxOrNull()
    }

    private fun startDay(start: Instant) {
        if (start == day) return
        day = start
        judged = null
        isBorneOut = false
        last = null
        base = null
        shown = null
        isUnknown = false
    }

    private fun walkable(since: Instant, now: Instant): Long =
        (Duration.between(since, now).toMinutes().coerceAtLeast(0) + 1) * FastestPerMinute

    private companion object {
        /** A run's cadence. */
        const val FastestPerMinute = 200L
    }
}
