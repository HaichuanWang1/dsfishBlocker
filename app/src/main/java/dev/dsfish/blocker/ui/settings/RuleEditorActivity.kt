package dev.dsfish.blocker.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.dsfish.blocker.R
import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode
import dev.dsfish.blocker.core.VerdictSource
import dev.dsfish.blocker.core.rule.RuleParser
import dev.dsfish.blocker.databinding.ActivityRuleEditorBinding

/**
 * 规则 / UID 名单的全屏编辑器。边输边校验；返回时若有改动会确认一次。
 */
class RuleEditorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRuleEditorBinding

    private val key: String get() = intent.getStringExtra(EXTRA_KEY).orEmpty()
    private val isRules: Boolean get() = intent.getStringExtra(EXTRA_KIND) == KIND_RULES
    private val mode: RuleMode
        get() = runCatching {
            RuleMode.valueOf(intent.getStringExtra(EXTRA_MODE).orEmpty())
        }.getOrDefault(RuleMode.KEYWORD)
    private val field: MatchField
        get() = runCatching {
            MatchField.valueOf(intent.getStringExtra(EXTRA_FIELD).orEmpty())
        }.getOrDefault(MatchField.ANY)

    private var original: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivityRuleEditorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        original = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        binding.toolbar.title = intent.getStringExtra(EXTRA_TITLE)
        binding.description.text = intent.getStringExtra(EXTRA_DESCRIPTION)
        binding.inputLayout.hint = if (isRules) "一行一条" else "一行一个 UID"
        binding.input.setText(original)

        setupWindow()
        setupToolbar()
        setupSuggestions()

        binding.input.doAfterTextChanged { validate() }
        validate()

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = confirmDiscard()
            },
        )

        binding.input.post {
            binding.input.requestFocus()
            WindowCompat.getInsetsController(window, binding.input)
                ?.show(WindowInsetsCompat.Type.ime())
        }
    }

    private fun setupWindow() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            binding.appBar.updatePadding(top = bars.top)
            binding.content.updatePadding(bottom = maxOf(bars.bottom, ime) + dp(12))
            insets
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener { confirmDiscard() }
        binding.toolbar.inflateMenu(R.menu.menu_editor)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_save -> {
                    save()
                    true
                }
                R.id.action_clear -> {
                    binding.input.setText("")
                    true
                }
                else -> false
            }
        }
    }

    private fun setupSuggestions() {
        if (!isRules) {
            binding.suggestionLabel.visibility = View.GONE
            binding.suggestions.visibility = View.GONE
            return
        }
        val samples = if (mode == RuleMode.REGEX) {
            listOf("""text:re:^\d+[.、]\s""", """name:re:鱼|鲸""", "# 注释")
        } else {
            listOf("肥鱼", "name:鲸", "text:本鲸", "# 注释")
        }
        val inflater = LayoutInflater.from(this)
        samples.forEach { sample ->
            val chip = inflater.inflate(R.layout.chip_suggestion, binding.suggestions, false) as Chip
            chip.text = sample
            chip.setOnClickListener { append(sample) }
            binding.suggestions.addView(chip)
        }
    }

    private fun append(sample: String) {
        val current = binding.input.text?.toString().orEmpty()
        val prefix = if (current.isEmpty() || current.endsWith("\n")) current else "$current\n"
        binding.input.setText(prefix + sample)
        binding.input.setSelection(binding.input.text?.length ?: 0)
    }

    private fun validate() {
        val text = binding.input.text?.toString().orEmpty()
        if (isRules) {
            val parsed = RuleParser.parse(text, mode, field, VerdictSource.RULE, "editor")
            when {
                parsed.errors.isNotEmpty() -> show(
                    parsed.errors.take(2).joinToString("\n") +
                        if (parsed.errors.size > 2) "\n…还有 ${parsed.errors.size - 2} 条" else "",
                    error = true,
                )

                parsed.rules.isEmpty() -> show("还没有有效规则。空行和 # 注释会被忽略。", error = false)
                else -> show("${parsed.rules.size} 条规则，语法正常。", error = false)
            }
        } else {
            val tokens = text.split(',', ' ', '\n', '\t').map { it.trim() }.filter { it.isNotEmpty() }
            val bad = tokens.filter { it.toLongOrNull() == null }
            when {
                bad.isNotEmpty() -> show(
                    "不是有效 UID：${bad.take(3).joinToString("、")}" +
                        if (bad.size > 3) " 等 ${bad.size} 个" else "",
                    error = true,
                )

                tokens.isEmpty() -> show("还没有填 UID。", error = false)
                else -> show("${tokens.toSet().size} 个 UID，格式正常。", error = false)
            }
        }
    }

    private fun show(message: String, error: Boolean) {
        binding.validation.visibility = View.VISIBLE
        binding.validation.text = message
        val attr = if (error) {
            com.google.android.material.R.attr.colorError
        } else {
            com.google.android.material.R.attr.colorOnSurfaceVariant
        }
        binding.validation.setTextColor(MaterialColors.getColor(binding.validation, attr))
    }

    private fun save() {
        val data = Intent()
            .putExtra(EXTRA_KEY, key)
            .putExtra(EXTRA_TEXT, binding.input.text?.toString().orEmpty())
        setResult(RESULT_OK, data)
        finish()
    }

    private fun confirmDiscard() {
        if (binding.input.text?.toString().orEmpty() == original) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("放弃这次修改？")
            .setMessage("改动还没有保存。")
            .setPositiveButton("放弃") { _, _ -> finish() }
            .setNegativeButton("继续编辑", null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_KEY = "key"
        const val EXTRA_TEXT = "text"

        private const val EXTRA_TITLE = "title"
        private const val EXTRA_DESCRIPTION = "description"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_FIELD = "field"

        const val KIND_RULES = "rules"
        const val KIND_MIDS = "mids"

        fun intent(
            context: Context,
            key: String,
            title: String,
            description: String,
            text: String,
            kind: String,
            mode: RuleMode,
            field: MatchField,
        ): Intent = Intent(context, RuleEditorActivity::class.java).apply {
            putExtra(EXTRA_KEY, key)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_DESCRIPTION, description)
            putExtra(EXTRA_TEXT, text)
            putExtra(EXTRA_KIND, kind)
            putExtra(EXTRA_MODE, mode.name)
            putExtra(EXTRA_FIELD, field.name)
        }
    }
}
