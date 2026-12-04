package dev.dsfish.blocker.xposed

import android.content.SharedPreferences
import android.util.Log
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

class ModernHookApi(private val module: XposedModule) : HookApi {
    override val framework: String = "libxposed-102"

    override fun hookAfter(
        method: Method,
        callback: (result: Any?, args: List<Any?>) -> Any?,
    ): Boolean = runCatching {
        module.hook(method).intercept { chain ->
            val result = chain.proceed()
            callback(result, chain.args)
        }
        true
    }.getOrElse {
        log("hookAfter 失败：${method.name}", it)
        false
    }

    override fun hookBefore(
        method: Method,
        callback: (thisObject: Any?, args: MutableList<Any?>) -> Unit,
    ): Boolean = runCatching {
        module.hook(method).intercept { chain ->
            val args = chain.args.toMutableList()
            callback(chain.thisObject, args)
            chain.proceed(args.toTypedArray())
        }
        true
    }.getOrElse {
        log("hookBefore 失败：${method.name}", it)
        false
    }

    override fun config(): SharedPreferences? = runCatching {
        module.getRemotePreferences(Prefs.REMOTE)
    }.getOrNull()

    override fun log(message: String) {
        runCatching { module.log(Log.INFO, Prefs.TAG, message) }
    }

    override fun log(message: String, throwable: Throwable) {
        runCatching { module.log(Log.ERROR, Prefs.TAG, message, throwable) }
    }
}
