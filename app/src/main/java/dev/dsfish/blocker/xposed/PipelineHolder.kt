package dev.dsfish.blocker.xposed

import dev.dsfish.blocker.core.FilterConfig
import dev.dsfish.blocker.core.InMemoryMemory
import dev.dsfish.blocker.core.Memory
import dev.dsfish.blocker.core.Pipeline
import dev.dsfish.blocker.core.rule.BuiltinPresets

/**
 * 配置可能晚于 hook 到达（旧框架走广播拉取），所以 hooks 每次都读当前管线，
 * 配置到了整体替换，自动黑名单所在的 [Memory] 复用不丢。
 */
object PipelineHolder {
    private val memory: Memory = InMemoryMemory()

    @Volatile
    private var current: Pipeline = Pipeline(FilterConfig(), BuiltinPresets.list, memory)

    fun get(): Pipeline = current

    fun install(config: FilterConfig, logger: (String) -> Unit) {
        current = Pipeline(config, BuiltinPresets.list, memory, logger)
    }
}
