package com.autoappswitcher

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet

/** State bersama antara Service (mesin rotasi) dan Activity (dashboard). */
object SwitcherState {
    enum class Status { IDLE, RUNNING, PAUSED }

    @Volatile var status = Status.IDLE
    var round = 1            // hanya 1 atau 2
    var cycle = 1            // siklus ke-berapa (1 siklus = Putaran 1 + Putaran 2)
    var index = 0
    var remainingMs = 0L
    var apps: List<String> = emptyList()
    var finished = false

    private val listeners = CopyOnWriteArraySet<Runnable>()
    private val main = Handler(Looper.getMainLooper())

    fun addListener(r: Runnable) { listeners.add(r) }
    fun removeListener(r: Runnable) { listeners.remove(r) }
    fun publish() { main.post { listeners.forEach { it.run() } } }

    val current: String? get() = apps.getOrNull(index)
    val next: String? get() = if (apps.isEmpty()) null else apps[(index + 1) % apps.size]
    val nextRound: Int get() = if (index + 1 >= apps.size) (if (round == 1) 2 else 1) else round
}
