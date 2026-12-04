package dev.dsfish.blocker.xposed

import android.content.SharedPreferences
import java.lang.reflect.Method

/**
 * 对两套 Xposed API 的最小抽象。core 层完全不感知框架。
 *
 * after 钩子拿到「原返回值 + 参数」，返回新值；
 * before 钩子拿到「this + 可变参数」，用于改参数（如包一层 handler）。
 */
interface HookApi {
    val framework: String

    fun hookAfter(method: Method, callback: (result: Any?, args: List<Any?>) -> Any?): Boolean

    fun hookBefore(method: Method, callback: (thisObject: Any?, args: MutableList<Any?>) -> Unit): Boolean

    fun config(): SharedPreferences?

    fun log(message: String)

    fun log(message: String, throwable: Throwable)
}
