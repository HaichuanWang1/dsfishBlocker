package dev.dsfish.blocker.xposed

import dev.dsfish.blocker.core.Pipeline
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.util.concurrent.ConcurrentHashMap

/**
 * 旧链路：挂 protobuf 生成类的 `getXxxList()`。
 *
 * 不硬编码具体类名，凡是「无参、返回 List<ReplyInfo>」的 getter 全部接管，
 * 这样 MainListReply / DetailListReply / DialogListReply / ReplyInfo 一次覆盖。
 */
object JavaReplyHook {
    private const val REPLY_INFO = "com.bapis.bilibili.main.community.reply.v1.ReplyInfo"

    private val CANDIDATES = listOf(
        REPLY_INFO,
        "com.bapis.bilibili.main.community.reply.v1.MainListReply",
        "com.bapis.bilibili.main.community.reply.v1.DetailListReply",
        "com.bapis.bilibili.main.community.reply.v1.DialogListReply",
        "com.bapis.bilibili.main.community.reply.v1.ReplyInfoReply",
        "com.bapis.bilibili.main.community.reply.v1.PreviewListReply",
        "com.bapis.bilibili.main.community.reply.v1.SearchItemReply",
        "com.bapis.bilibili.main.community.reply.v2.MainListReply",
        "com.bapis.bilibili.main.community.reply.v2.ReplyInfo",
    )

    private val hooked = ConcurrentHashMap.newKeySet<String>()
    private var lastLogAt = 0L

    fun install(
        api: HookApi,
        classLoader: ClassLoader,
        pipeline: Pipeline,
        reporter: StatsReporter,
    ) {
        if (!pipeline.isEnabled) return

        val immediate = runCatching { Class.forName(REPLY_INFO, false, classLoader) }.getOrNull()
        if (immediate != null) {
            hookFamily(api, classLoader, immediate, pipeline, reporter)
        } else {
            api.log("ReplyInfo 尚未加载，开始轮询")
        }

        ClassPoller.watch(classLoader, CANDIDATES, 60_000) { clazz ->
            val replyInfo = runCatching { Class.forName(REPLY_INFO, false, classLoader) }.getOrNull()
                ?: return@watch
            if (clazz == replyInfo || clazz.name.startsWith("com.bapis.bilibili.main.community.reply.")) {
                hookClass(api, clazz, replyInfo, pipeline, reporter)
            }
        }
    }

    private fun hookFamily(
        api: HookApi,
        classLoader: ClassLoader,
        replyInfo: Class<*>,
        pipeline: Pipeline,
        reporter: StatsReporter,
    ) {
        hookClass(api, replyInfo, replyInfo, pipeline, reporter)
        CANDIDATES.drop(1).forEach { name ->
            runCatching { Class.forName(name, false, classLoader) }.getOrNull()?.let {
                hookClass(api, it, replyInfo, pipeline, reporter)
            }
        }
    }

    private fun hookClass(
        api: HookApi,
        clazz: Class<*>,
        replyInfo: Class<*>,
        pipeline: Pipeline,
        reporter: StatsReporter,
    ) {
        clazz.declaredMethods
            .filter { isReplyListGetter(it, replyInfo) }
            .forEach { method ->
                val key = clazz.name + "#" + method.name
                if (!hooked.add(key)) return@forEach
                val ok = api.hookAfter(method) { result, _ ->
                    val filtered = filter(result, pipeline)
                    val before = (result as? List<*>)?.size ?: 0
                    val after = (filtered as? List<*>)?.size ?: before
                    if (after < before) reporter.add(before - after)
                    if (before > 0) logBatch(api, "${clazz.simpleName}.${method.name}", before, after)
                    filtered
                }
                if (ok) api.log("hook ${clazz.simpleName}.${method.name}()")
            }
    }

    private fun isReplyListGetter(method: Method, replyInfo: Class<*>): Boolean {
        if (method.parameterCount != 0) return false
        if (!List::class.java.isAssignableFrom(method.returnType)) return false
        val generic = method.genericReturnType as? ParameterizedType ?: return false
        val arg = generic.actualTypeArguments.firstOrNull() as? Class<*> ?: return false
        return arg == replyInfo
    }

    private fun logBatch(api: HookApi, source: String, before: Int, after: Int) {
        val now = System.currentTimeMillis()
        if (now - lastLogAt < 1500) return
        lastLogAt = now
        api.log("batch $source $before -> $after")
    }

    private fun filter(result: Any?, pipeline: Pipeline): Any? {        val list = result as? List<*> ?: return result
        if (list.isEmpty()) return result

        val views = ArrayList<dev.dsfish.blocker.core.CommentView>(list.size)
        for (item in list) {
            val view = ProtoReflect.toView(item) ?: return result
            views.add(view)
        }

        val filtered = pipeline.filter(views)
        if (filtered.keptIndices.size == list.size) return result

        val out = ArrayList<Any?>(filtered.keptIndices.size)
        filtered.keptIndices.forEach { index -> out.add(list[index]) }
        return out
    }
}
