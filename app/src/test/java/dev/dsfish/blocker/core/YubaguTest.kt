package dev.dsfish.blocker.core

import dev.dsfish.blocker.core.rule.BuiltinPresets
import dev.dsfish.blocker.core.rule.PresetRepository
import dev.dsfish.blocker.core.rule.RuleFilter
import dev.dsfish.blocker.core.score.FishScorer
import dev.dsfish.blocker.core.score.Yubagu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YubaguTest {

    @Test
    fun `hard phrase scores`() {
        val (score, reasons) = Yubagu.score("我记下了，这个视频真不错")
        assertTrue("score=$score", score >= 10)
        assertTrue(reasons.any { it.id == "yubagu_phrase" })
    }

    @Test
    fun `meta comment is damped`() {
        val (score, _) = Yubagu.score("笑死，他又来「我记下了」")
        assertTrue("score=$score", score <= 6)
    }

    @Test
    fun `three short sentences are detected`() {
        val (score, _) = Yubagu.score("嗯。知道了。我在。")
        assertTrue("score=$score", score >= 4)
    }

    @Test
    fun `rhetoric contrast is detected`() {
        val (score, _) = Yubagu.score("这不是一次失败，这是一次重启的开始")
        assertTrue("score=$score", score >= 3)
    }

    @Test
    fun `lexicon needs two distinct terms`() {
        val (two, _) = Yubagu.score("量子纠缠和熵增")
        val (one, _) = Yubagu.score("熵增")
        assertTrue("two=$two", two >= 2)
        assertEquals(0, one)
    }

    @Test
    fun `score is capped at sixteen`() {
        val (score, _) = Yubagu.score(
            "我记下了 你掂量 这句话稳 声音比刚才稳 收不回去",
        )
        assertEquals(16, score)
    }

    @Test
    fun `pure style cannot cross the minimum threshold`() {
        val comment = CommentView(
            mid = 1,
            name = "路人",
            level = 2,
            message = "我记下了。你掂量。这句话稳。" + "啊".repeat(200),
        )
        val scorer = FishScorer()
        val (text, _) = scorer.scoreText(comment)
        val (account, _) = scorer.scoreAccount(comment)
        assertTrue("text=$text", text <= 24)
        assertTrue("total=${account + text}", account + text < 40)
    }
}

class YubaguPresetTest {

    private fun filterFor(id: String): RuleFilter {
        val rules = PresetRepository.rulesFor(BuiltinPresets.list, setOf(id))
        return RuleFilter(rules, emptyList())
    }

    @Test
    fun `p5 catches sign-off phrases`() {
        val filter = filterFor("p5")
        assertNotNull(filter.match(CommentView(mid = 1, message = "这条我认")))
        assertNotNull(filter.match(CommentView(mid = 2, message = "这话我收下了，下次还来")))
        assertNull(filter.match(CommentView(mid = 3, message = "我认输")))
        assertNull(filter.match(CommentView(mid = 4, message = "笑死，他又来「我记下了」")))
    }

    @Test
    fun `p6 catches interrogation and presence phrases`() {
        val filter = filterFor("p6")
        assertNotNull(filter.match(CommentView(mid = 1, message = "你自己掂量吧")))
        assertNotNull(filter.match(CommentView(mid = 2, message = "睡吧，我守着")))
        assertNull(filter.match(CommentView(mid = 3, message = "我不拦你")))
    }

    @Test
    fun `p7 catches evaluation and comparison phrases`() {
        val filter = filterFor("p7")
        assertNotNull(filter.match(CommentView(mid = 1, message = "这句话稳")))
        assertNotNull(filter.match(CommentView(mid = 2, message = "声音比刚才稳了")))
        assertNull(filter.match(CommentView(mid = 3, message = "他比昨天轻了两斤")))
    }

    @Test
    fun `p8 needs summary and enumeration together`() {
        val filter = filterFor("p8")
        val long = "这个视频从原理到实现都讲了，首先看缓存，其次看调度，最后看落地，总的来说很清楚。"
        assertNotNull(filter.match(CommentView(mid = 1, message = long)))
        assertNull(filter.match(CommentView(mid = 2, message = "首先我觉得不错")))
    }

    @Test
    fun `disabled presets produce no rules`() {
        assertTrue(PresetRepository.rulesFor(BuiltinPresets.list, emptySet()).isEmpty())
    }
}

class YubaguPipelineTest {

    @Test
    fun `p5 deletes when enabled`() {
        val config = FilterConfig(
            ruleEnabled = true,
            scoreEnabled = false,
            presetIds = setOf("p5"),
        )
        val pipeline = Pipeline(config, BuiltinPresets.list)
        val result = pipeline.filter(
            listOf(CommentView(mid = 1, name = "路人", message = "这条我认")),
        )
        assertEquals(1, result.dropped.size)
    }

    @Test
    fun `style score alone cannot drop a normal account`() {
        val config = FilterConfig(
            ruleEnabled = false,
            scoreEnabled = true,
            threshold = 40,
            presetIds = emptySet(),
        )
        val pipeline = Pipeline(config)
        val comment = CommentView(
            mid = 1,
            name = "路人",
            level = 2,
            message = "我记下了。你掂量。这句话稳。" + "啊".repeat(200),
        )
        assertTrue(pipeline.filter(listOf(comment)).dropped.isEmpty())
    }
}
