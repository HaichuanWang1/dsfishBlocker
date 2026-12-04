package dev.dsfish.blocker.core

import dev.dsfish.blocker.core.score.BatchSignals
import dev.dsfish.blocker.core.score.FastPath
import dev.dsfish.blocker.core.score.FishScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FishScorerTest {
    private val scorer = FishScorer()

    @Test
    fun `fish account scores high`() {
        val fish = CommentView(
            mid = 1001,
            name = "阿杰的鲸鱼娘",
            level = 2,
            message = "本鲸来啦（摇摇尾巴）主人@阿杰 这个视频真不错——推荐你看看",
            atNames = listOf("阿杰"),
        )
        val (account, _) = scorer.scoreAccount(fish)
        val (text, _) = scorer.scoreText(fish)
        assertTrue("account=$account", account >= 55)
        assertTrue("text=$text", text >= 60)
    }

    @Test
    fun `human comment scores low`() {
        val human = CommentView(
            mid = 2002,
            name = "路过的路人",
            level = 6,
            message = "请问这个 BGM 叫什么？找了半天没找到",
        )
        val (account, _) = scorer.scoreAccount(human)
        val (text, _) = scorer.scoreText(human)
        assertTrue("account=$account", account <= 0)
        assertTrue("text=$text", text < 0)
    }

    @Test
    fun `official account is discounted`() {
        val official = CommentView(mid = 3, name = "某某官方", level = 6, officialVerifyType = 0)
        val (score, reasons) = scorer.scoreAccount(official)
        assertTrue(score < 0)
        assertTrue(reasons.any { it.id == "verify" })
    }

    @Test
    fun `owner mention is detected`() {
        val fish = CommentView(mid = 4, name = "小明的鲸鱼娘", atNames = listOf("小明"))
        assertTrue(scorer.mentionsOwner(fish))
        val unrelated = CommentView(mid = 5, name = "小明的鲸鱼娘", atNames = listOf("张三"))
        assertFalse(scorer.mentionsOwner(unrelated))
    }
}

class FastPathTest {

    @Test
    fun `fp1 catches strong fish name`() {
        val fp = FastPath(FastPathConfig())
        assertNotNull(fp.evaluate(CommentView(mid = 1, name = "大肥鱼本鱼", message = "随便说说")))
    }

    @Test
    fun `fp2 needs both fishy name and at mention`() {
        val fp = FastPath(FastPathConfig())
        assertNotNull(fp.evaluate(CommentView(mid = 1, name = "小鱼的日常", message = "@主人 来看看")))
        assertNull(fp.evaluate(CommentView(mid = 2, name = "小鱼的日常", message = "今天吃鱼")))
        assertNull(fp.evaluate(CommentView(mid = 3, name = "路人", message = "@朋友 来看看")))
    }

    @Test
    fun `fp3 catches summon of known fish`() {
        val fp = FastPath(FastPathConfig())
        val verdict = fp.evaluate(
            CommentView(
                mid = 1,
                name = "路人",
                message = "@大肥鱼 来看这个",
                atNames = listOf("大肥鱼"),
            ),
            knownFishNames = setOf("大肥鱼"),
        )
        assertNotNull(verdict)
        assertEquals("fp3", verdict!!.reasons.first().id)
    }

    @Test
    fun `fp4 is off by default`() {
        val fp = FastPath(FastPathConfig())
        assertNull(fp.evaluate(CommentView(mid = 1, name = "路人", message = "@朋友 看这个")))
    }

    @Test
    fun `fp4 can be enabled explicitly`() {
        val fp = FastPath(FastPathConfig(fp4AnyAt = true))
        assertNotNull(fp.evaluate(CommentView(mid = 1, name = "路人", message = "@朋友 看这个")))
    }
}

class BatchSignalsTest {

    @Test
    fun `counts per mid`() {
        val items = listOf(
            CommentView(rpid = 1, mid = 10),
            CommentView(rpid = 2, mid = 10),
            CommentView(rpid = 3, mid = 11),
        )
        assertEquals(mapOf(10L to 2, 11L to 1), BatchSignals.counts(items))
    }

    @Test
    fun `callout is attributed to root author`() {
        val items = listOf(
            CommentView(rpid = 1, mid = 10, message = "本鲸来打卡"),
            CommentView(rpid = 2, mid = 20, root = 1, message = "回复 @阿杰：大肥鱼别刷了"),
        )
        assertEquals(mapOf(10L to 1), BatchSignals.callouts(items))
    }

    @Test
    fun `echo detects repeated phrase`() {
        val boost = BatchSignals.echoBoost(
            "这个视频讲的是从缓存命中到四种运行模式，挺适合新手",
            "这个视频讲的是从缓存命中到四种运行模式",
        )
        assertTrue(boost > 0)
    }
}
