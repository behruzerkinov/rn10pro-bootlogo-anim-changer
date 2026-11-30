package dev.sweetlogostudio.app.core.codec

import android.graphics.Bitmap
import kotlin.math.min
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

internal const val MAX_WORKERS = 8

/** Heap one worker needs for the pixels of a full-size source picture. */
private const val WORKER_HEAP_BYTES = 1080L * 1920 * 4

/** One thread per core up to [MAX_WORKERS], fewer when the app's heap is small. */
internal fun workerCount(cores: Int, maxHeapBytes: Long): Int =
    min(min(MAX_WORKERS, cores), (maxHeapBytes / 3 / WORKER_HEAP_BYTES).toInt()).coerceAtLeast(2)

/** How many undrawn source pictures of [frameBytes] each may wait at once: a quarter of the heap. */
internal fun sourcesInFlight(frameBytes: Long, workers: Int, maxHeapBytes: Long): Int =
    (maxHeapBytes / 4 / frameBytes.coerceAtLeast(1L)).coerceIn(2L, workers + 2L).toInt()

/** What one worker draws with, reused for every frame it handles. */
internal class WorkerSlot(width: Int, height: Int) {
    val composite: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private var pixels = IntArray(0)
    private var scratch: Bitmap? = null

    fun pixels(size: Int): IntArray {
        if (pixels.size < size) pixels = IntArray(size)
        return pixels
    }

    fun scratch(width: Int, height: Int): Bitmap =
        scratch?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                scratch?.recycle()
                scratch = it
            }

    fun recycle() {
        composite.recycle()
        scratch?.recycle()
    }
}

/** Hands source pictures to the workers, in the order they will be written. */
internal interface FrameSubmitter {
    /** Waits until there is room for another undrawn source picture. */
    suspend fun awaitRoom()

    /** Queues [work] for a worker. It must call its argument once the source picture is freed. */
    suspend fun <T> submit(work: (WorkerSlot, sourceFreed: () -> Unit) -> T)
}

/**
 * Draws and compresses on up to [workers] threads while [produce] decodes on the caller's thread.
 * Results reach [consume] strictly in the order they were submitted, and both the pictures waiting
 * to be drawn and the finished ones waiting to be written are bounded.
 */
internal suspend fun <T> runOrderedPipeline(
    workers: Int,
    sources: Int,
    slotWidth: Int,
    slotHeight: Int,
    produce: suspend (FrameSubmitter) -> Unit,
    consume: (T) -> Unit,
) {
    val slots = ArrayList<WorkerSlot>(workers)
    try {
        repeat(workers) { slots.add(WorkerSlot(slotWidth, slotHeight)) }
        coroutineScope {
            val scope = this
            val free = Channel<WorkerSlot>(workers)
            slots.forEach { free.trySend(it) }
            val results = Channel<Deferred<Any?>>(workers + 2)
            val room = Semaphore(sources)
            val dispatcher = Dispatchers.Default.limitedParallelism(workers)
            val submitter = object : FrameSubmitter {
                override suspend fun awaitRoom() = room.acquire()

                override suspend fun <R> submit(work: (WorkerSlot, () -> Unit) -> R) {
                    results.send(
                        scope.async(dispatcher) {
                            val slot = free.receive()
                            try {
                                work(slot) { room.release() }
                            } finally {
                                free.trySend(slot)
                            }
                        },
                    )
                }
            }
            launch {
                produce(submitter)
                results.close()
            }
            for (result in results) {
                @Suppress("UNCHECKED_CAST")
                consume(result.await() as T)
            }
        }
    } finally {
        // coroutineScope has waited for every worker, so no slot is still being drawn on.
        slots.forEach { it.recycle() }
    }
}
