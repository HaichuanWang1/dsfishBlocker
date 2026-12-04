package dev.dsfish.blocker.core.score

import dev.dsfish.blocker.core.CommentView
import dev.dsfish.blocker.core.Reason
import dev.dsfish.blocker.core.TextNorm
import dev.dsfish.blocker.core.VerdictSource

class FishScorer {
    /** 账号维度：昵称 + 等级 + 认证 + 大会员，上限 55。 */
    fun scoreAccount(view: CommentView): Pair<Int, List<Reason>> {
        val name = TextNorm.normalize(view.name)
        var total = 0
        val reasons = ArrayList<Reason>()

        val (nameScore, nameReasons) = FishRules.apply(name, FishRules.NAME, VerdictSource.SCORE)
        if (nameScore > 0) {
            total += minOf(55, nameScore)
            reasons.addAll(nameReasons)
        }

        when {
            view.level <= 2 -> {
                total += 14
                reasons.add(Reason(VerdictSource.SCORE, "level", "Lv${view.level} 新号", 14))
            }
            view.level == 3 -> {
                total += 6
                reasons.add(Reason(VerdictSource.SCORE, "level", "Lv3 小号", 6))
            }
            view.level >= 6 -> {
                total -= 10
                reasons.add(Reason(VerdictSource.SCORE, "level", "Lv6 老用户", -10))
            }
        }

        if (view.isOfficial) {
            total -= 25
            reasons.add(Reason(VerdictSource.SCORE, "verify", "有官方认证", -25))
        }

        if (view.vipStatus > 0) {
            total -= 6
            reasons.add(Reason(VerdictSource.SCORE, "vip", "开着大会员", -6))
        }

        return total to reasons
    }

    /** 正文维度：最高取 75，含「@ 的是主人」、鱼八股与长度修正。 */
    fun scoreText(view: CommentView): Pair<Int, List<Reason>> {
        val text = TextNorm.normalize(view.message)
        val (raw, rawReasons) = FishRules.apply(text, FishRules.TEXT, VerdictSource.SCORE)
        val humanLike = FishRules.HUMAN.any { it.regex.containsMatchIn(text) }
        val (yubagu, yubaguReasons) = Yubagu.score(text, humanLike)

        val reasons = ArrayList<Reason>(rawReasons.size + yubaguReasons.size + 4)
        reasons.addAll(rawReasons)
        reasons.addAll(yubaguReasons)
        var total = raw + yubagu

        if (mentionsOwner(view)) {
            total += 25
            reasons.add(Reason(VerdictSource.SCORE, "owner", "@ 的是自己的主人（昵称同款）", 25))
        }

        val length = text.replace(Regex("""\[[^\]]{1,12}]"""), "").length
        when {
            length > 150 -> {
                total += 8
                reasons.add(Reason(VerdictSource.SCORE, "length", "一口气写了 $length 字小作文", 8))
            }
            length > 70 -> {
                total += 4
                reasons.add(Reason(VerdictSource.SCORE, "length", "评论偏长且工整", 4))
            }
        }

        // 真人信号是负分。即使鱼八股把分数抬过了 40，也要把负分算进去，
        // 否则「笑死，他又来这套」这种嘲讽会被文风分误伤。
        if (total < 40 || humanLike) {
            val (human, humanReasons) = FishRules.apply(text, FishRules.HUMAN, VerdictSource.SCORE)
            total += human
            reasons.addAll(humanReasons)
        }

        return total.coerceIn(-20, 75) to reasons
    }

    /**
     * 大肥鱼会 @ 自己「主人」，而主人昵称通常和鱼的昵称共享一段核心词
     * （例如「某某的鲸鱼娘」@「某某」）。
     */
    fun mentionsOwner(view: CommentView): Boolean {
        if (view.atNames.isEmpty() || view.name.isBlank()) return false
        val core = view.name.replace(FILLER, "")
        if (core.isEmpty()) return false
        return view.atNames.any { mention ->
            val at = TextNorm.normalize(mention)
            if (at.isEmpty()) return@any false
            if (at == TextNorm.normalize(view.name)) return@any true
            if (core.length >= 2) {
                (0..core.length - 2).any { i -> at.contains(core.substring(i, i + 2)) }
            } else {
                at.contains(core)
            }
        }
    }

    private companion object {
        val FILLER = Regex("""的|の|家|大|小|肥|鱼|鲸|娘|蓝色|蓝|白饭|吃|爱|不|是|之|[\s_\-—·・.\d]""")
    }
}
