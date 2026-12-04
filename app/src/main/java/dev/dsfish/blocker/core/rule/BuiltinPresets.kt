package dev.dsfish.blocker.core.rule

import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode

/**
 * 内置预设。放在 Kotlin 里而不是 assets：模块进程读不到模块 APK 的 assets，
 * 而宿主进程里的钩子需要同一份数据。
 */
object BuiltinPresets {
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
    )

    val defaultIds: Set<String> = list.filter { it.defaultEnabled }.map { it.id }.toSet()
}
