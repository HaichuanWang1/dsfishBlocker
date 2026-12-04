package dev.dsfish.blocker.xposed

import android.content.SharedPreferences
import dev.dsfish.blocker.core.FastPathConfig
import dev.dsfish.blocker.core.FilterConfig
import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode
import dev.dsfish.blocker.core.rule.BuiltinPresets

object Prefs {
    const val TAG = "DSFish"
    const val REMOTE = "dafeiyu"
    const val LOCAL = "dafeiyu_conf"

    const val RULE_ENABLED = "rule_enabled"
    const val SCORE_ENABLED = "score_enabled"
    const val RULE_TEXT = "rule_text"
    const val EXCEPTION_TEXT = "exception_text"
    const val RULE_MODE = "rule_mode"
    const val DEFAULT_FIELD = "default_field"

    const val THRESHOLD = "threshold"
    const val FP1 = "fp1"
    const val FP2 = "fp2"
    const val FP3 = "fp3"
    const val FP4 = "fp4"

    const val PROTECT_LEVEL5 = "protect_level5"
    const val PROTECT_OFFICIAL = "protect_official"
    const val PROTECT_UP = "protect_up"
    const val RULE_HONORS_GUARDS = "rule_honors_guards"
    const val KEEP_PINNED = "keep_pinned"
    const val MAX_DROP_RATIO = "max_drop_ratio"
    const val MARK_ONLY = "mark_only"

    const val WHITELIST = "whitelist"
    const val BLOCKLIST = "blocklist"

    fun presetKey(id: String) = "preset_$id"

    fun read(sp: SharedPreferences?): FilterConfig {
        // 旧框架下 XSharedPreferences 可能读不到（未声明 xposedsharedprefs 等），
        // 这时退回默认配置，而不是把所有预设都当成关闭。
        if (sp == null) return FilterConfig()

        val presets = BuiltinPresets.list.mapNotNull { preset ->
            if (sp.getBoolean(presetKey(preset.id), preset.defaultEnabled)) preset.id else null
        }.toSet()

        return FilterConfig(
            ruleEnabled = sp?.getBoolean(RULE_ENABLED, true) ?: true,
            ruleText = sp?.getString(RULE_TEXT, "").orEmpty(),
            exceptionText = sp?.getString(EXCEPTION_TEXT, "").orEmpty(),
            ruleMode = if (sp?.getString(RULE_MODE, "KEYWORD") == "REGEX") RuleMode.REGEX else RuleMode.KEYWORD,
            defaultField = parseField(sp?.getString(DEFAULT_FIELD, "ANY").orEmpty()),
            presetIds = presets,
            scoreEnabled = sp?.getBoolean(SCORE_ENABLED, true) ?: true,
            fastPath = FastPathConfig(
                fp1NameFish = sp?.getBoolean(FP1, true) ?: true,
                fp2NameFishWithAt = sp?.getBoolean(FP2, true) ?: true,
                fp3Summon = sp?.getBoolean(FP3, true) ?: true,
                fp4AnyAt = sp?.getBoolean(FP4, false) ?: false,
            ),
            threshold = sp?.getInt(THRESHOLD, 60) ?: 60,
            protectLevel5 = sp?.getBoolean(PROTECT_LEVEL5, true) ?: true,
            protectOfficial = sp?.getBoolean(PROTECT_OFFICIAL, true) ?: true,
            protectUp = sp?.getBoolean(PROTECT_UP, true) ?: true,
            ruleHonorsGuards = sp?.getBoolean(RULE_HONORS_GUARDS, false) ?: false,
            keepPinned = sp?.getBoolean(KEEP_PINNED, true) ?: true,
            maxAutoDropRatio = (sp?.getFloat(MAX_DROP_RATIO, 0.6f) ?: 0.6f).toDouble(),
            markOnly = sp?.getBoolean(MARK_ONLY, false) ?: false,
            whitelist = parseMids(sp?.getString(WHITELIST, "")),
            blocklist = parseMids(sp?.getString(BLOCKLIST, "")),
        )
    }

    fun parseMids(raw: String?): Set<Long> =
        raw.orEmpty().split(',', ' ', '\n')
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()

    /** 与 [read] 对称：设置页只改一份 FilterConfig，写回时统一落到 SharedPreferences。 */
    fun write(editor: SharedPreferences.Editor, config: FilterConfig) {
        editor.putBoolean(RULE_ENABLED, config.ruleEnabled)
        editor.putBoolean(SCORE_ENABLED, config.scoreEnabled)
        editor.putString(RULE_TEXT, config.ruleText)
        editor.putString(EXCEPTION_TEXT, config.exceptionText)
        editor.putString(RULE_MODE, config.ruleMode.name)
        editor.putString(DEFAULT_FIELD, config.defaultField.name)

        editor.putInt(THRESHOLD, config.threshold)
        editor.putBoolean(FP1, config.fastPath.fp1NameFish)
        editor.putBoolean(FP2, config.fastPath.fp2NameFishWithAt)
        editor.putBoolean(FP3, config.fastPath.fp3Summon)
        editor.putBoolean(FP4, config.fastPath.fp4AnyAt)

        editor.putBoolean(PROTECT_LEVEL5, config.protectLevel5)
        editor.putBoolean(PROTECT_OFFICIAL, config.protectOfficial)
        editor.putBoolean(PROTECT_UP, config.protectUp)
        editor.putBoolean(RULE_HONORS_GUARDS, config.ruleHonorsGuards)
        editor.putBoolean(KEEP_PINNED, config.keepPinned)
        editor.putFloat(MAX_DROP_RATIO, config.maxAutoDropRatio.toFloat())
        editor.putBoolean(MARK_ONLY, config.markOnly)

        editor.putString(WHITELIST, config.whitelist.joinToString(","))
        editor.putString(BLOCKLIST, config.blocklist.joinToString(","))

        BuiltinPresets.list.forEach { preset ->
            editor.putBoolean(presetKey(preset.id), preset.id in config.presetIds)
        }
    }

    fun parseField(raw: String): MatchField = when (raw.uppercase()) {
        "NAME" -> MatchField.NAME
        "TEXT" -> MatchField.TEXT
        "AT" -> MatchField.AT
        "MID" -> MatchField.MID
        else -> MatchField.ANY
    }
}
