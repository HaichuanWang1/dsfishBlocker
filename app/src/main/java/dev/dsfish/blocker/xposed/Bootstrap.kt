package dev.dsfish.blocker.xposed

import dev.dsfish.blocker.BuildConfig
import dev.dsfish.blocker.core.FilterConfig
import dev.dsfish.blocker.core.rule.BuiltinPresets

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
        PipelineHolder.install(config) { api.log(it) }
        logConfig(api, config)

        val reporter = StatsReporter(packageName, BuildConfig.APPLICATION_ID).also { it.start() }
        JavaReplyHook.install(api, classLoader, reporter)
        KmpWireHook.install(api, classLoader, reporter)
        api.log("就绪")

        // 旧框架的 XSharedPreferences 不保证可读，再用广播拉一次权威配置
        ConfigClient.fetch(BuildConfig.APPLICATION_ID) { api.log(it) }
    }

    private fun logConfig(api: HookApi, config: FilterConfig) {
        api.log(
            "配置 rule=${config.ruleEnabled} score=${config.scoreEnabled} " +
                "presets=${config.presetIds} threshold=${config.threshold} " +
                "fp1=${config.fastPath.fp1NameFish} fp2=${config.fastPath.fp2NameFishWithAt} " +
                "fp3=${config.fastPath.fp3Summon} fp4=${config.fastPath.fp4AnyAt} " +
                "rules=${config.ruleText.lines().count { it.isNotBlank() && !it.trim().startsWith("#") }} " +
                "except=${config.exceptionText.lines().count { it.isNotBlank() && !it.trim().startsWith("#") }} " +
                "markOnly=${config.markOnly}",
        )
    }
}
