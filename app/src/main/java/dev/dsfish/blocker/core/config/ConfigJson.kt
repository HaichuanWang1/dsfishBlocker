package dev.dsfish.blocker.core.config

import dev.dsfish.blocker.core.FastPathConfig
import dev.dsfish.blocker.core.FilterConfig
import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * FilterConfig 的跨进程传输格式。
 *
 * 旧框架下 XSharedPreferences 不保证可读，所以配置通过有序广播以 JSON 拉取。
 * 带 version 字段，未知字段忽略，解析失败返回 null 由调用方回退默认值。
 */
object ConfigJson {
    const val VERSION = 1

    fun encode(config: FilterConfig): String {
        val o = JSONObject()
        o.put("v", VERSION)
        o.put("ruleEnabled", config.ruleEnabled)
        o.put("scoreEnabled", config.scoreEnabled)
        o.put("ruleText", config.ruleText)
        o.put("exceptionText", config.exceptionText)
        o.put("ruleMode", config.ruleMode.name)
        o.put("defaultField", config.defaultField.name)
        o.put("presetIds", JSONArray(config.presetIds.toList()))
        o.put("fp1", config.fastPath.fp1NameFish)
        o.put("fp2", config.fastPath.fp2NameFishWithAt)
        o.put("fp3", config.fastPath.fp3Summon)
        o.put("fp4", config.fastPath.fp4AnyAt)
        o.put("threshold", config.threshold)
        o.put("protectLevel5", config.protectLevel5)
        o.put("protectOfficial", config.protectOfficial)
        o.put("protectUp", config.protectUp)
        o.put("ruleHonorsGuards", config.ruleHonorsGuards)
        o.put("keepPinned", config.keepPinned)
        o.put("maxAutoDropRatio", config.maxAutoDropRatio)
        o.put("markOnly", config.markOnly)
        o.put("whitelist", JSONArray(config.whitelist.toList()))
        o.put("blocklist", JSONArray(config.blocklist.toList()))
        return o.toString()
    }

    fun decode(json: String): FilterConfig? = runCatching {
        val o = JSONObject(json)
        if (o.optInt("v", 0) <= 0) return null
        val d = FilterConfig()
        FilterConfig(
            ruleEnabled = o.optBoolean("ruleEnabled", d.ruleEnabled),
            ruleText = o.optString("ruleText", d.ruleText),
            exceptionText = o.optString("exceptionText", d.exceptionText),
            ruleMode = if (o.optString("ruleMode", "KEYWORD").equals("REGEX", true)) {
                RuleMode.REGEX
            } else {
                RuleMode.KEYWORD
            },
            defaultField = parseField(o.optString("defaultField", d.defaultField.name)),
            presetIds = o.optJSONArray("presetIds")?.toStringSet() ?: d.presetIds,
            scoreEnabled = o.optBoolean("scoreEnabled", d.scoreEnabled),
            fastPath = FastPathConfig(
                fp1NameFish = o.optBoolean("fp1", d.fastPath.fp1NameFish),
                fp2NameFishWithAt = o.optBoolean("fp2", d.fastPath.fp2NameFishWithAt),
                fp3Summon = o.optBoolean("fp3", d.fastPath.fp3Summon),
                fp4AnyAt = o.optBoolean("fp4", d.fastPath.fp4AnyAt),
            ),
            threshold = o.optInt("threshold", d.threshold),
            protectLevel5 = o.optBoolean("protectLevel5", d.protectLevel5),
            protectOfficial = o.optBoolean("protectOfficial", d.protectOfficial),
            protectUp = o.optBoolean("protectUp", d.protectUp),
            ruleHonorsGuards = o.optBoolean("ruleHonorsGuards", d.ruleHonorsGuards),
            keepPinned = o.optBoolean("keepPinned", d.keepPinned),
            maxAutoDropRatio = o.optDouble("maxAutoDropRatio", d.maxAutoDropRatio),
            markOnly = o.optBoolean("markOnly", d.markOnly),
            whitelist = o.optJSONArray("whitelist")?.toLongSet() ?: d.whitelist,
            blocklist = o.optJSONArray("blocklist")?.toLongSet() ?: d.blocklist,
        )
    }.getOrNull()

    private fun parseField(raw: String): MatchField = runCatching {
        MatchField.valueOf(raw.uppercase())
    }.getOrDefault(MatchField.ANY)

    private fun JSONArray.toStringSet(): Set<String> =
        (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }.toSet()

    private fun JSONArray.toLongSet(): Set<Long> =
        (0 until length()).mapNotNull { optLong(it).takeIf { v -> v > 0 } }.toSet()
}
