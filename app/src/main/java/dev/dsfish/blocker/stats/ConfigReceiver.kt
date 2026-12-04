package dev.dsfish.blocker.stats

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import dev.dsfish.blocker.core.config.ConfigJson
import dev.dsfish.blocker.xposed.Prefs

/**
 * 旧框架下的配置通道：宿主用有序广播来问，这里把当前配置塞进 resultExtras。
 * 不再依赖 XSharedPreferences 的可见性重定位。
 */
class ConfigReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_GET) return

        val uid = TrustedSenders.sentFromUid(this)
        val pkg = TrustedSenders.sentFromPackage(this)
        if (!TrustedSenders.isTrusted(context, uid, pkg)) {
            Log.w(TAG, "拒绝未知来源的配置请求 uid=$uid pkg=$pkg")
            return
        }

        val config = runCatching {
            Prefs.read(context.getSharedPreferences(Prefs.LOCAL, Context.MODE_PRIVATE))
        }.getOrNull() ?: return

        setResultExtras(
            Bundle().apply {
                putString(EXTRA_CONFIG, ConfigJson.encode(config))
            },
        )
        Log.i(TAG, "已返回配置 threshold=${config.threshold} fp4=${config.fastPath.fp4AnyAt}")
    }

    companion object {
        const val ACTION_GET = "dev.dsfish.blocker.GET_CONFIG"
        const val EXTRA_CONFIG = "config"
        private const val TAG = "DSFish-Config"
    }
}
