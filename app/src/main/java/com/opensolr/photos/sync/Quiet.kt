package com.opensolr.photos.sync

import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Where the long work runs (reading, hashing, shrinking, faces, sending): on threads of its own that give way to the
 * screen at every step, and only a few files at a time while the owner has the app in front of them.
 */
object Quiet {

    /** The app is on screen: what the owner touches comes first. */
    @Volatile var onScreen = false

    private val made = AtomicInteger()
    val io: CoroutineDispatcher = Executors.newFixedThreadPool(THREADS) { work ->
        Thread({ Process.setThreadPriority(NICE); work.run() }, "photos-work-" + made.incrementAndGet()).apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val busy = AtomicInteger()

    /** One heavy file: with the app on screen no more than [WHEN_SEEN] at once, else as many as the caller brings. */
    suspend fun <T> heavy(work: suspend () -> T): T {
        while (onScreen && busy.get() >= WHEN_SEEN) kotlinx.coroutines.delay(15)
        busy.incrementAndGet()
        try { return work() } finally { busy.decrementAndGet() }
    }

    private const val THREADS = 10
    private const val WHEN_SEEN = 2
    // under every thread of the screen, above the system's background group, which would pin the work to the slowest cores
    private const val NICE = 9
}
