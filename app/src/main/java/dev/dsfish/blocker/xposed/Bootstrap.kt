package dev.dsfish.blocker.xposed

import dev.dsfish.blocker.BuildConfig
import dev.dsfish.blocker.core.InMemoryMemory
import dev.dsfish.blocker.core.Pipeline
import dev.dsfish.blocker.core.rule.BuiltinPresets
import dev.dsfish.blocker.stats.StatsProvider

object Bootstrap {
    val TARGETS: Set<String> = setOf("tv.danmaku.bili", "com.bilibili.app.in")

    @Volatile
    private var started = false

    fun shouldHook(packageName: String): Boolean = packageName in TARGETS

    fun start(api: HookApi, classLoader: ClassLoader, packageName: String, versionName: String) {
        if (started) return
        started = true
        api.log("加载 $packageName${if (versionName.isBlank()) "" else " $versionName"} / ${api.framework}")

        val config = Prefs.read(api.config())
        val memory = InMemoryMemory(config.whitelist, config.blocklist)
        val pipeline = Pipeline(config, BuiltinPresets.list, memory) { api.log(it) }

        if (!pipeline.isEnabled) {
            api.log("规则过滤与评分判定都关闭，模块空转")
            return
        }
        pipeline.ruleErrors.forEach { api.log("规则错误：$it") }
        api.log(
            "配置 rule=${config.ruleEnabled} score=${config.scoreEnabled} " +
                "presets=${config.presetIds} threshold=${config.threshold} markOnly=${config.markOnly}",
        )

        val reporter = StatsReporter(
            packageName,
            BuildConfig.APPLICATION_ID + StatsProvider.AUTHORITY_SUFFIX,
        ).also { it.start() }
        JavaReplyHook.install(api, classLoader, pipeline, reporter)
        KmpWireHook.install(api, classLoader, pipeline, reporter)
        api.log("就绪")
    }
}
