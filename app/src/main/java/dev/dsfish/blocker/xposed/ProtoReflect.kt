package dev.dsfish.blocker.xposed

import dev.dsfish.blocker.core.CommentView
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * 把宿主的 protobuf Java 对象读成 [CommentView]。
 * 字段全部按「方法名候选」读取，缺哪个就当作默认值，绝不因为一个字段读不到而丢掉整条评论。
 */
object ProtoReflect {
    private val methodCache = ConcurrentHashMap<String, Method?>()

    fun toView(obj: Any?): CommentView? {
        if (obj == null) return null
        val member = call(obj, "getMember")
        val content = call(obj, "getContent")
        val control = call(obj, "getReplyControl")

        val mid = asLong(call(member, "getMid")) ?: asLong(call(obj, "getMid")) ?: 0L
        val name = call(member, "getName") as? String ?: ""
        val level = asLong(call(member, "getLevel"))?.toInt() ?: 0
        val verify = asLong(call(member, "getOfficialVerifyType"))?.toInt() ?: -1
        val vip = asLong(call(member, "getVipStatus"))?.toInt() ?: 0

        val message = call(content, "getMessage") as? String ?: ""
        val atMap = call(content, "getAtNameToMidMap") as? Map<*, *>
        val atNames = atMap?.keys?.mapNotNull { it as? String }.orEmpty()
        val atMids = atMap?.values?.mapNotNull { asLong(it) }.orEmpty()

        val rpid = asLong(call(obj, "getId")) ?: 0L
        val root = asLong(call(obj, "getRoot")) ?: 0L
        val parent = asLong(call(obj, "getParent")) ?: 0L
        val isTop = asBoolean(call(control, "getIsUpTop")) ?: false

        if (mid == 0L && name.isEmpty() && message.isEmpty()) return null

        return CommentView(
            rpid = rpid,
            mid = mid,
            name = name,
            level = level,
            officialVerifyType = verify,
            vipStatus = vip,
            message = message,
            atNames = atNames,
            atMids = atMids,
            root = root,
            parent = parent,
            isTop = isTop,
        )
    }

    fun call(target: Any?, name: String): Any? {
        if (target == null) return null
        val key = target.javaClass.name + "#" + name
        val method = methodCache.getOrPut(key) {
            runCatching { target.javaClass.getMethod(name) }.getOrNull()
                ?: runCatching { target.javaClass.declaredMethods.firstOrNull { it.name == name && it.parameterCount == 0 } }
                    .getOrNull()
        } ?: return null
        return runCatching {
            if (!method.isAccessible) method.isAccessible = true
            method.invoke(target)
        }.getOrNull()
    }

    private fun asLong(value: Any?): Long? = when (value) {
        is Long -> value
        is Int -> value.toLong()
        is Number -> value.toLong()
        else -> null
    }

    private fun asBoolean(value: Any?): Boolean? = when (value) {
        is Boolean -> value
        else -> null
    }
}
