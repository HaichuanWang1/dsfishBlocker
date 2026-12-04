package dev.dsfish.blocker.stats

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle

/**
 * 宿主进程（B 站）→ 模块 App 的计数通道。
 *
 * RemotePreferences 在宿主侧是只读的，所以用 provider 接收增量。
 * 只接受两个目标包 UID 的调用，其它应用一律拒绝；不暴露任何用户数据。
 */
class StatsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_ADD) return null
        val ctx = context ?: return null
        if (!isTrusted(Binder.getCallingUid(), ctx)) return null

        val count = extras?.getInt(EXTRA_COUNT, 0) ?: 0
        val pkg = extras?.getString(EXTRA_PACKAGE).orEmpty()
        val snapshot = StatsStore.add(ctx, count, pkg)
        return Bundle().apply {
            putInt("total", snapshot.total)
            putInt("cn", snapshot.cn)
            putInt("intl", snapshot.intl)
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val ctx = context
        val snapshot = if (ctx == null) StatsStore.Snapshot(0, 0, 0) else StatsStore.read(ctx)
        return MatrixCursor(arrayOf("total", "cn", "intl")).apply {
            addRow(arrayOf(snapshot.total, snapshot.cn, snapshot.intl))
        }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private fun isTrusted(uid: Int, context: Context): Boolean {
        if (uid == android.os.Process.myUid()) return true
        val pm = context.packageManager
        return TRUSTED_PACKAGES.any { pkg ->
            runCatching { pm.getPackageUid(pkg, 0) == uid }.getOrDefault(false)
        }
    }

    companion object {
        const val AUTHORITY_SUFFIX = ".stats"
        const val METHOD_ADD = "add"
        const val EXTRA_COUNT = "n"
        const val EXTRA_PACKAGE = "pkg"
        val TRUSTED_PACKAGES = listOf(StatsStore.PACKAGE_CN, StatsStore.PACKAGE_INTL)
    }
}
