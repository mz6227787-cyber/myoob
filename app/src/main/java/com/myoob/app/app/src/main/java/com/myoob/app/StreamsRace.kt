package com.myoob.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class RaceSource(
    val name: String,
    val startDelayMs: Long,
    val timeoutMs: Long,
    val fetch: () -> StreamData?
)

suspend fun raceStreams(sources: List<RaceSource>): StreamData {
    val winner = CompletableDeferred<StreamData?>()
    val errors = Collections.synchronizedList(mutableListOf<String>())
    val remaining = AtomicInteger(sources.size)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    try {
        for (src in sources) {
            scope.launch {
                var result: StreamData? = null
                try {
                    if (src.startDelayMs > 0) delay(src.startDelayMs)
                    result = withTimeoutOrNull(src.timeoutMs) {
                        runInterruptible { src.fetch() }
                    }
                    if (result == null) errors.add(src.name + ": لا رد")
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    errors.add(src.name + ": " + (t.message ?: t.javaClass.simpleName))
                }
                val r = result
                if (r != null && r.options.any { !it.isAudio }) {
                    winner.complete(r)
                } else if (remaining.decrementAndGet() == 0) {
                    winner.complete(null)
                }
            }
        }
        val best = winner.await()
        if (best == null) {
            throw IllegalStateException("تعذر جلب الروابط: " + errors.joinToString(" | "))
        }
        return best
    } finally {
        scope.cancel()
    }
}
