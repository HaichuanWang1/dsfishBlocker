package dev.dsfish.blocker.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineTest {

    private fun fish(mid: Long, rpid: Long = mid, name: String = "大肥鱼"): CommentView =
        CommentView(
            rpid = rpid,
            mid = mid,
            name = name,
            level = 2,
            message = "本鲸来啦（摇摇尾巴）",
        )

    private fun human(mid: Long, rpid: Long = mid): CommentView =
        CommentView(
            rpid = rpid,
            mid = mid,
            name = "路人甲",
            level = 6,
            message = "请问这个 BGM 叫什么？",
        )

    @Test
    fun `whitelist wins over everything`() {
        val pipeline = Pipeline(
            FilterConfig(
                whitelist = setOf(1L),
                ruleText = "肥鱼",
                scoreEnabled = false,
            ),
        )
        val result = pipeline.filter(listOf(fish(1)))
        assertEquals(1, result.kept.size)
        assertTrue(result.dropped.isEmpty())
    }

    @Test
    fun `manual blocklist drops`() {
        val pipeline = Pipeline(FilterConfig(blocklist = setOf(9L), ruleEnabled = false, scoreEnabled = false))
        val result = pipeline.filter(listOf(human(9)))
        assertEquals(0, result.kept.size)
        assertEquals(VerdictSource.MANUAL, result.dropped.first().second.source)
    }

    @Test
    fun `keyword rule drops matching comment`() {
        val pipeline = Pipeline(FilterConfig(ruleText = "肥鱼", scoreEnabled = false))
        val result = pipeline.filter(listOf(fish(1)))
        assertEquals(0, result.kept.size)
        assertEquals(VerdictSource.RULE, result.dropped.first().second.source)
    }

    @Test
    fun `exception keeps matching comment`() {
        val pipeline = Pipeline(
            FilterConfig(
                ruleText = "肥鱼",
                exceptionText = "name:官方",
                scoreEnabled = false,
            ),
        )
        val result = pipeline.filter(listOf(fish(1, name = "官方大肥鱼")))
        assertEquals(1, result.kept.size)
    }

    @Test
    fun `score engine drops fish and keeps human`() {
        val pipeline = Pipeline(
            FilterConfig(
                ruleEnabled = false,
                threshold = 60,
                fastPath = FastPathConfig(false, false, false, false),
            ),
        )
        val result = pipeline.filter(listOf(fish(1, rpid = 1), human(2, rpid = 2)))
        assertEquals(listOf(2L), result.kept.map { it.mid })
        assertEquals(VerdictSource.SCORE, result.dropped.first().second.source)
    }

    @Test
    fun `pinned comment is kept by default`() {
        val pipeline = Pipeline(FilterConfig(ruleText = "肥鱼", scoreEnabled = false, keepPinned = true))
        val result = pipeline.filter(listOf(fish(1).copy(isTop = true)))
        assertEquals(1, result.kept.size)
    }

    @Test
    fun `markOnly reports nothing dropped and keeps all`() {
        val pipeline = Pipeline(FilterConfig(ruleText = "肥鱼", scoreEnabled = false, markOnly = true))
        val result = pipeline.filter(listOf(fish(1)))
        assertEquals(1, result.kept.size)
        assertTrue(result.dropped.isEmpty())
    }

    @Test
    fun `summon comment is caught after the fish is dropped`() {
        val pipeline = Pipeline(FilterConfig(ruleText = "本鲸", scoreEnabled = true))
        val summon = CommentView(
            rpid = 2,
            mid = 20,
            name = "路人乙",
            level = 6,
            message = "@大肥鱼 快来看",
            atNames = listOf("大肥鱼"),
        )
        val result = pipeline.filter(listOf(fish(1), summon))
        assertTrue(result.kept.isEmpty())
        assertEquals(
            VerdictSource.FASTPATH,
            result.dropped.first { it.first.mid == 20L }.second.source,
        )
    }

    @Test
    fun `up host is never auto dropped`() {
        val pipeline = Pipeline(FilterConfig(ruleEnabled = false, threshold = 10, protectUp = true))
        val up = fish(7).copy(message = "本鲸来啦")
        val result = pipeline.filter(listOf(up), BatchContext(upMid = 7))
        assertEquals(1, result.kept.size)
    }

    @Test
    fun `level five is protected from score engine`() {
        val pipeline = Pipeline(FilterConfig(ruleEnabled = false, threshold = 10, protectLevel5 = true))
        val oldFish = fish(8).copy(level = 6, name = "大肥鱼")
        val result = pipeline.filter(listOf(oldFish))
        assertEquals(1, result.kept.size)
    }
}
