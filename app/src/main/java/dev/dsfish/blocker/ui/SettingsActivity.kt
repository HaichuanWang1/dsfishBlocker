package dev.dsfish.blocker.ui

import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import dev.dsfish.blocker.BuildConfig
import dev.dsfish.blocker.core.rule.BuiltinPresets
import dev.dsfish.blocker.stats.StatsStore
import dev.dsfish.blocker.xposed.Prefs

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var status: TextView
    private lateinit var statsView: TextView
    private lateinit var summaryView: TextView

    private val saveHandler = Handler(Looper.getMainLooper())
    private val saveRunnable = Runnable { if (bound) save(silent = true) }
    private var bound = false

    private lateinit var ruleEnabled: SwitchCompat
    private lateinit var scoreEnabled: SwitchCompat
    private lateinit var ruleText: EditText
    private lateinit var exceptionText: EditText
    private lateinit var thresholdLabel: TextView
    private lateinit var thresholdBar: SeekBar

    private val presetBoxes = LinkedHashMap<String, CheckBox>()
    private val switches = LinkedHashMap<String, SwitchCompat>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(Prefs.LOCAL, MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(32))
        }
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)

        root.addView(title("大肥鱼净化器"))
        statsView = TextView(this).apply {
            textSize = 17f
            setPadding(0, dp(4), 0, dp(12))
        }
        root.addView(statsView)
        summaryView = TextView(this).apply {
            textSize = 13f
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(summaryView)
        root.addView(
            hint(
                "在评论交给界面之前把目标评论摘掉。两套引擎可单独或同时使用：\n" +
                    "顺序：白名单 → 手动黑名单 → 例外 → 规则 → 直判 → 评分 → 删除率上限。",
            ),
        )

        // ---------------- A. 规则过滤 ----------------
        root.addView(section("A · 关键词 / 正则过滤"))
        ruleEnabled = switchRow(root, "启用规则过滤", Prefs.RULE_ENABLED, true)
        ruleText = editRow(
            root,
            "自定义规则（每行一条，# 开头为注释）",
            prefs.getString(Prefs.RULE_TEXT, "").orEmpty(),
            "肥鱼\nname:鲸\ntext:re:^\\d+[.、]\\s",
            multiline = true,
        )
        exceptionText = editRow(
            root,
            "例外（命中即保留，优先级最高）",
            prefs.getString(Prefs.EXCEPTION_TEXT, "").orEmpty(),
            "name:官方\nmid:12345678",
            multiline = true,
        )

        root.addView(subTitle("内置预设"))
        BuiltinPresets.list.forEach { preset ->
            val box = CheckBox(this).apply {
                text = "${preset.name} · ${preset.desc}"
                isChecked = prefs.getBoolean(Prefs.presetKey(preset.id), preset.defaultEnabled)
                setOnCheckedChangeListener { _, _ -> scheduleSave() }
            }
            presetBoxes[preset.id] = box
            root.addView(box)
        }

        // ---------------- B. 评分判定 ----------------
        root.addView(section("B · 评分判定"))
        scoreEnabled = switchRow(root, "启用评分判定", Prefs.SCORE_ENABLED, true)

        root.addView(subTitle("直判通道"))
        switchRow(root, "FP1 昵称直接命中身份词（肥鱼 / 鲸娘 / 本鲸）", Prefs.FP1, true)
        switchRow(root, "FP2 昵称含鱼/鲸 且正文含 @", Prefs.FP2, true)
        switchRow(root, "FP3 评论 @ 了已判定的大肥鱼", Prefs.FP3, true)
        switchRow(root, "FP4 正文含 @ 即判（激进，误伤高）", Prefs.FP4, false)

        thresholdLabel = subTitle("评分阈值：${prefs.getInt(Prefs.THRESHOLD, 60)}")
        thresholdBar = SeekBar(this).apply {
            max = 40
            progress = (prefs.getInt(Prefs.THRESHOLD, 60) - 40).coerceIn(0, 40)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    thresholdLabel.text = "评分阈值：${progress + 40}（越低越激进）"
                    scheduleSave()
                }

                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
        }
        root.addView(thresholdLabel)
        root.addView(thresholdBar)

        root.addView(subTitle("保护规则"))
        switchRow(root, "Lv5 及以上直接放行", Prefs.PROTECT_LEVEL5, true)
        switchRow(root, "官方认证账号放行", Prefs.PROTECT_OFFICIAL, true)
        switchRow(root, "UP 主本人放行", Prefs.PROTECT_UP, true)
        switchRow(root, "规则也遵守以上保护", Prefs.RULE_HONORS_GUARDS, false)
        switchRow(root, "保留置顶评论", Prefs.KEEP_PINNED, true)

        root.addView(subTitle("调试"))
        switchRow(root, "只记录不删除（灰度）", Prefs.MARK_ONLY, false)

        status = hint("").also { root.addView(it) }

        val save = Button(this).apply { text = "保存" }
        save.setOnClickListener { save() }
        root.addView(save)

        val refresh = Button(this).apply { text = "刷新计数" }
        refresh.setOnClickListener { renderStats() }
        root.addView(refresh)

        val reset = Button(this).apply { text = "清零计数" }
        reset.setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage("确定把累计屏蔽数清零？")
                .setPositiveButton("清零") { _, _ ->
                    StatsStore.reset(this)
                    renderStats()
                    Toast.makeText(this, "已清零", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("取消", null)
                .show()
        }
        root.addView(reset)

        val openScope = Button(this).apply { text = "查看框架状态" }
        openScope.setOnClickListener { refreshStatus() }
        root.addView(openScope)

        refreshStatus()
        renderStats()
        bound = true
        renderSummary()
    }

    override fun onPause() {
        saveHandler.removeCallbacks(saveRunnable)
        if (bound) save(silent = true)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::statsView.isInitialized) renderStats()
    }

    private fun renderStats() {
        val stats = StatsStore.read(this)
        statsView.text = "累计屏蔽 ${stats.total} 条（国内 ${stats.cn} · 国际 ${stats.intl}）"
    }

    private fun refreshStatus() {
        val service = ServiceBridge.service
        val text = when {
            BuildConfig.FLAVOR == "legacy" ->
                "旧版框架（经典 Xposed API）：设置保存在本地，重启 B 站后生效，不需要服务连接。\n" +
                    "计数由 B 站进程通过广播上报。"
            service == null ->
                "未连接到 LSPosed 服务：设置只会写入本地。\n" +
                    "若使用 LSPosed 2.x，请确认模块已启用且已勾选作用域。"
            else ->
                "已连接：${service.frameworkName} ${service.frameworkVersion} / API ${service.apiVersion}\n" +
                    "作用域：${service.scope.joinToString(", ")}"
        }
        status.text = text
    }

    private fun save(silent: Boolean = false) {
        val editor = prefs.edit()
        fill(editor)
        editor.apply()

        val remote = ServiceBridge.service?.let { runCatching { it.getRemotePreferences(Prefs.REMOTE) }.getOrNull() }
        if (remote != null) {
            val remoteEditor = remote.edit()
            fill(remoteEditor)
            remoteEditor.apply()
        }
        renderSummary()
        if (!silent) Toast.makeText(this, "已保存，重启 B 站后生效", Toast.LENGTH_SHORT).show()
    }

    private fun scheduleSave() {
        if (!bound) return
        saveHandler.removeCallbacks(saveRunnable)
        saveHandler.postDelayed(saveRunnable, 300)
    }

    private fun renderSummary() {
        if (!::summaryView.isInitialized) return
        val presets = presetBoxes.filterValues { it.isChecked }.keys.joinToString(",").ifEmpty { "无" }
        val rules = ruleText.text.lines().count { it.isNotBlank() && !it.trim().startsWith("#") }
        summaryView.text = "当前：规则 ${onOff(ruleEnabled.isChecked)} · 评分 ${onOff(scoreEnabled.isChecked)} · " +
            "FP4 ${onOff(switches[Prefs.FP4]?.isChecked == true)} · 阈值 ${thresholdBar.progress + 40} · " +
            "预设 $presets · 自定义规则 $rules 条"
    }

    private fun onOff(value: Boolean): String = if (value) "开" else "关"

    private fun fill(editor: SharedPreferences.Editor) {
        editor.putBoolean(Prefs.RULE_ENABLED, ruleEnabled.isChecked)
        editor.putBoolean(Prefs.SCORE_ENABLED, scoreEnabled.isChecked)
        editor.putString(Prefs.RULE_TEXT, ruleText.text.toString())
        editor.putString(Prefs.EXCEPTION_TEXT, exceptionText.text.toString())
        editor.putInt(Prefs.THRESHOLD, thresholdBar.progress + 40)
        presetBoxes.forEach { (id, box) -> editor.putBoolean(Prefs.presetKey(id), box.isChecked) }
        switches.forEach { (key, view) -> editor.putBoolean(key, view.isChecked) }
    }

    // ---------------- 小工具 ----------------

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        textSize = 22f
        setPadding(0, 0, 0, dp(8))
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        setPadding(0, dp(24), 0, dp(8))
    }

    private fun subTitle(text: String) = TextView(this).apply {
        this.text = text
        textSize = 14f
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun hint(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setPadding(0, dp(4), 0, dp(8))
    }

    private fun switchRow(
        parent: LinearLayout,
        label: String,
        key: String,
        default: Boolean,
    ): SwitchCompat {
        val view = SwitchCompat(this).apply {
            text = label
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, _ -> scheduleSave() }
        }
        switches[key] = view
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
        return view
    }

    private fun editRow(
        parent: LinearLayout,
        label: String,
        value: String,
        hintText: String,
        multiline: Boolean,
    ): EditText {
        parent.addView(subTitle(label))
        val edit = EditText(this).apply {
            setText(value)
            hint = hintText
            if (multiline) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 3
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) = scheduleSave()
            })
        }
        parent.addView(edit, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        return edit
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
