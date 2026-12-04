package dev.dsfish.blocker.core.rule

import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode
import dev.dsfish.blocker.core.TextNorm
import dev.dsfish.blocker.core.VerdictSource
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

data class ParseResult(
    val rules: List<Rule>,
    val errors: List<String>,
)

/**
 * 自定义规则语法：
 * ```
 * # 注释
 * 肥鱼                      // 按默认匹配面 + 默认模式
 * name:鲸                  // 只看昵称
 * text:/^\d+[.、]\s/       // 显式正则
 * kw:本鲸                  // 显式关键词
 * mid:12345678             // 精确 UID
 * ```
 * 前缀顺序任意、可组合；正则长度上限 200，编译失败只跳过这一条。
 */
object RuleParser {
    private const val MAX_PATTERN_LENGTH = 200

    private val FIELD_PREFIX = Regex("^(name|text|at|mid|any)\\s*:\\s*", RegexOption.IGNORE_CASE)
    private val MODE_PREFIX = Regex("^(re|regex|kw|keyword)\\s*:\\s*", RegexOption.IGNORE_CASE)

    fun parse(
        text: String,
        mode: RuleMode,
        defaultField: MatchField,
        source: VerdictSource,
        idPrefix: String,
    ): ParseResult {
        val rules = ArrayList<Rule>()
        val errors = ArrayList<String>()
        var index = 0

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach

            var body = line
            var field = defaultField
            var ruleMode = mode

            var stripped = true
            while (stripped) {
                stripped = false
                FIELD_PREFIX.find(body)?.let { m ->
                    if (m.range.first == 0) {
                        field = parseField(m.groupValues[1])
                        body = body.substring(m.range.last + 1).trimStart()
                        stripped = true
                    }
                }
                MODE_PREFIX.find(body)?.let { m ->
                    if (m.range.first == 0) {
                        ruleMode = parseMode(m.groupValues[1])
                        body = body.substring(m.range.last + 1).trimStart()
                        stripped = true
                    }
                }
            }

            if (body.isEmpty()) {
                errors.add("第 ${index + 1} 行：规则为空")
                index++
                return@forEach
            }

            val id = "$idPrefix#${index + 1}"
            val matcher = when (ruleMode) {
                RuleMode.KEYWORD -> Matcher.Keyword(TextNorm.normalize(body))
                RuleMode.REGEX -> {
                    if (body.length > MAX_PATTERN_LENGTH) {
                        errors.add("第 ${index + 1} 行：正则超过 $MAX_PATTERN_LENGTH 字符，已跳过")
                        index++
                        return@forEach
                    }
                    try {
                        Matcher.RegexMatcher(
                            Pattern.compile(
                                body,
                                Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE or Pattern.MULTILINE,
                            ),
                            body,
                        )
                    } catch (e: PatternSyntaxException) {
                        errors.add("第 ${index + 1} 行：正则不合法（${e.description}），已跳过")
                        index++
                        return@forEach
                    }
                }
            }

            rules.add(
                Rule(
                    id = id,
                    fields = setOf(field),
                    matcher = matcher,
                    source = source,
                    label = "第 ${index + 1} 行：$body",
                ),
            )
            index++
        }

        return ParseResult(rules, errors)
    }

    private fun parseField(raw: String): MatchField = when (raw.lowercase()) {
        "name" -> MatchField.NAME
        "text" -> MatchField.TEXT
        "at" -> MatchField.AT
        "mid" -> MatchField.MID
        else -> MatchField.ANY
    }

    private fun parseMode(raw: String): RuleMode =
        if (raw.lowercase().startsWith("re")) RuleMode.REGEX else RuleMode.KEYWORD
}
