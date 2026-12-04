package dev.dsfish.blocker.legacy

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.callbacks.XC_LoadPackage
import dev.dsfish.blocker.xposed.Bootstrap
import dev.dsfish.blocker.xposed.LegacyHookApi

class LegacyEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (!Bootstrap.shouldHook(lpparam.packageName)) return
        runCatching {
            Bootstrap.start(LegacyHookApi(), lpparam.classLoader, lpparam.packageName, "")
        }
    }
}
