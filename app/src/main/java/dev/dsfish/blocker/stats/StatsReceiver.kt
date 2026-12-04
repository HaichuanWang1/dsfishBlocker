package dev.dsfish.blocker.stats

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

/**
 * 接收宿主进程的屏蔽计数。
 *
 * 不用 ContentProvider：Android 11+ 的包可见性会让目标 App 找不到我们的 provider。
 * 显式广播带 ComponentName，不受可见性过滤；接收端再校验发送方 UID。
 */
class StatsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ADD) return
        if (!isTrustedSender(context)) {
            Log.w(TAG, "拒绝未知来源的计数广播")
            return
        }
        val count = intent.getIntExtra(EXTRA_COUNT, 0)
        val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        if (count <= 0) return
        val snapshot = StatsStore.add(context, count, pkg)
        Log.i(TAG, "累计屏蔽 ${snapshot.total}（+$count，$pkg）")
    }

    private fun isTrustedSender(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val uid = runCatching { sentFromUid }.getOrNull() ?: return false
        if (uid == android.os.Process.myUid()) return true
        val pm = context.packageManager
        return StatsProvider.TRUSTED_PACKAGES.any { pkg ->
            runCatching { pm.getPackageUid(pkg, 0) == uid }.getOrDefault(false)
        }
    }

    companion object {
        const val ACTION_ADD = "dev.dsfish.blocker.STATS_ADD"
        const val EXTRA_COUNT = "n"
        const val EXTRA_PACKAGE = "pkg"
        private const val TAG = "DSFish-Stats"
    }
}
