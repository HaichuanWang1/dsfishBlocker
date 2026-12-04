package dev.dsfish.blocker.xposed

import android.app.Application
import android.content.Context

/** 宿主进程里的 Context 获取，兼容新旧框架与注入时机。 */
object HostContext {
    @Volatile
    private var cached: Context? = null

    fun get(): Context? {
        cached?.let { return it }

        // 1. 标准路径
        currentApplication()?.let {
            cached = it
            return it
        }

        // 2. 旧框架的 AndroidAppHelper（LSPosed 也带兼容层）
        runCatching {
            val helper = Class.forName("de.robv.android.xposed.AndroidAppHelper")
            helper.getMethod("currentApplication").invoke(null) as? Application
        }.getOrNull()?.let {
            cached = it
            return it
        }

        // 3. ActivityThread 实例上的 Application
        runCatching {
            val threadClass = Class.forName("android.app.ActivityThread")
            val current = threadClass.getMethod("currentActivityThread").invoke(null)
            threadClass.getMethod("getApplication").invoke(current) as? Application
        }.getOrNull()?.let {
            cached = it
            return it
        }

        return null
    }

    private fun currentApplication(): Application? = runCatching {
        val threadClass = Class.forName("android.app.ActivityThread")
        threadClass.getMethod("currentApplication").invoke(null) as? Application
    }.getOrNull()
}
