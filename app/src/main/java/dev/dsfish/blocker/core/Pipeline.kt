package dev.dsfish.blocker.core

import dev.dsfish.blocker.core.rule.Preset
import dev.dsfish.blocker.core.rule.PresetRepository
import dev.dsfish.blocker.core.rule.RuleFilter
import dev.dsfish.blocker.core.rule.RuleParser
import dev.dsfish.blocker.core.score.BatchSignals
import dev.dsfish.blocker.core.score.FastPath
import dev.dsfish.blocker.core.score.FishScorer

/**
 * 过滤管线。顺序固定：
 *
 * 白名单 → 手动黑名单 → 置顶保护 → A 的例外 → A 的规则/预设
 *        → B0 直判 → B1 评分 → B3 删除率上限 → 记忆
 *
 * A（用户规则）排在 B（猜测）前面：用户能解释「为什么被删」；
 * B 受等级/认证/UP 保护与删除率上限约束，A 默认不受限。
 */
class Pipeline(
    private val config: FilterConfig,
    presets: List<Preset> = emptyList(),
    private val memory: Memory = InMemoryMemory(),
    private val logger: (String) -> Unit = {},
) {
    private val scorer = FishScorer()
    private val fastPath = FastPath(config.fastPath)
    private val ruleFilter: RuleFilter?
    val ruleErrors: List<String>

    /** 两个引擎都关掉时完全空转。 */
    val isEnabled: Boolean get() = config.ruleEnabled || config.scoreEnabled

    init {
        if (config.ruleEnabled) {
            val custom = RuleParser.parse(
                config.ruleText, config.ruleMode, config.defaultField, VerdictSource.RULE, "rule",
            )
            val presetRules = PresetRepository.rulesFor(presets, config.presetIds)
            val exceptions = RuleParser.parse(
                config.exceptionText, config.ruleMode, config.defaultField, VerdictSource.RULE, "except",
            )
            ruleErrors = custom.errors + exceptions.errors
            ruleFilter = RuleFilter(custom.rules + presetRules, exceptions.rules)
        } else {
            ruleErrors = emptyList()
            ruleFilter = null
        }
    }

    fun filter(items: List<CommentView>, ctx: BatchContext = BatchContext()): FilterResult {
        if (items.isEmpty()) return FilterResult(emptyList(), emptyList())

        // index -> verdict，用下标而不是 rpid，避免测试数据/异常数据里 rpid 重复
        val drop = LinkedHashMap<Int, Verdict>()

        fun isWhite(c: CommentView) = c.mid in config.whitelist || memory.isWhitelisted(c.mid)
        fun isManualBlocked(c: CommentView) = c.mid in config.blocklist || memory.isBlocked(c.mid)
        fun isPinnedKept(c: CommentView) = config.keepPinned && c.isTop
        fun guarded(c: CommentView): Boolean =
            (config.protectUp && ctx.upMid != 0L && c.mid == ctx.upMid) ||
                (config.protectOfficial && c.isOfficial) ||
                (config.protectLevel5 && c.level >= 5)

        fun dropAt(index: Int, verdict: Verdict) {
            drop[index] = verdict
            logger("drop#$index mid=${items[index].mid} name=${items[index].name} <- ${verdict.source}")
        }

        // ---------- 白名单 / 手动黑名单 / 置顶 ----------
        items.forEachIndexed { index, c ->
            when {
                isWhite(c) -> Unit
                isManualBlocked(c) -> dropAt(
                    index,
                    Verdict(
                        drop = true,
                        source = VerdictSource.MANUAL,
                        reasons = listOf(Reason(VerdictSource.MANUAL, "manual", "手动黑名单", 0)),
                    ),
                )
                config.keepPinned && c.isTop -> Unit
            }
        }

        // ---------- A. 规则过滤 ----------
        if (ruleFilter != null) {
            items.forEachIndexed { index, c ->
                if (index in drop || isWhite(c) || isPinnedKept(c)) return@forEachIndexed
                if (ruleFilter.exceptionFor(c) != null) return@forEachIndexed
                if (config.ruleHonorsGuards && guarded(c)) return@forEachIndexed
                val rule = ruleFilter.match(c) ?: return@forEachIndexed
                dropAt(
                    index,
                    Verdict(
                        drop = true,
                        source = rule.source,
                        reasons = listOf(Reason(rule.source, rule.id, rule.label)),
                    ),
                )
            }
        }

        // ---------- B. 直判 + 评分 ----------
        if (config.scoreEnabled) {
            val knownNames = HashSet<String>(memory.fishNames())
            val blockedMids = HashSet<Long>(config.blocklist).apply { addAll(memory.blockedMids()) }
            items.forEachIndexed { index, c ->
                if (index in drop) knownNames.add(TextNorm.normalize(c.name))
            }

            // B0 直判
            items.forEachIndexed { index, c ->
                if (index in drop || isWhite(c) || isPinnedKept(c)) return@forEachIndexed
                val verdict = if (guarded(c)) {
                    // 等级/认证保护只挡「账号像鱼」，不挡「召唤了鱼」
                    val upProtected = config.protectUp && ctx.upMid != 0L && c.mid == ctx.upMid
                    if (upProtected) null else fastPath.evaluateSummon(c, knownNames, blockedMids)
                } else {
                    fastPath.evaluate(c, knownNames, blockedMids)
                } ?: return@forEachIndexed
                dropAt(index, verdict)
            }

            // B1 评分（批内信号一起算）
            val counts = BatchSignals.counts(items)
            val callouts = BatchSignals.callouts(items)
            val byRpid = items.associateBy { it.rpid }
            val accountCache = HashMap<Long, Pair<Int, List<Reason>>>()
            val textTotals = HashMap<Long, Int>()

            items.forEachIndexed { index, c ->
                if (index in drop || isWhite(c) || isPinnedKept(c) || guarded(c)) return@forEachIndexed

                val (accountScore, accountReasons) = accountCache.getOrPut(c.mid) {
                    scorer.scoreAccount(c)
                }
                val (textScore, textReasons) = scorer.scoreText(c)
                val positiveText = maxOf(0, textScore)
                val previousTotal = textTotals.getOrDefault(c.mid, 0)
                textTotals[c.mid] = previousTotal + positiveText

                var score = accountScore + positiveText
                val reasons = ArrayList<Reason>(accountReasons.size + textReasons.size + 4)
                reasons.addAll(accountReasons)
                reasons.addAll(textReasons)

                val repeated = counts[c.mid] ?: 1
                if (repeated >= 3) {
                    val weight = minOf(15, 5 * (repeated - 1))
                    score += weight
                    reasons.add(
                        Reason(VerdictSource.SCORE, "repeat", "在本页刷了 $repeated 条", weight),
                    )
                }

                if (c.isReply) {
                    val boost = BatchSignals.echoBoost(c.message, byRpid[c.root]?.message)
                    if (boost > 0) {
                        score += boost
                        reasons.add(
                            Reason(VerdictSource.SCORE, "echo", "复述了主评论的词句", boost),
                        )
                    }
                }

                callouts[c.mid]?.let { byCount ->
                    val weight = minOf(20, 12 + (byCount - 1) * 4)
                    score += weight
                    reasons.add(
                        Reason(
                            VerdictSource.SCORE,
                            "callout",
                            if (byCount > 1) "被 $byCount 个人点名是大肥鱼" else "有人点名它是大肥鱼",
                            weight,
                        ),
                    )
                }

                if (previousTotal >= 20 && repeated >= 2) {
                    score += 8
                    reasons.add(Reason(VerdictSource.SCORE, "flavor", "每条都是一个味儿", 8))
                }

                if (ctx.upMid != 0L && c.mid == ctx.upMid) {
                    score -= 40
                    reasons.add(Reason(VerdictSource.SCORE, "up", "UP 主本人", -40))
                }

                if (score >= config.threshold) {
                    dropAt(
                        index,
                        Verdict(drop = true, source = VerdictSource.SCORE, score = score, reasons = reasons),
                    )
                }
            }
        }

        // ---------- B3 删除率上限：只压自动判定 ----------
        val auto = drop.values.count { it.source == VerdictSource.FASTPATH || it.source == VerdictSource.SCORE }
        if (items.isNotEmpty() && auto.toDouble() / items.size > config.maxAutoDropRatio) {
            val revert = drop.filterValues { verdict ->
                (verdict.source == VerdictSource.SCORE && verdict.score < config.threshold + 15) ||
                    (verdict.source == VerdictSource.FASTPATH && verdict.reasons.any { it.id == "fp4" })
            }.keys.toList()
            if (revert.isNotEmpty()) {
                logger("batch drop ratio ${auto}/${items.size} > ${config.maxAutoDropRatio}，回退 ${revert.size} 条低置信判定")
                revert.forEach { drop.remove(it) }
            }
        }

        // ---------- 记忆 ----------
        drop.forEach { (index, verdict) ->
            if (verdict.source == VerdictSource.SCORE && verdict.score >= config.threshold + 15) {
                val c = items[index]
                memory.rememberBlock(c.mid, c.name, verdict.score)
            }
        }

        val keptIndices = if (config.markOnly) {
            items.indices.toList()
        } else {
            items.indices.filter { it !in drop }
        }
        val kept = keptIndices.map { items[it] }
        val dropped = if (config.markOnly) {
            emptyList()
        } else {
            drop.map { (index, verdict) -> items[index] to verdict }
        }
        return FilterResult(kept, dropped, keptIndices)
    }
}
