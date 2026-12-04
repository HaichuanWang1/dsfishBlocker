package dev.dsfish.blocker.ui

import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.method.LinkMovementMethod
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.text.HtmlCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.dsfish.blocker.BuildConfig
import dev.dsfish.blocker.R
import dev.dsfish.blocker.core.FilterConfig
import dev.dsfish.blocker.core.RuleMode
import dev.dsfish.blocker.core.rule.BuiltinPresets
import dev.dsfish.blocker.databinding.ActivitySettingsBinding
import dev.dsfish.blocker.stats.StatsStore
import dev.dsfish.blocker.ui.settings.Health
import dev.dsfish.blocker.ui.settings.RuleEditorActivity
import dev.dsfish.blocker.ui.settings.SettingEvent
import dev.dsfish.blocker.ui.settings.SettingItem
import dev.dsfish.blocker.ui.settings.SettingsAdapter
import dev.dsfish.blocker.ui.settings.SettingsItems
import dev.dsfish.blocker.ui.settings.StatusInfo
import dev.dsfish.blocker.xposed.Prefs
import io.github.libxposed.service.XposedService
import java.util.concurrent.TimeUnit

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: SharedPreferences
    private lateinit var adapter: SettingsAdapter

    private var state: FilterConfig = FilterConfig()
    private var allItems: List<SettingItem> = emptyList()
    private var query: String = ""
    private var bound = false

    private val handler = Handler(Looper.getMainLooper())
    private val persistRunnable = Runnable { persistNow() }
    private val subtitleResetRunnable = Runnable { binding.toolbar.subtitle = DEFAULT_SUBTITLE }

    private val serviceListener: (XposedService?) -> Unit = {
        runOnUiThread {
            if (!isFinishing && ::adapter.isInitialized) rebuild()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = getSharedPreferences(Prefs.LOCAL, MODE_PRIVATE)
        state = Prefs.read(prefs)

        setupWindow()
        setupToolbar()
        setupSearch()
        setupList()

        bound = true
        rebuild()
    }

    override fun onStart() {
        super.onStart()
        ServiceBridge.addListener(serviceListener)
    }

    override fun onStop() {
        ServiceBridge.removeListener(serviceListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) rebuild()
    }

    override fun onPause() {
        handler.removeCallbacks(persistRunnable)
        if (bound) persistNow()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ---------------- 初始化 ----------------

    private fun setupWindow() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appBar.updatePadding(top = bars.top)
            binding.list.updatePadding(bottom = bars.bottom + dp(24))
            insets
        }
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }

    private fun setupToolbar() {
        binding.toolbar.inflateMenu(R.menu.menu_settings)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_search -> {
                    toggleSearch()
                    true
                }
                R.id.action_about -> {
                    showAbout()
                    true
                }
                R.id.action_reset -> {
                    confirmResetDefaults()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupSearch() {
        binding.searchInput.doAfterTextChanged {
            query = it?.toString().orEmpty()
            applyItems()
            binding.list.scrollToPosition(0)
        }
    }

    private fun setupList() {
        adapter = SettingsAdapter(::onEvent)
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        binding.list.itemAnimator = null
    }

    private val editorLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data ?: return@registerForActivityResult
            val key = data.getStringExtra(RuleEditorActivity.EXTRA_KEY)
                ?: return@registerForActivityResult
            val text = data.getStringExtra(RuleEditorActivity.EXTRA_TEXT).orEmpty()
            state = when (key) {
                Prefs.RULE_TEXT -> state.copy(ruleText = text)
                Prefs.EXCEPTION_TEXT -> state.copy(exceptionText = text)
                Prefs.WHITELIST -> state.copy(whitelist = Prefs.parseMids(text))
                Prefs.BLOCKLIST -> state.copy(blocklist = Prefs.parseMids(text))
                else -> state
            }
            commit()
        }

    // ---------------- 列表 ----------------

    private fun rebuild() {
        val stats = StatsStore.read(this)
        allItems = SettingsItems.build(state, stats, statusInfo(stats))
        applyItems()
    }

    private fun applyItems() {
        if (!::adapter.isInitialized) return
        val filtered = filterItems(allItems, query)
        adapter.submitList(
            if (filtered.isEmpty()) {
                listOf(
                    SettingItem.Note(
                        key = "empty",
                        text = "没有找到「${query.trim()}」相关的设置项。",
                    ),
                )
            } else {
                filtered
            },
        )
    }

    /** 搜索时保留分组标题：本节任意一项命中，或标题本身命中，就显示整节。 */
    private fun filterItems(items: List<SettingItem>, rawQuery: String): List<SettingItem> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return items

        val out = ArrayList<SettingItem>(items.size)
        var section: SettingItem.Section? = null
        var sectionInserted = false
        var sectionMatches = false

        fun insertSection() {
            val current = section ?: return
            if (!sectionInserted) {
                out.add(current)
                sectionInserted = true
            }
        }

        items.forEach { item ->
            when (item) {
                is SettingItem.Section -> {
                    section = item
                    sectionInserted = false
                    sectionMatches = item.matches(q)
                }
                is SettingItem.Hero, is SettingItem.Status ->
                    if (item.matches(q)) out.add(item)
                else -> if (sectionMatches || item.matches(q)) {
                    insertSection()
                    out.add(item)
                }
            }
        }
        return out
    }

    private fun onEvent(event: SettingEvent) {
        when (event) {
            is SettingEvent.Toggled -> {
                state = applyToggle(state, event.key, event.value)
                commit()
            }
            is SettingEvent.SliderMoved -> {
                state = applySlider(state, event.key, event.value)
                commit()
            }
            is SettingEvent.Chosen -> {
                state = applyChoice(state, event.key, event.value)
                commit()
            }
            is SettingEvent.EditRequested -> openEditor(event.key)
            is SettingEvent.ActionClicked -> handleAction(event.key)
        }
    }

    private fun commit() {
        rebuild()
        schedulePersist()
    }

    private fun applyToggle(config: FilterConfig, key: String, value: Boolean): FilterConfig =
        when (key) {
            Prefs.RULE_ENABLED -> config.copy(ruleEnabled = value)
            Prefs.SCORE_ENABLED -> config.copy(scoreEnabled = value)
            Prefs.FP1 -> config.copy(fastPath = config.fastPath.copy(fp1NameFish = value))
            Prefs.FP2 -> config.copy(fastPath = config.fastPath.copy(fp2NameFishWithAt = value))
            Prefs.FP3 -> config.copy(fastPath = config.fastPath.copy(fp3Summon = value))
            Prefs.FP4 -> config.copy(fastPath = config.fastPath.copy(fp4AnyAt = value))
            Prefs.PROTECT_LEVEL5 -> config.copy(protectLevel5 = value)
            Prefs.PROTECT_OFFICIAL -> config.copy(protectOfficial = value)
            Prefs.PROTECT_UP -> config.copy(protectUp = value)
            Prefs.RULE_HONORS_GUARDS -> config.copy(ruleHonorsGuards = value)
            Prefs.KEEP_PINNED -> config.copy(keepPinned = value)
            Prefs.MARK_ONLY -> config.copy(markOnly = value)
            else -> if (key.startsWith(SettingsItems.PRESET_PREFIX)) {
                val id = key.removePrefix(SettingsItems.PRESET_PREFIX)
                config.copy(
                    presetIds = if (value) config.presetIds + id else config.presetIds - id,
                )
            } else {
                config
            }
        }

    private fun applySlider(config: FilterConfig, key: String, value: Int): FilterConfig =
        when (key) {
            Prefs.THRESHOLD -> config.copy(threshold = value.coerceIn(40, 90))
            Prefs.MAX_DROP_RATIO ->
                config.copy(maxAutoDropRatio = value.coerceIn(20, 100) / 100.0)
            else -> config
        }

    private fun applyChoice(config: FilterConfig, key: String, value: String): FilterConfig =
        when (key) {
            Prefs.RULE_MODE -> config.copy(
                ruleMode = runCatching { RuleMode.valueOf(value) }.getOrDefault(RuleMode.KEYWORD),
            )
            Prefs.DEFAULT_FIELD -> config.copy(defaultField = Prefs.parseField(value))
            else -> config
        }

    // ---------------- 持久化 ----------------

    private fun schedulePersist() {
        if (!bound) return
        handler.removeCallbacks(persistRunnable)
        handler.postDelayed(persistRunnable, 250)
    }

    private fun persistNow() {
        handler.removeCallbacks(persistRunnable)
        val local = prefs.edit()
        Prefs.write(local, state)
        local.apply()

        val service = ServiceBridge.service
        if (service != null) {
            runCatching {
                val remote = service.getRemotePreferences(Prefs.REMOTE)
                val editor = remote.edit()
                Prefs.write(editor, state)
                editor.apply()
            }.onFailure { Log.w(Prefs.TAG, "远程配置写入失败", it) }
        }
        showSaved()
    }

    private fun showSaved() {
        binding.toolbar.subtitle = "已保存 · 重启 B 站后生效"
        handler.removeCallbacks(subtitleResetRunnable)
        handler.postDelayed(subtitleResetRunnable, 2200)
    }

    // ---------------- 编辑器 ----------------

    private fun openEditor(key: String) {
        when (key) {
            Prefs.RULE_TEXT -> showEditor(
                key,
                "自定义规则",
                "每行一条，# 开头是注释。\n前缀：name: 昵称、text: 正文、at: @对象、mid: UID；re: 表示正则。",
                state.ruleText,
                RuleEditorActivity.KIND_RULES,
            )
            Prefs.EXCEPTION_TEXT -> showEditor(
                key,
                "例外名单",
                "命中这里的评论直接保留，优先级最高。写法与自定义规则相同。",
                state.exceptionText,
                RuleEditorActivity.KIND_RULES,
            )
            Prefs.WHITELIST -> showEditor(
                key,
                "白名单 UID",
                "这些 UID 的评论永不删除。",
                state.whitelist.joinToString("\n"),
                RuleEditorActivity.KIND_MIDS,
            )
            Prefs.BLOCKLIST -> showEditor(
                key,
                "黑名单 UID",
                "这些 UID 的评论直接删除，不看内容。",
                state.blocklist.joinToString("\n"),
                RuleEditorActivity.KIND_MIDS,
            )
        }
    }

    private fun showEditor(
        key: String,
        title: String,
        subtitle: String,
        text: String,
        kind: String,
    ) {
        editorLauncher.launch(
            RuleEditorActivity.intent(
                this,
                key,
                title,
                subtitle,
                text,
                kind,
                state.ruleMode,
                state.defaultField,
            ),
        )
    }

    // ---------------- 动作 ----------------

    private fun handleAction(key: String) {
        when (key) {
            SettingsItems.ACTION_APPLY -> showApplyDialog()
            SettingsItems.ACTION_FRAMEWORK -> showFrameworkDialog()
            SettingsItems.ACTION_RESET_STATS -> confirmResetStats()
            SettingsItems.ACTION_RESET_DEFAULTS -> confirmResetDefaults()
            SettingsItems.ACTION_YUBAGU -> toggleYubagu()
            SettingsItems.ACTION_ABOUT -> showAbout()
            SettingsItems.ACTION_REPO -> openRepo()
        }
    }

    /** 一键切换 p5–p8；状态由预设集合推导，不新增配置键。 */
    private fun toggleYubagu() {
        val ids = BuiltinPresets.yubaguIds
        val allOn = ids.all { it in state.presetIds }
        state = state.copy(
            presetIds = if (allOn) state.presetIds - ids else state.presetIds + ids,
        )
        commit()
    }

    private fun showApplyDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("让设置生效")
            .setMessage(
                "B 站只在加载评论时读一次配置，不重启就还是旧设置。\n\n" +
                    "可以从最近任务里划掉 B 站；有 root 的话也可以直接结束它的进程。",
            )
            .setPositiveButton("直接结束 B 站") { _, _ -> restartHosts() }
            .setNegativeButton("手动处理", null)
            .show()
    }

    private fun restartHosts() {
        val packages = listOf("tv.danmaku.bili", "com.bilibili.app.in")
        Toast.makeText(this, "正在尝试结束 B 站进程…", Toast.LENGTH_SHORT).show()
        Thread {
            val ok = runCatching {
                val command = packages.joinToString("; ") { "am force-stop $it" }
                val process = ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true)
                    .start()
                val finished = process.waitFor(4, TimeUnit.SECONDS)
                if (!finished) process.destroy()
                finished && process.exitValue() == 0
            }.getOrDefault(false)

            runOnUiThread {
                val message = if (ok) {
                    "已结束 B 站进程，重新打开即可生效"
                } else {
                    "没拿到 root，请手动从最近任务划掉 B 站"
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun showFrameworkDialog() {
        val info = statusInfo(StatsStore.read(this))
        val service = ServiceBridge.service
        val detail = buildString {
            appendLine(info.title)
            appendLine()
            appendLine(info.detail)
            if (service != null) {
                appendLine()
                appendLine("框架：${service.frameworkName} ${service.frameworkVersion}")
                appendLine("API：${service.apiVersion}")
                append("作用域：${service.scope.joinToString("、").ifEmpty { "未设置" }}")
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("框架与作用域")
            .setMessage(detail)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun confirmResetStats() {
        MaterialAlertDialogBuilder(this)
            .setTitle("清空累计屏蔽数")
            .setMessage("只清计数，不改任何规则。确定吗？")
            .setPositiveButton("清空") { _, _ ->
                StatsStore.reset(this)
                rebuild()
                Toast.makeText(this, "已清零", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun confirmResetDefaults() {
        MaterialAlertDialogBuilder(this)
            .setTitle("恢复默认设置")
            .setMessage("所有开关、规则、名单都会回到初始状态，累计计数保留。")
            .setPositiveButton("恢复默认") { _, _ ->
                state = FilterConfig()
                persistNow()
                rebuild()
                Toast.makeText(this, "已恢复默认设置", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showAbout() {
        val message = HtmlCompat.fromHtml(
            "在评论数据交给界面前把它摘掉，所以不会先闪一下再消失。<br><br>" +
                "判定顺序：<br>" +
                "白名单 → 手动黑名单 → 置顶保护 → 例外 → 规则 → 直判 → 评分 → 删除率上限<br><br>" +
                "配置和计数都只存在本机，不联网、不上传。<br>" +
                "版本 ${BuildConfig.VERSION_NAME} · GPL-3.0<br><br>" +
                "开源仓库：<a href=\"${SettingsItems.REPO_URL}\">" +
                "github.com/HaichuanWang1/dsfishBlocker</a>",
            HtmlCompat.FROM_HTML_MODE_LEGACY,
        )
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("关于大肥鱼净化器")
            .setMessage(message)
            .setPositiveButton("知道了", null)
            .show()
        dialog.findViewById<TextView>(android.R.id.message)?.apply {
            movementMethod = LinkMovementMethod.getInstance()
            setLinkTextColor(ContextCompat.getColor(context, R.color.brand_primary))
        }
    }

    private fun openRepo() {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SettingsItems.REPO_URL)))
        }.onFailure {
            Toast.makeText(
                this,
                "没有可用的浏览器，仓库地址：${SettingsItems.REPO_URL}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    // ---------------- 状态 ----------------

    private fun statusInfo(stats: StatsStore.Snapshot): StatusInfo {
        if (BuildConfig.FLAVOR == "legacy") {
            return if (stats.total > 0) {
                StatusInfo(
                    title = "旧版框架 · 本地配置",
                    detail = "经典 Xposed API：配置写在模块本地，B 站启动时读取，不依赖服务连接。",
                    health = Health.ACTIVE,
                )
            } else {
                StatusInfo(
                    title = "旧版框架 · 等待验证",
                    detail = "经典 Xposed API 没有服务连接状态可查；打开 B 站后计数开始上涨，就说明模块生效。",
                    health = Health.UNVERIFIED,
                )
            }
        }
        val service = ServiceBridge.service
            ?: return StatusInfo(
                title = "未连接 LSPosed 服务",
                detail = "设置仍会保存，但可能只对下次启动生效。请确认模块已启用并勾选作用域。",
                health = Health.ERROR,
            )
        if (service.scope.isEmpty()) {
            return StatusInfo(
                title = "未设置作用域",
                detail = "LSPosed 已连接，但模块还没勾选 B 站。请在 LSPosed 里给本模块勾上国内版 / 国际版。",
                health = Health.ERROR,
            )
        }
        return if (stats.total > 0) {
            StatusInfo(
                title = "已连接 ${service.frameworkName}",
                detail = "API ${service.apiVersion} · 作用域 ${service.scope.size} 个 · 已产生屏蔽记录",
                health = Health.ACTIVE,
            )
        } else {
            StatusInfo(
                title = "已激活 · 等待验证",
                detail = "已连上 ${service.frameworkName}（API ${service.apiVersion}），但计数还是 0。" +
                    "打开 B 站评论区，数字开始上涨就说明生效。",
                health = Health.UNVERIFIED,
            )
        }
    }

    // ---------------- 搜索框 ----------------

    private fun toggleSearch() {
        val opening = binding.searchBox.visibility != View.VISIBLE
        binding.searchBox.visibility = if (opening) View.VISIBLE else View.GONE
        binding.toolbar.menu.findItem(R.id.action_search)?.apply {
            setIcon(if (opening) R.drawable.ic_close else R.drawable.ic_search)
            title = if (opening) "关闭搜索" else "搜索"
        }
        if (opening) {
            binding.searchInput.requestFocus()
            binding.searchInput.postDelayed({
                getSystemService(InputMethodManager::class.java)
                    ?.showSoftInput(binding.searchInput, 0)
            }, 120)
        } else {
            binding.searchInput.setText("")
            getSystemService(InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(binding.searchInput.windowToken, 0)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val DEFAULT_SUBTITLE = "评论净化 · 全部在本机完成"
    }
}
