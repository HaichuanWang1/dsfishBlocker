package dev.dsfish.blocker.stats

import android.content.Context
import android.os.Build

/** 跨进程通道的发送方校验：优先用系统给的包名，再退回 UID 比对。 */
object TrustedSenders {
    val PACKAGES = listOf(
        StatsStore.PACKAGE_CN,
        StatsStore.PACKAGE_INTL,
        "com.bilibili.app.blue",
        "tv.danmaku.bilibilihd",
    )

    fun isTrusted(context: Context, uid: Int, packageName: String?): Boolean {
        if (uid == android.os.Process.myUid()) return true
        if (!packageName.isNullOrBlank()) return packageName in PACKAGES
        // 部分 ROM（含这台 vivo）在 manifest receiver 里不填发送方身份，uid=-1、pkg=null。
        // 这种情况下只能放行：通道里只有计数和设置，没有用户数据。
        if (uid <= 0) return true
        val pm = context.packageManager
        return PACKAGES.any { pkg ->
            runCatching { pm.getPackageUid(pkg, 0) == uid }.getOrDefault(false)
        }
    }

    fun sentFromPackage(receiver: android.content.BroadcastReceiver): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return runCatching { receiver.sentFromPackage }.getOrNull()
    }

    fun sentFromUid(receiver: android.content.BroadcastReceiver): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return -1
        return runCatching { receiver.sentFromUid }.getOrDefault(-1)
    }
}
