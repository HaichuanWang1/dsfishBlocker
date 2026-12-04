package dev.dsfish.blocker.ui.settings

import dev.dsfish.blocker.BuildConfig
import dev.dsfish.blocker.R
import dev.dsfish.blocker.core.FilterConfig
import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.RuleMode
import dev.dsfish.blocker.core.VerdictSource
import dev.dsfish.blocker.core.rule.BuiltinPresets
import dev.dsfish.blocker.core.rule.RuleParser
import dev.dsfish.blocker.stats.StatsStore
import dev.dsfish.blocker.xposed.Prefs
import kotlin.math.roundToInt

data class StatusInfo(
    val title: String,
    val detail: String,
    val health: Health,
)

/**
 * 把当前配置翻译成列表。所有文案集中在这里，Activity 只管状态和持久化。
 */
object SettingsItems {

    const val PRESET_PREFIX = "preset:"

    const val ACTION_APPLY = "action:apply"
    const val ACTION_FRAMEWORK = "action:framework"
    const val ACTION_RESET_STATS = "action:reset_stats"
    const val ACTION_RESET_DEFAULTS = "action:reset_defaults"
    const val ACTION_YUBAGU = "action:yubagu"
    const val ACTION_ABOUT = "action:about"
    const val ACTION_REPO = "action:repo"

    const val REPO_URL = "https://github.com/HaichuanWang1/dsfishBlocker"

    fun build(
        state: FilterConfig,
        stats: StatsStore.Snapshot,
        status: StatusInfo,
    ): List<SettingItem> = buildList {
        add(SettingItem.Hero(stats.total, stats.cn, stats.intl, status.health, heroCaption(status.health)))
        add(SettingItem.Status(status.title, status.detail, status.health))

        // ---------------- 引擎 ----------------
        add(
            SettingItem.Section(
                title = "过滤引擎",
                subtitle = "两套可以同时开：先按规则删，剩下的再打分判断。",
                icon = R.drawable.ic_filter,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.RULE_ENABLED,
                title = "关键词 / 正则过滤",
                summary = "自己写词或正则，命中就删。删得准，但只认你写过的特征。",
                value = state.ruleEnabled,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.SCORE_ENABLED,
                title = "评分判定",
                summary = "按昵称、话术、刷屏、@ 等特征打分，过阈值才删。能抓到没写身份词的号。",
                value = state.scoreEnabled,
            ),
        )

        // ---------------- 规则 ----------------
        add(
            SettingItem.Section(
                title = "规则内容",
                subtitle = "规则比评分更确定，也更靠前执行。",
                icon = R.drawable.ic_list,
            ),
        )
        add(
            SettingItem.TextRow(
                key = Prefs.RULE_TEXT,
                title = "自定义规则",
                summary = "每行一条，# 开头是注释。支持 name: / text: / at: / mid: 前缀。",
                preview = rulePreview(state.ruleText, state),
            ),
        )
        add(
            SettingItem.Choice(
                key = Prefs.RULE_MODE,
                title = "规则写法",
                summary = "关键词是包含匹配；正则是 Java 正则，忽略大小写。",
                options = listOf(
                    SettingItem.ChipOption(RuleMode.KEYWORD.name, "关键词"),
                    SettingItem.ChipOption(RuleMode.REGEX.name, "正则"),
                ),
                selected = state.ruleMode.name,
            ),
        )
        add(
            SettingItem.Choice(
                key = Prefs.DEFAULT_FIELD,
                title = "默认匹配位置",
                summary = "规则没写前缀时，默认在哪些字段里找。",
                options = listOf(
                    SettingItem.ChipOption(MatchField.ANY.name, "全部"),
                    SettingItem.ChipOption(MatchField.NAME.name, "昵称"),
                    SettingItem.ChipOption(MatchField.TEXT.name, "正文"),
                    SettingItem.ChipOption(MatchField.AT.name, "@对象"),
                    SettingItem.ChipOption(MatchField.MID.name, "UID"),
                ),
                selected = state.defaultField.name,
            ),
        )
        add(
            SettingItem.TextRow(
                key = Prefs.EXCEPTION_TEXT,
                title = "例外名单",
                summary = "命中这里的评论一定保留，优先级高于所有规则。",
                preview = rulePreview(state.exceptionText, state),
            ),
        )

        // ---------------- 预设 ----------------
        add(
            SettingItem.Section(
                title = "内置预设",
                subtitle = "常见的大肥鱼特征，直接叠加在自定义规则上。",
                icon = R.drawable.ic_bolt,
            ),
        )
        BuiltinPresets.list.forEach { preset ->
            add(
                SettingItem.Toggle(
                    key = PRESET_PREFIX + preset.id,
                    title = preset.name,
                    summary = preset.desc,
                    value = preset.id in state.presetIds,
                ),
            )
        }

        add(
            SettingItem.Note(
                key = "preset_hint",
                text = "后 4 项是「鱼八股」规则：命中即删，默认关闭；误伤概率高于身份词。",
            ),
        )

        val yubaguAllOn = BuiltinPresets.yubaguIds.all { it in state.presetIds }
        add(
            SettingItem.Action(
                key = ACTION_YUBAGU,
                title = if (yubaguAllOn) "关闭鱼八股过滤" else "开启鱼八股过滤（4 项）",
                summary = "「我记下了」「你掂量」「这句话稳」这类 DeepSeek 固定话术",
                icon = R.drawable.ic_bolt,
            ),
        )

        // ---------------- 评分 ----------------
        add(
            SettingItem.Section(
                title = "评分与直判",
                subtitle = "分数越高越像 AI。直判是不打分、直接删的快捷通道。",
                icon = R.drawable.ic_speed,
            ),
        )
        add(
            SettingItem.Slider(
                key = Prefs.THRESHOLD,
                title = "删除阈值",
                summary = "分数达到它才删。调低抓得多、误伤也多，60 是稳妥值。",
                value = state.threshold,
                min = 40,
                max = 90,
                step = 1,
                valueText = "${state.threshold} 分",
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.FP1,
                title = "昵称就是「肥鱼 / 鲸娘 / 本鲸」",
                summary = "身份写在名字里，命中即删，不看正文。",
                value = state.fastPath.fp1NameFish,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.FP2,
                title = "昵称带鱼/鲸，正文又在 @ 人",
                summary = "两个特征同时出现才删，很少误伤。",
                value = state.fastPath.fp2NameFishWithAt,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.FP3,
                title = "评论 @ 了已被判定的大肥鱼",
                summary = "跟着已删除的账号走，能连带清掉它的跟班。",
                value = state.fastPath.fp3Summon,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.FP4,
                title = "正文出现 @ 就删",
                summary = "误伤真实用户，只在评论区被刷屏时临时打开。",
                value = state.fastPath.fp4AnyAt,
                badge = "激进",
            ),
        )

        // ---------------- 保护 ----------------
        add(
            SettingItem.Section(
                title = "保护名单",
                subtitle = "这些账号不会被评分或规则误删。",
                icon = R.drawable.ic_shield,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.PROTECT_LEVEL5,
                title = "Lv5 及以上直接放行",
                summary = "高等级账号基本不是机器号。",
                value = state.protectLevel5,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.PROTECT_OFFICIAL,
                title = "官方认证账号放行",
                summary = "带认证标识的账号不参与判定。",
                value = state.protectOfficial,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.PROTECT_UP,
                title = "UP 主本人放行",
                summary = "视频作者的评论永不删除。",
                value = state.protectUp,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.RULE_HONORS_GUARDS,
                title = "保护对规则也生效",
                summary = "默认只有评分受保护；打开后规则命中也会被保护拦下。",
                value = state.ruleHonorsGuards,
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.KEEP_PINNED,
                title = "保留置顶评论",
                summary = "置顶的几条不动，避免版面突然缺一块。",
                value = state.keepPinned,
            ),
        )

        // ---------------- 手动名单 ----------------
        add(
            SettingItem.Section(
                title = "手动名单",
                subtitle = "按 UID 精确放行或拉黑，优先级最高。",
                icon = R.drawable.ic_tune,
            ),
        )
        add(
            SettingItem.TextRow(
                key = Prefs.WHITELIST,
                title = "白名单 UID",
                summary = "这些人的评论永不删除。",
                preview = midPreview(state.whitelist),
            ),
        )
        add(
            SettingItem.TextRow(
                key = Prefs.BLOCKLIST,
                title = "黑名单 UID",
                summary = "这些人的评论直接删除，不看内容。",
                preview = midPreview(state.blocklist),
            ),
        )

        // ---------------- 安全阀 ----------------
        add(
            SettingItem.Section(
                title = "安全阀",
                subtitle = "防止规则写错，把整屏评论一起清空。",
                icon = R.drawable.ic_info,
            ),
        )
        val ratio = (state.maxAutoDropRatio * 100).roundToInt().coerceIn(20, 100)
        add(
            SettingItem.Slider(
                key = Prefs.MAX_DROP_RATIO,
                title = "单批最多删除比例",
                summary = "一次加载里最多删这么多。超出时只回退把握不大的判定。",
                value = ratio,
                min = 20,
                max = 100,
                step = 5,
                valueText = "$ratio%",
            ),
        )
        add(
            SettingItem.Toggle(
                key = Prefs.MARK_ONLY,
                title = "只记录不删除（灰度）",
                summary = "命中也保留，只在日志里写出来，用来验证会不会误伤。",
                value = state.markOnly,
            ),
        )

        // ---------------- 维护 ----------------
        add(
            SettingItem.Section(
                title = "维护",
                subtitle = "改完设置记得让 B 站重新读一次配置。",
                icon = R.drawable.ic_restart,
            ),
        )
        add(
            SettingItem.Action(
                key = ACTION_APPLY,
                title = "让设置生效",
                summary = "B 站只在加载评论时读配置，改完要重启它。",
                icon = R.drawable.ic_restart,
            ),
        )
        add(
            SettingItem.Action(
                key = ACTION_FRAMEWORK,
                title = "框架与作用域",
                summary = "查看 LSPosed 连接状态和模块生效范围。",
                icon = R.drawable.ic_shield,
            ),
        )
        add(
            SettingItem.Action(
                key = ACTION_REPO,
                title = "项目主页",
                summary = "GitHub：HaichuanWang1/dsfishBlocker · GPL-3.0",
                icon = R.drawable.ic_link,
            ),
        )
        add(
            SettingItem.Action(
                key = ACTION_RESET_STATS,
                title = "清空累计屏蔽数",
                summary = "只清计数，不改任何规则。",
                icon = R.drawable.ic_delete,
                destructive = true,
            ),
        )
        add(
            SettingItem.Action(
                key = ACTION_RESET_DEFAULTS,
                title = "恢复默认设置",
                summary = "所有开关和规则回到初始状态，计数保留。",
                icon = R.drawable.ic_tune,
                destructive = true,
            ),
        )

        add(
            SettingItem.Note(
                key = "privacy",
                text = "配置只写在本机，不联网、不上传。\n" +
                    "版本 ${BuildConfig.VERSION_NAME} · " +
                    (if (BuildConfig.FLAVOR == "legacy") "旧版框架（API 82）" else "新版框架（API 101+）"),
            ),
        )
    }

    private fun heroCaption(health: Health): String = when (health) {
        Health.ACTIVE -> "条 AI 评论在渲染前被摘掉"
        Health.UNVERIFIED -> "还没有记录，去评论区验证一下"
        Health.ERROR -> "当前设置没生效，先看下面的状态说明"
    }

    private fun rulePreview(text: String, state: FilterConfig): String {
        val parsed = RuleParser.parse(
            text,
            state.ruleMode,
            state.defaultField,
            VerdictSource.RULE,
            "preview",
        )
        if (parsed.rules.isEmpty() && parsed.errors.isEmpty()) return "尚未设置"
        val count = "${parsed.rules.size} 条"
        return if (parsed.errors.isEmpty()) {
            "$count · ${firstLine(text)}"
        } else {
            "$count · ${parsed.errors.size} 条有误"
        }
    }

    private fun firstLine(text: String): String =
        text.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
            ?.take(24)
            ?: "全部是注释"

    private fun midPreview(mids: Set<Long>): String =
        if (mids.isEmpty()) "尚未设置" else "${mids.size} 个 UID"
}
