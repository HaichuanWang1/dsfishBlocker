package dev.dsfish.blocker.xposed

import android.content.SharedPreferences
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Method

class LegacyHookApi : HookApi {
    override val framework: String = "xposed-82"

    override fun hookAfter(
        method: Method,
        callback: (result: Any?, args: List<Any?>) -> Any?,
    ): Boolean = runCatching {
        XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                param.result = callback(param.result, param.args?.toList().orEmpty())
            }
        })
        true
    }.getOrElse {
        log("hookAfter 失败：${method.name}", it)
        false
    }

    override fun hookBefore(
        method: Method,
        callback: (thisObject: Any?, args: MutableList<Any?>) -> Unit,
    ): Boolean = runCatching {
        XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val args = param.args?.toMutableList() ?: mutableListOf()
                callback(param.thisObject, args)
                args.forEachIndexed { index, value -> param.args[index] = value }
            }
        })
        true
    }.getOrElse {
        log("hookBefore 失败：${method.name}", it)
        false
    }

    override fun config(): SharedPreferences? =
        runCatching { XSharedPreferences(Prefs.LOCAL) }.getOrNull()

    override fun log(message: String) {
        XposedBridge.log("[${Prefs.TAG}] $message")
    }

    override fun log(message: String, throwable: Throwable) {
        XposedBridge.log("[${Prefs.TAG}] $message")
        XposedBridge.log(throwable)
    }
}
