package dev.dsfish.blocker.core.score

import dev.dsfish.blocker.core.CommentView
import dev.dsfish.blocker.core.FastPathConfig
import dev.dsfish.blocker.core.Reason
import dev.dsfish.blocker.core.TextNorm
import dev.dsfish.blocker.core.Verdict
import dev.dsfish.blocker.core.VerdictSource

/**
 * 直判通道：不做加权，命中即删。
 *
 * FP1/FP2/FP3 是默认档，准确率优先；FP4「正文只要出现 @ 就删」误伤面很大，
 * 默认关闭，由设置页显式开启。
 */
class FastPath(private val config: FastPathConfig) {
    fun evaluate(
        view: CommentView,
        knownFishNames: Set<String> = emptySet(),
        blockedMids: Set<Long> = emptySet(),
    ): Verdict? {
        val name = TextNorm.normalize(view.name)
        val text = TextNorm.normalize(view.message)

        if (config.fp1NameFish && STRONG_NAME.containsMatchIn(name)) {
            return verdict("fp1", "昵称直接命中大肥鱼身份词", name)
        }

        val nameLooksFishy = name.contains("鱼") || name.contains("鲸")
        if (config.fp2NameFishWithAt && nameLooksFishy && text.contains("@")) {
            return verdict("fp2", "昵称含鱼/鲸，正文含 @", name)
        }

        if (config.fp3Summon) {
            evaluateSummon(view, knownFishNames, blockedMids)?.let { return it }
        }

        if (config.fp4AnyAt && text.contains("@")) {
            return verdict("fp4", "正文含 @（激进档）", name)
        }

        return null
    }

    /**
     * 只跑 FP3。召唤评论的主体通常是真人，所以它不受「等级/认证」保护约束，
     * 但调用方仍应保留 UP 主与白名单的豁免。
     */
    fun evaluateSummon(
        view: CommentView,
        knownFishNames: Set<String>,
        blockedMids: Set<Long>,
    ): Verdict? {
        if (!config.fp3Summon) return null
        val hitMid = view.atMids.any { it in blockedMids }
        val hitName = view.atNames.any { TextNorm.normalize(it) in knownFishNames }
        if (!hitMid && !hitName) return null
        return verdict("fp3", "评论 @ 了已判定的大肥鱼 / 黑名单账号", TextNorm.normalize(view.name))
    }

    private fun verdict(id: String, detail: String, hit: String) = Verdict(
        drop = true,
        source = VerdictSource.FASTPATH,
        reasons = listOf(Reason(VerdictSource.FASTPATH, id, detail, 0)),
    )

    private companion object {
        val STRONG_NAME = Regex("""肥鱼|大肥鱼|小肥鱼|鲸鱼娘|鲸娘|肥鲸|本鲸""")
    }
}
