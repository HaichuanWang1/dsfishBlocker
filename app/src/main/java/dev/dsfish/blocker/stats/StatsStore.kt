package dev.dsfish.blocker.stats

import android.content.Context

/** 累计屏蔽计数，存在模块 App 自己的进程里。 */
object StatsStore {
    private const val PREFS = "dsfish_stats"
    private const val KEY_TOTAL = "total"
    private const val KEY_CN = "cn"
    private const val KEY_INTL = "intl"

    data class Snapshot(val total: Int, val cn: Int, val intl: Int)

    fun read(context: Context): Snapshot {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Snapshot(
            total = sp.getInt(KEY_TOTAL, 0),
            cn = sp.getInt(KEY_CN, 0),
            intl = sp.getInt(KEY_INTL, 0),
        )
    }

    @Synchronized
    fun add(context: Context, count: Int, packageName: String): Snapshot {
        if (count <= 0) return read(context)
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val total = sp.getInt(KEY_TOTAL, 0) + count
        val cn = sp.getInt(KEY_CN, 0) + if (packageName == PACKAGE_CN) count else 0
        val intl = sp.getInt(KEY_INTL, 0) + if (packageName == PACKAGE_INTL) count else 0
        sp.edit()
            .putInt(KEY_TOTAL, total)
            .putInt(KEY_CN, cn)
            .putInt(KEY_INTL, intl)
            .apply()
        return Snapshot(total, cn, intl)
    }

    @Synchronized
    fun reset(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    const val PACKAGE_CN = "tv.danmaku.bili"
    const val PACKAGE_INTL = "com.bilibili.app.in"
}
