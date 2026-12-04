package dev.dsfish.blocker.modern

import android.os.Build
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import dev.dsfish.blocker.xposed.Bootstrap
import dev.dsfish.blocker.xposed.ModernHookApi

class BlockerModule : XposedModule() {
    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        if (!Bootstrap.shouldHook(param.packageName)) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        val classLoader = runCatching { param.defaultClassLoader }.getOrNull() ?: return
        runCatching {
            Bootstrap.start(ModernHookApi(this), classLoader, param.packageName, "")
        }
    }
}
