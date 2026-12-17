package com.thousandlabs.sunnydeck.floating

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Stopwatch {
    var running by mutableStateOf(false)
    private var startedAt = 0L
    private var accumulated by mutableLongStateOf(0L)

    fun elapsed(): Long = accumulated + if (running) SystemClock.elapsedRealtime() - startedAt else 0L

    fun toggle() {
        if (running) {
            accumulated += SystemClock.elapsedRealtime() - startedAt
            running = false
        } else {
            startedAt = SystemClock.elapsedRealtime()
            running = true
        }
    }

    fun reset() {
        running = false
        accumulated = 0L
    }
}

class Countdown {
    var running by mutableStateOf(false)
    var finished by mutableStateOf(false)
    private var endAt = 0L
    private var left by mutableLongStateOf(0L)

    fun remaining(): Long = if (running) (endAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L) else left

    fun add(ms: Long) {
        finished = false
        if (running) endAt += ms else left += ms
    }

    fun toggle() {
        if (running) {
            left = remaining()
            running = false
        } else if (left > 0) {
            endAt = SystemClock.elapsedRealtime() + left
            running = true
            finished = false
        }
    }

    fun reset() {
        running = false
        left = 0L
        finished = false
    }

    /** Renvoie vrai au moment où le minuteur se termine. */
    fun checkFinished(): Boolean {
        if (running && remaining() <= 0L) {
            running = false
            left = 0L
            finished = true
            return true
        }
        return false
    }
}

fun formatClock(ms: Long, withHundredths: Boolean): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    val base = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    return if (withHundredths) base + ",%02d".format((ms % 1000) / 10) else base
}
