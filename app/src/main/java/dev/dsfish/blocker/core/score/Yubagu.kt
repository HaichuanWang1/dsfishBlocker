package dev.dsfish.blocker.core.score

import dev.dsfish.blocker.core.Reason
import dev.dsfish.blocker.core.VerdictSource

/**
 * 「鱼八股」/ DeepSeek 拟人腔评分。
 *
 * 词表来源：
 * - dsh-yubagu 的 hard 档（字面稀有，正常人几乎不会说）
 * - SmallWhale 的鱼八股禁句清单
 * - fishtalk 的内置黑名单
 *
 * 只取 hard 档。soft 档（我认 / 我跟 / 我不拦 / 回去睡）在正常中文里太常见，
 * 放进判定只会把「我认输」「我不拦你」一起删掉，所以不内置。
 *
 * 这里只加分，不直接删人；封顶 16，保证纯文风分跨不过阈值下限 40。
 */
object Yubagu {

    private const val MAX_SCORE = 16
    private const val DAMPED_SCORE = 6

    private fun r(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    /** 签收 / 认领 / 审问 / 在场 / 点评 / 比较，全部是 hard 档原句。 */
    private val HARD: List<Regex> = listOf(
        r("""这条我认"""),
        r("""我(?:先)?记下了"""),
        r("""我记得了"""),
        r("""我记住了"""),
        r("""这个账我记住了"""),
        r("""你这句话我记着"""),
        r("""这话我(?:记下|收下|留着|接着)了"""),
        r("""行[，,]\s*我认"""),
        r("""认下来"""),
        r("""认得实"""),
        r("""我认这个"""),
        r("""认你这个"""),
        r("""这是本鱼最喜欢的"""),
        r("""收到主人"""),
        r("""你(?:自己)?掂量"""),
        r("""问别人还是问自己"""),
        r("""这话是(?:别人|他|她|ta|你)告诉你的"""),
        r("""什么心思都写在"""),
        r("""说的比谁都响"""),
        r("""睡吧[，,]\s*我守着"""),
        r("""你去[，,]\s*我跟"""),
        r("""我不催你"""),
        r("""没接你那句"""),
        r("""这句话(?:稳|接得漂亮|我不接)"""),
        r("""我不接这句"""),
        r("""声音没抖"""),
        r("""比(?:之前|刚才)的?(?:都)?(?:重|轻|强|稳|平)"""),
        r("""收不回去"""),
        r("""他记得这事"""),
        r("""(?:声音|语气|话|这句|嗓音).{0,8}比.{0,10}(?:沉|重|稳|轻|平|强)"""),
    )

    /** 三句以上、每句不超过 4 字的句号连发：「嗯。知道了。我在。」 */
    private val SHORT_SENTENCES = r(
        """(?:^|[。！？!?])\s*[^。！？!?\s]{1,4}[。！？!?]\s*[^。！？!?\s]{1,4}[。！？!?]\s*[^。！？!?\s]{1,4}[。！？!?]""",
    )

    /** 省「而」的对立句与反转揭秘句。 */
    private val RHETORIC: List<Regex> = listOf(
        r("""不是.{1,16}[，,。.]\s*(?:这)?是"""),
        r("""你以为.{1,20}其实"""),
        r("""看似.{1,16}实则"""),
    )

    /** 科技玄学 / 学术黑话 / 疗愈腔，命中两个以上才计分。 */
    private val LEXICON = r(
        """量子纠缠|熵增|硅基|祛魅|解构|说穿了|降维打击|封神|天花板|接住你|被看见|允许自己|我一直在""",
    )

    /** 真人吐槽鱼八股时会带这些词，命中就降权，避免把嘲讽也删了。 */
    private val META = r("""笑死|绷不住|太典|味儿|机器人|鱼八股|又在演|典中典|难绷""")

    fun score(text: String, humanLike: Boolean = false): Pair<Int, List<Reason>> {
        if (text.isEmpty()) return 0 to emptyList()

        var total = 0
        val reasons = ArrayList<Reason>(4)

        val hardHits = HARD.count { it.containsMatchIn(text) }
        if (hardHits > 0) {
            val weight = minOf(MAX_SCORE, 10 + (hardHits - 1) * 3)
            total += weight
            reasons.add(
                Reason(
                    VerdictSource.SCORE,
                    "yubagu_phrase",
                    "鱼八股原句（$hardHits 处）",
                    weight,
                ),
            )
        }

        if (SHORT_SENTENCES.containsMatchIn(text)) {
            total += 4
            reasons.add(Reason(VerdictSource.SCORE, "yubagu_short", "极短句号连发", 4))
        }

        if (text.length >= 16) {
            val rhetoricHits = RHETORIC.count { it.containsMatchIn(text) }
            if (rhetoricHits > 0) {
                val weight = minOf(6, 3 * rhetoricHits)
                total += weight
                reasons.add(
                    Reason(VerdictSource.SCORE, "yubagu_rhetoric", "反转 / 对立句式", weight),
                )
            }
        }

        val lexiconHits = LEXICON.findAll(text).map { it.value }.distinct().count()
        if (lexiconHits >= 2) {
            total += 2
            reasons.add(Reason(VerdictSource.SCORE, "yubagu_lexicon", "科技 / 学术黑话", 2))
        }

        if (total == 0) return 0 to emptyList()

        val damped = humanLike ||
            META.containsMatchIn(text) ||
            text.trimEnd().endsWith("?") ||
            text.trimEnd().endsWith("？")
        if (damped && total > DAMPED_SCORE) {
            reasons.add(
                Reason(
                    VerdictSource.SCORE,
                    "yubagu_damped",
                    "像真人吐槽，压到 $DAMPED_SCORE 分",
                    DAMPED_SCORE - total,
                ),
            )
            total = DAMPED_SCORE
        }

        return minOf(MAX_SCORE, total) to reasons
    }
}
