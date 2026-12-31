package com.tvtap.remote

import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicReference

/**
 * Sends one drag to the TV while the finger is still moving. If the TV is slower than the finger,
 * positions in between are skipped, so the TV never falls behind. [send] returns false on failure.
 */
class LiveDrag(private val executor: Executor, private val send: (String) -> Boolean) {
    private val waiting = AtomicReference<Pair<Int, Int>?>()
    @Volatile private var hasStarted = false
    @Volatile private var hasFailed = false

    fun start(x: Int, y: Int) = executor.execute { hasStarted = send(TvCommands.touch("DOWN", x, y)) }

    fun move(x: Int, y: Int) {
        val isAlreadyQueued = waiting.getAndSet(x to y) != null
        if (isAlreadyQueued) return
        executor.execute {
            val (nextX, nextY) = waiting.getAndSet(null) ?: return@execute
            if (hasStarted && !hasFailed) hasFailed = !send(TvCommands.touch("MOVE", nextX, nextY))
        }
    }

    /**
     * Runs after any waiting move, so the drag ends where the finger did. Sent even if a move failed,
     * or the TV would think a finger is still down.
     */
    fun end(x: Int, y: Int) = executor.execute { if (hasStarted) send(TvCommands.touch("UP", x, y)) }
}
