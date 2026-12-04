package dev.dsfish.blocker.xposed

import dev.dsfish.blocker.core.Pipeline
import dev.dsfish.blocker.core.proto.WirePruner
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 新链路（9.14+ Compose 评论页）：gRPC 引擎把响应字节交给 handler。
 * 在引擎入口把 handler 包一层 Proxy，收到字节后先剪枝再委托。
 */
object KmpWireHook {
    private const val ENGINE = "kntr.base.moss.ignet.impl.grpc.GrpcEngine"
    private val installed = AtomicBoolean(false)
    private var lastLogAt = 0L

    fun install(
        api: HookApi,
        classLoader: ClassLoader,
        pipeline: Pipeline,
        reporter: StatsReporter,
    ) {
        if (!pipeline.isEnabled) return

        val immediate = runCatching { Class.forName(ENGINE, false, classLoader) }.getOrNull()
        if (immediate != null) {
            hookEngine(api, immediate, pipeline, reporter)
            return
        }
        ClassPoller.watch(classLoader, listOf(ENGINE), 60_000) { clazz ->
            hookEngine(api, clazz, pipeline, reporter)
        }
    }

    private fun hookEngine(
        api: HookApi,
        engine: Class<*>,
        pipeline: Pipeline,
        reporter: StatsReporter,
    ) {
        if (!installed.compareAndSet(false, true)) return
        val entry = engine.declaredMethods.firstOrNull { isEntry(it) }
        if (entry == null) {
            api.log("GrpcEngine 入口签名不匹配，新链路跳过")
            installed.set(false)
            return
        }
        val handlerIndex = entry.parameterTypes.indexOfFirst { isHandler(it) }
        if (handlerIndex < 0) {
            api.log("GrpcEngine 未找到 handler 参数，新链路跳过")
            installed.set(false)
            return
        }
        val ok = api.hookBefore(entry) { _, args ->
            val original = args.getOrNull(handlerIndex) ?: return@hookBefore
            if (Proxy.isProxyClass(original.javaClass)) return@hookBefore
            args[handlerIndex] = Proxy.newProxyInstance(
                original.javaClass.classLoader,
                original.javaClass.interfaces,
                HandlerProxy(original, pipeline, api, reporter),
            )
        }
        api.log(
            if (ok) "hook GrpcEngine.${entry.name}(${entry.parameterCount} args)"
            else "GrpcEngine hook 失败",
        )
    }

    private fun isEntry(method: Method): Boolean {
        if (!Modifier.isPublic(method.modifiers) || Modifier.isStatic(method.modifiers)) return false
        if (method.returnType != Void.TYPE) return false
        val params = method.parameterTypes
        if (params.size !in 4..6) return false
        if (params.count { it == ByteArray::class.java } != 1) return false
        return params.any { isHandler(it) }
    }

    private fun isHandler(type: Class<*>): Boolean =
        type.isInterface && type.declaredMethods.any {
            it.name == "onNext" && it.parameterTypes.contentEquals(arrayOf(ByteArray::class.java))
        }

    private class HandlerProxy(
        private val original: Any,
        private val pipeline: Pipeline,
        private val api: HookApi,
        private val reporter: StatsReporter,
    ) : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            when (method.name) {
                "equals" -> return proxy === args?.firstOrNull()
                "hashCode" -> return System.identityHashCode(proxy)
                "toString" -> return "DSFishHandler($original)"
            }

            if (method.name == "onNext" && args?.size == 1 && args[0] is ByteArray) {
                val bytes = args[0] as ByteArray
                var dropped = 0
                val pruned = WirePruner.prune(bytes) { views ->
                    val result = pipeline.filter(views)
                    dropped = views.size - result.keptIndices.size
                    views.indices.map { it in result.keptIndices }
                }
                if (dropped > 0) reporter.add(dropped)
                logBatch(bytes, pruned)
                return method.invoke(original, pruned)
            }

            return method.invoke(original, *(args ?: emptyArray()))
        }

        private fun logBatch(before: ByteArray, after: ByteArray) {
            val now = System.currentTimeMillis()
            if (now - lastLogAt < 1500) return
            lastLogAt = now
            val views = WirePruner.parseViews(before)
            if (views.isEmpty()) return
            api.log("batch wire n=${views.size} bytes=${before.size}->${after.size}")
        }
    }
}
