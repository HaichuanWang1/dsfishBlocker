package dev.dsfish.blocker.core.rule

import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode
import dev.dsfish.blocker.core.VerdictSource
import org.json.JSONArray
import org.json.JSONObject
import java.util.regex.Pattern

data class Preset(
    val id: String,
    val name: String,
    val desc: String,
    val defaultEnabled: Boolean,
    val fields: Set<MatchField>,
    val mode: RuleMode,
    val patterns: List<String>,
)

object PresetRepository {
    fun parse(json: String): List<Preset> {
        val root = JSONObject(json)
        val array: JSONArray = root.optJSONArray("presets") ?: return emptyList()
        val out = ArrayList<Preset>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val patterns = o.optJSONArray("patterns") ?: continue
            out.add(
                Preset(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    desc = o.optString("desc"),
                    defaultEnabled = o.optBoolean("defaultEnabled", false),
                    fields = parseFields(o.optJSONArray("fields")),
                    mode = if (o.optString("mode").equals("REGEX", true)) RuleMode.REGEX else RuleMode.KEYWORD,
                    patterns = (0 until patterns.length()).map { patterns.optString(it) },
                ),
            )
        }
        return out
    }

    fun rulesFor(presets: List<Preset>, enabledIds: Set<String>): List<Rule> {
        val out = ArrayList<Rule>()
        presets.filter { it.id in enabledIds }.forEach { preset ->
            preset.patterns.forEachIndexed { index, pattern ->
                val matcher = when (preset.mode) {
                    RuleMode.KEYWORD -> Matcher.Keyword(pattern)
                    RuleMode.REGEX -> {
                        val compiled = runCatching {
                            Pattern.compile(
                                pattern,
                                Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE or Pattern.MULTILINE,
                            )
                        }.getOrNull() ?: return@forEachIndexed
                        Matcher.RegexMatcher(compiled, pattern)
                    }
                }
                out.add(
                    Rule(
                        id = "${preset.id}#$index",
                        fields = preset.fields,
                        matcher = matcher,
                        source = VerdictSource.PRESET,
                        label = "${preset.name}：$pattern",
                    ),
                )
            }
        }
        return out
    }

    fun defaultEnabledIds(presets: List<Preset>): Set<String> =
        presets.filter { it.defaultEnabled }.map { it.id }.toSet()

    private fun parseFields(array: JSONArray?): Set<MatchField> {
        if (array == null) return setOf(MatchField.TEXT)
        val out = HashSet<MatchField>()
        for (i in 0 until array.length()) {
            when (array.optString(i).uppercase()) {
                "NAME" -> out.add(MatchField.NAME)
                "TEXT" -> out.add(MatchField.TEXT)
                "AT" -> out.add(MatchField.AT)
                "MID" -> out.add(MatchField.MID)
                "ANY" -> out.add(MatchField.ANY)
            }
        }
        return if (out.isEmpty()) setOf(MatchField.TEXT) else out
    }
}
