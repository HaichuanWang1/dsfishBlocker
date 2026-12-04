package dev.dsfish.blocker.core

/** 一条评论在过滤管线里的最小视图，与具体钩子链路无关。 */
data class CommentView(
    val rpid: Long = 0L,
    val mid: Long = 0L,
    val name: String = "",
    val level: Int = 0,
    val officialVerifyType: Int = -1,
    val vipStatus: Int = 0,
    val message: String = "",
    val atNames: List<String> = emptyList(),
    val atMids: List<Long> = emptyList(),
    val root: Long = 0L,
    val parent: Long = 0L,
    val isTop: Boolean = false,
) {
    val isReply: Boolean get() = root != 0L
    val isOfficial: Boolean get() = officialVerifyType == 0 || officialVerifyType == 1
}

data class BatchContext(
    val upMid: Long = 0L,
    val packageName: String = "",
    val scene: String = "video",
)

enum class MatchField { ANY, NAME, TEXT, AT, MID }

enum class RuleMode { KEYWORD, REGEX }

enum class VerdictSource { RULE, PRESET, FASTPATH, SCORE, MANUAL }

data class Reason(
    val source: VerdictSource,
    val id: String,
    val detail: String,
    val weight: Int = 0,
)

data class Verdict(
    val drop: Boolean,
    val source: VerdictSource? = null,
    val score: Int = 0,
    val reasons: List<Reason> = emptyList(),
)

data class FilterResult(
    /** markOnly 时这里仍然是全部评论。 */
    val kept: List<CommentView>,
    val dropped: List<Pair<CommentView, Verdict>>,
    /** 与输入列表一一对应的保留下标，方便钩子层按原对象重建列表。 */
    val keptIndices: List<Int> = emptyList(),
)

data class FastPathConfig(
    val fp1NameFish: Boolean = true,
    val fp2NameFishWithAt: Boolean = true,
    val fp3Summon: Boolean = true,
    val fp4AnyAt: Boolean = false,
)

data class FilterConfig(
    // A. 规则过滤
    val ruleEnabled: Boolean = true,
    val ruleText: String = "",
    val exceptionText: String = "",
    val ruleMode: RuleMode = RuleMode.KEYWORD,
    val defaultField: MatchField = MatchField.ANY,
    val presetIds: Set<String> = setOf("p1"),

    // B. 评分判定
    val scoreEnabled: Boolean = true,
    val fastPath: FastPathConfig = FastPathConfig(),
    val threshold: Int = 60,
    val protectLevel5: Boolean = true,
    val protectOfficial: Boolean = true,
    val protectUp: Boolean = true,
    val ruleHonorsGuards: Boolean = false,

    // 通用
    val keepPinned: Boolean = true,
    val maxAutoDropRatio: Double = 0.6,
    val markOnly: Boolean = false,
    val whitelist: Set<Long> = emptySet(),
    val blocklist: Set<Long> = emptySet(),
)
