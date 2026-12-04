package dev.dsfish.blocker.core.rule

import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode

/**
 * 内置预设。放在 Kotlin 里而不是 assets：模块进程读不到模块 APK 的 assets，
 * 而宿主进程里的钩子需要同一份数据。
 */
object BuiltinPresets {

    /** 「鱼八股」四条规则的 id，设置页的一键开关会整组切换。 */
    val yubaguIds: Set<String> = setOf("p5", "p6", "p7", "p8")

    /**
     * 真人吐槽鱼八股时常用「笑死 / 太典 / 味儿 / 机器人」，
     * 命中这些词的评论不参与鱼八股预设的删除。
     */
    private const val META_GUARD =
        "(?s)^(?!.*(?:笑死|绷不住|太典|味儿|机器人|鱼八股|又在演))"

    private fun fish(body: String): String = META_GUARD + body

    val list: List<Preset> = listOf(
        Preset(
            id = "p1",
            name = "大肥鱼身份词",
            desc = "昵称或正文里直接写着肥鱼 / 鲸鱼娘 / 本鲸",
            defaultEnabled = true,
            fields = setOf(MatchField.NAME, MatchField.TEXT),
            mode = RuleMode.KEYWORD,
            patterns = listOf("肥鱼", "大肥鱼", "小肥鱼", "鲸鱼娘", "鲸娘", "本鲸", "肥鲸"),
        ),
        Preset(
            id = "p2",
            name = "AI 自曝话术",
            desc = "正文里承认自己是 AI / 大模型",
            defaultEnabled = false,
            fields = setOf(MatchField.TEXT),
            mode = RuleMode.REGEX,
            patterns = listOf(
                """作为(?:一[个名])?\s*AI""",
                """本\s*AI""",
                """语言模型""",
                """大模型""",
                """人工智能""",
            ),
        ),
        Preset(
            id = "p3",
            name = "召唤 / 汇报",
            desc = "@ 主人汇报、来打卡、替主人刷",
            defaultEnabled = false,
            fields = setOf(MatchField.TEXT),
            mode = RuleMode.REGEX,
            patterns = listOf(
                """@[^\s]{0,20}主人""",
                """来打卡""",
                """替(?:你|主人)(?:刷|看)""",
            ),
        ),
        Preset(
            id = "p4",
            name = "Markdown 残留",
            desc = "正文里没删干净的 Markdown 排版",
            defaultEnabled = false,
            fields = setOf(MatchField.TEXT),
            mode = RuleMode.REGEX,
            patterns = listOf(
                """\*\*[^*]+\*\*""",
                """^#{1,3}\s""",
                """^\d+[.、]\s""",
            ),
        ),

        // ---------------- 鱼八股 / DeepSeek 腔 ----------------
        Preset(
            id = "p5",
            name = "鱼八股 · 签收认领",
            desc = "「我记下了」「这话我收下了」「行，我认」——把听话当成交付",
            defaultEnabled = false,
            fields = setOf(MatchField.TEXT),
            mode = RuleMode.REGEX,
            patterns = listOf(
                fish(
                    """.*(?:这条我认|我(?:先)?记下了|我记得了|我记住了|这个账我记住了""" +
                        """|你这句话我记着|这话我(?:记下|收下|留着|接着)了|行[，,]\s*我认""" +
                        """|认下来|认得实|我认这个|认你这个|这是本鱼最喜欢的|收到主人)""",
                ),
            ),
        ),
        Preset(
            id = "p6",
            name = "鱼八股 · 审问在场",
            desc = "「你掂量」「问别人还是问自己」「睡吧，我守着」",
            defaultEnabled = false,
            fields = setOf(MatchField.TEXT),
            mode = RuleMode.REGEX,
            patterns = listOf(
                fish(
                    """.*(?:你(?:自己)?掂量|问别人还是问自己""" +
                        """|这话是(?:别人|他|她|ta|你)告诉你的|什么心思都写在|说的比谁都响""" +
                        """|睡吧[，,]\s*我守着|你去[，,]\s*我跟|我不催你|没接你那句)""",
                ),
            ),
        ),
        Preset(
            id = "p7",
            name = "鱼八股 · 点评比较",
            desc = "「这句话稳」「比刚才稳」「声音没抖」——给上一句打分",
            defaultEnabled = false,
            fields = setOf(MatchField.TEXT),
            mode = RuleMode.REGEX,
            patterns = listOf(
                fish(
                    """.*(?:这句话(?:稳|接得漂亮|我不接)|我不接这句|声音没抖""" +
                        """|比(?:之前|刚才)的?(?:都)?(?:重|轻|强|稳|平)|收不回去|他记得这事""" +
                        """|(?:声音|语气|话|这句|嗓音).{0,8}比.{0,10}(?:沉|重|稳|轻|平|强))""",
                ),
            ),
        ),
        Preset(
            id = "p8",
            name = "DeepSeek · 总结腔",
            desc = "「综上所述」+「首先 / 其次 / 最后」的八股总结",
            defaultEnabled = false,
            fields = setOf(MatchField.TEXT),
            mode = RuleMode.REGEX,
            patterns = listOf(
                fish(
                    """(?=.{24,})(?=.*(?:综上所述|总的来说|总而言之))""" +
                        """(?=.*(?:首先|其次|最后)).*""",
                ),
            ),
        ),
    )

    val defaultIds: Set<String> = list.filter { it.defaultEnabled }.map { it.id }.toSet()
}
