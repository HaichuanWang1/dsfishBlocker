package dev.dsfish.blocker.core.score

import dev.dsfish.blocker.core.CommentView
import dev.dsfish.blocker.core.TextNorm

/** 批内信号：刷屏条数、被真人点名、楼中楼复述。 */
object BatchSignals {
    private val CALLOUT = Regex(
        """大?肥鱼|肥鲸|人机|鱼小弟|回去干活|回家吃白饭|是\s*(?:ai|bot|机器人)|(?:ai|bot|机器人)(?:吧|吗|是吧|无疑|实锤)|别刷了|又是你|ds\s*味|deepseek\s*味""",
        RegexOption.IGNORE_CASE,
    )

    fun counts(items: List<CommentView>): Map<Long, Int> =
        items.groupingBy { it.mid }.eachCount()

    /** mid -> 有多少个不同的人点名它是鱼。 */
    fun callouts(items: List<CommentView>): Map<Long, Int> {
        val byRpid = items.associateBy { it.rpid }
        val who = HashMap<Long, MutableSet<Long>>()
        for (item in items) {
            if (!item.isReply) continue
            val text = TextNorm.normalize(item.message)
            if (!CALLOUT.containsMatchIn(text)) continue
            val root = byRpid[item.root] ?: continue
            if (root.mid == item.mid) continue
            who.getOrPut(root.mid) { HashSet() }.add(item.mid)
        }
        return who.mapValues { it.value.size }
    }

    /**
     * 楼中楼复述主评论：4-gram 重合率 ≥ 0.3 且主评论不短于 12 字，
     * 或直接包含主评论里连续 10 个字以上。
     */
    fun echoBoost(message: String, rootMessage: String?): Int {
        val reply = TextNorm.normalize(message)
        val root = TextNorm.normalize(rootMessage ?: "")
        if (reply.length < 8 || root.length < 12) return 0
        if (root.length >= 10 && reply.contains(root.take(10))) return 15
        val ratio = overlap(reply, root)
        return if (ratio >= 0.3) 15 else 0
    }

    fun overlap(a: String, b: String): Double {
        val grams = HashSet<String>()
        for (i in 0..a.length - 4) grams.add(a.substring(i, i + 4))
        if (grams.isEmpty()) return 0.0
        val total = grams.size
        var hit = 0
        for (i in 0..b.length - 4) {
            if (grams.contains(b.substring(i, i + 4))) hit++
        }
        return hit.toDouble() / total
    }
}
