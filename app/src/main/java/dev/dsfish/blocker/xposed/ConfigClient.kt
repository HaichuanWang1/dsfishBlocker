package dev.dsfish.blocker.xposed

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import dev.dsfish.blocker.core.config.ConfigJson
import dev.dsfish.blocker.stats.ConfigReceiver

/**
 * 启动时向模块 App 拉取配置。
 *
 * 注入发生在 Application 创建之前，主线程 Handler 在这个阶段不可靠，
 * 所以用独立守护线程等 Context 就绪，再用有序广播取配置。
 * 不阻塞启动：配置到达后整体替换 [PipelineHolder] 里的管线。
 */
object ConfigClient {
    private const val TIMEOUT_MS = 1_500L
    private const val WAIT_STEP_MS = 250L
    private const val MAX_WAIT_STEPS = 20
    private var started = false

    fun fetch(modulePackage: String, logger: (String) -> Unit) {
        if (started) return
        started = true
        Thread({
            var context: Context? = null
            for (i in 0 until MAX_WAIT_STEPS) {
                context = HostContext.get()
                if (context != null) break
                runCatching { Thread.sleep(WAIT_STEP_MS) }
            }
            val ctx = context
            if (ctx == null) {
                logger("配置拉取：5 秒内拿不到宿主 Context，保留默认配置")
                return@Thread
            }
            send(ctx, modulePackage, logger)
        }, "DSFish-Config").apply { isDaemon = true }.start()
    }

    private fun send(context: Context, modulePackage: String, logger: (String) -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        var finished = false

        val resultReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (finished) return
                finished = true
                handler.removeCallbacksAndMessages(null)
                val json = runCatching { getResultExtras(true)?.getString(ConfigReceiver.EXTRA_CONFIG) }
                    .getOrNull()
                val config = json?.let { ConfigJson.decode(it) }
                if (config != null) {
                    PipelineHolder.install(config) { logger(it) }
                    logger(
                        "配置已拉取 threshold=${config.threshold} fp4=${config.fastPath.fp4AnyAt} " +
                            "presets=${config.presetIds}",
                    )
                } else {
                    logger("配置广播返回空，保留默认配置")
                }
            }
        }

        val ok = runCatching {
            val intent = Intent(ConfigReceiver.ACTION_GET).apply {
                component = ComponentName(modulePackage, ConfigReceiver::class.java.name)
                // 模块刚覆盖安装时处于 stopped 状态，不加这个标志广播不会投递
                addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            }
            context.sendOrderedBroadcast(intent, null, resultReceiver, handler, 0, null, null)
            true
        }.getOrElse {
            logger("配置广播发送失败：${it.message}")
            false
        }
        if (!ok) {
            finished = true
            return
        }

        handler.postDelayed({
            if (!finished) {
                finished = true
                logger("配置广播超时，保留默认配置")
            }
        }, TIMEOUT_MS)
    }
}
