package com.myoob.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

class RaceSource(
    val name: String,
    val startDelayMs: Long,
    val timeoutMs: Long,
    val fetch: () -> StreamData?
)

suspend fun raceStreams(sources: List<RaceSource>): StreamData {
    val results = Channel<Pair<StreamData?, String?>>(Channel.UNLIMITED)
    val errors = mutableListOf<String>()
    if (sources.isEmpty()) throw IllegalStateException("لا توجد مصادر متاحة لجلب روابط التشغيل")

    return coroutineScope {
        val jobs = sources.map { src ->
            launch(Dispatchers.IO) {
                try {
                    if (src.startDelayMs > 0) delay(src.startDelayMs)
                    val result = withTimeoutOrNull(src.timeoutMs) {
                        runInterruptible { src.fetch() }
                    }
                    results.send(
                        result to if (result == null) "${src.name}: لا رد خلال المهلة" else null
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    results.send(null to "${src.name}: ${t.message ?: t.javaClass.simpleName}")
                }
            }
        }
        try {
            repeat(sources.size) {
                val (result, error) = results.receive()
                if (result != null && result.options.any { !it.isAudio }) {
                    return@coroutineScope result
                }
                if (error != null) errors.add(error)
            }
            throw IllegalStateException("تعذر جلب الروابط: " + errors.joinToString(" | "))
        } finally {
            jobs.forEach { it.cancel() }
            results.close()
        }
    }
}
