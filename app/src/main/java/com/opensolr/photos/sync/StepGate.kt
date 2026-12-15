package com.opensolr.photos.sync

/** What the app's screens are told of a run: a new step at once, counts at most twice a second, however many files go by. */
class StepGate {
    private var phase = ""
    private var at = 0L

    @Synchronized
    fun open(now: String): Boolean {
        val time = System.currentTimeMillis()
        if (now == phase && time - at < 500L) return false
        phase = now
        at = time
        return true
    }
}
