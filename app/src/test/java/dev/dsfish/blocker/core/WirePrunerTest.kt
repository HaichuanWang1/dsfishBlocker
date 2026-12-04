package dev.dsfish.blocker.core.proto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WirePrunerTest {

    // ---------- 手工编码 protobuf ----------

    private fun varint(value: Long): ByteArray {
        val out = ArrayList<Byte>(10)
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.add(v.toByte())
                return out.toByteArray()
            }
            out.add(((v and 0x7F) or 0x80).toByte())
            v = v ushr 7
        }
    }

    private fun tag(field: Int, wire: Int) = varint(((field shl 3) or wire).toLong())

    private fun varintField(field: Int, value: Long) = tag(field, 0) + varint(value)

    private fun bytesField(field: Int, payload: ByteArray) = tag(field, 2) + varint(payload.size.toLong()) + payload

    private fun strField(field: Int, value: String) = bytesField(field, value.toByteArray())

    private fun reply(
        rpid: Long,
        mid: Long,
        name: String,
        message: String,
        level: Long = 2,
        root: Long = 0,
        top: Boolean = false,
        children: List<ByteArray> = emptyList(),
    ): ByteArray {
        val content = strField(1, message)
        val member = varintField(1, mid) + strField(2, name) + varintField(5, level)
        val control = if (top) bytesField(14, varintField(12, 1)) else ByteArray(0)
        var out = varintField(2, rpid) + varintField(5, mid) + varintField(6, root) +
            bytesField(12, content) + bytesField(13, member) + control
        children.forEach { out += bytesField(1, it) }
        return out
    }

    private fun mainList(vararg replies: ByteArray): ByteArray {
        var out = ByteArray(0)
        replies.forEach { out += bytesField(2, it) }
        // 未知字段，必须原样保留
        out += varintField(99, 12345)
        return out
    }

    // ---------- 测试 ----------

    @Test
    fun `drops only the selected reply and keeps unknown fields`() {
        val bytes = mainList(
            reply(1, 1001, "阿杰的鲸鱼娘", "本鲸来啦"),
            reply(2, 1002, "路人甲", "哈哈哈"),
        )
        val out = WirePruner.prune(bytes) { views ->
            views.map { it.mid != 1001L }
        }

        val views = WirePruner.parseViews(out)
        assertEquals(1, views.size)
        assertEquals(1002L, views[0].mid)
        assertEquals("路人甲", views[0].name)

        val fields = ProtoWire.readFields(out)
        assertNotNull(fields.firstOrNull { it.number == 99 })
        assertEquals(12345L, ProtoWire.readVarintField(fields, 99))
    }

    @Test
    fun `keeps everything when decide says keep`() {
        val bytes = mainList(
            reply(1, 1001, "阿鱼", "a"),
            reply(2, 1002, "路人", "b"),
        )
        val out = WirePruner.prune(bytes) { views -> views.map { true } }
        assertEquals(2, WirePruner.parseViews(out).size)
    }

    @Test
    fun `nested replies are filtered recursively`() {
        val child = reply(2, 2002, "小鲸鱼", "本鲸也来了", root = 1)
        val root = reply(1, 1001, "阿杰的鲸鱼娘", "主评论", children = listOf(child))
        val bytes = mainList(root)

        val out = WirePruner.prune(bytes) { views ->
            // 保留主评论，删掉楼中楼
            views.map { it.mid != 2002L }
        }
        val views = WirePruner.parseViews(out)
        assertEquals(1, views.size)
        assertEquals(1001L, views[0].mid)
    }

    @Test
    fun `top flag is read from reply control`() {
        val bytes = mainList(reply(1, 1001, "阿杰的鲸鱼娘", "置顶", top = true))
        val views = WirePruner.parseViews(bytes)
        assertTrue(views[0].isTop)
    }

    @Test
    fun `truncated input is returned unchanged`() {
        val bytes = mainList(reply(1, 1001, "阿鱼", "hello world"))
        val truncated = bytes.copyOf(bytes.size / 2)
        assertArrayEquals(truncated, WirePruner.prune(truncated) { views -> views.map { false } })
    }

    @Test
    fun `grpc framed payload is handled`() {
        val payload = mainList(
            reply(1, 1001, "阿鱼", "x"),
            reply(2, 1002, "路人", "y"),
        )
        val framed = GrpcFrame.wrap(payload, true)
        val out = WirePruner.prune(framed) { views -> views.map { it.mid != 1001L } }
        assertEquals(payload.size - 0 > 0, out.size >= 5)
        val (unwrapped, isFramed) = GrpcFrame.unwrap(out)
        assertTrue(isFramed)
        assertEquals(1, WirePruner.parseViews(unwrapped).size)
    }

    @Test
    fun `empty reply list survives`() {
        val bytes = mainList()
        val out = WirePruner.prune(bytes) { views -> views.map { false } }
        assertArrayEquals(bytes, out)
    }
}
