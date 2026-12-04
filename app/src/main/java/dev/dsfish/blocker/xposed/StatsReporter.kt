package dev.dsfish.blocker.xposed

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Bundle
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * 宿主进程里的计数上报。累积增量后定时批量上报，避免每条评论都走一次 binder。
 */
class StatsReporter(
    private val packageName: String,
    private val authority: String,
) {
    private val pending = AtomicInteger(0)
    private val started = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "DSFish-Stats").apply { isDaemon = true }
    }
    @Volatile
    private var context: Context? = null

    fun start() {
        if (!started.compareAndSet(false, true)) return
        executor.scheduleWithFixedDelay({ flush() }, 1, 2, TimeUnit.SECONDS)
    }

    fun add(count: Int) {
        if (count > 0) pending.addAndGet(count)
    }

    private fun flush() {
        val count = pending.getAndSet(0)
        if (count <= 0) return
        val ctx = appContext()
        if (ctx == null) {
            pending.addAndGet(count)
            return
        }
        val ok = runCatching {
            ctx.contentResolver.call(
                Uri.parse("content://$authority"),
                "add",
                null,
                Bundle().apply {
                    putInt("n", count)
                    putString("pkg", packageName)
                },
            )
            true
        }.getOrDefault(false)
        if (!ok) pending.addAndGet(count)
    }

    private fun appContext(): Context? {
        context?.let { return it }
        val app = runCatching {
            val thread = Class.forName("android.app.ActivityThread")
            thread.getMethod("currentApplication").invoke(null) as? Application
        }.getOrNull()
        if (app != null) context = app
        return app
    }
}
