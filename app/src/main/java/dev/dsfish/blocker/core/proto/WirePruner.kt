package dev.dsfish.blocker.core.proto

import dev.dsfish.blocker.core.CommentView
import java.util.IdentityHashMap

/**
 * gRPC 消息帧：1 字节压缩标志 + 4 字节大端长度 + payload。
 * Moss/ignet 有时直接给 payload，有时给整帧，这里两种都兼容。
 */
object GrpcFrame {
    fun isCompressed(bytes: ByteArray): Boolean =
        bytes.size >= 5 && (bytes[0].toInt() and 0xFF) == 1 && frameLength(bytes) == bytes.size - 5

    fun unwrap(bytes: ByteArray): Pair<ByteArray, Boolean> {
        if (bytes.size >= 5) {
            val flag = bytes[0].toInt() and 0xFF
            if (flag == 0 && frameLength(bytes) == bytes.size - 5) {
                return bytes.copyOfRange(5, bytes.size) to true
            }
        }
        return bytes to false
    }

    fun wrap(payload: ByteArray, framed: Boolean): ByteArray {
        if (!framed) return payload
        val out = ByteArray(payload.size + 5)
        out[0] = 0
        out[1] = ((payload.size ushr 24) and 0xFF).toByte()
        out[2] = ((payload.size ushr 16) and 0xFF).toByte()
        out[3] = ((payload.size ushr 8) and 0xFF).toByte()
        out[4] = (payload.size and 0xFF).toByte()
        payload.copyInto(out, 5)
        return out
    }

    private fun frameLength(bytes: ByteArray): Int =
        ((bytes[1].toInt() and 0xFF) shl 24) or
            ((bytes[2].toInt() and 0xFF) shl 16) or
            ((bytes[3].toInt() and 0xFF) shl 8) or
            (bytes[4].toInt() and 0xFF)
}

class ReplyNode(
    val view: CommentView,
    /** 除 field 1（子回复）以外的原始字段。 */
    val rawFields: List<RawField>,
    val children: List<ReplyNode>,
) {
    fun flatten(out: MutableList<ReplyNode>) {
        out.add(this)
        children.forEach { it.flatten(out) }
    }
}

/**
 * 评论响应的字节级剪枝器。
 *
 * 只做一件事：删掉 repeated 容器里的 `ReplyInfo` 条目，其余字段（含未来新增的未知字段）
 * 一律按原始字节透传。任何解析异常都返回原始输入，绝不把坏数据交给宿主。
 */
object WirePruner {
    /** MainListReply: replies(2) upTop(4) adminTop(5) voteTop(6) topReplies(14) */
    val DEFAULT_REPLY_FIELDS: Set<Int> = setOf(2, 4, 5, 6, 14)
    private val SINGLE_FIELDS: Set<Int> = setOf(4, 5, 6)
    private const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_DEPTH = 8

    fun prune(
        bytes: ByteArray,
        replyFields: Set<Int> = DEFAULT_REPLY_FIELDS,
        decide: (List<CommentView>) -> List<Boolean>,
    ): ByteArray {
        if (bytes.size < 2 || bytes.size > MAX_BYTES) return bytes
        if (GrpcFrame.isCompressed(bytes)) return bytes

        return try {
            val (payload, framed) = GrpcFrame.unwrap(bytes)
            val top = ProtoWire.readFields(payload)
            val containers = top.filter { it.number in replyFields && it.wireType == 2 && it.payload != null }
            if (containers.isEmpty()) return bytes

            val byField = LinkedHashMap<RawField, List<ReplyNode>>(containers.size)
            containers.forEach { field ->
                byField[field] = listOf(
                    parseNode(
                        field.payload!!,
                        depth = 0,
                        topLevel = field.number in SINGLE_FIELDS,
                    ),
                )
            }

            val all = ArrayList<ReplyNode>()
            byField.values.forEach { list -> list.forEach { it.flatten(all) } }
            val decisions = decide(all.map { it.view })
            if (decisions.size != all.size) return bytes

            val keep = IdentityHashMap<ReplyNode, Boolean>(all.size)
            all.forEachIndexed { index, node -> keep[node] = decisions[index] }

            val writer = ProtoWriter()
            top.forEach { field ->
                val nodes = byField[field]
                if (nodes == null) {
                    writer.raw(field.raw)
                } else {
                    nodes.forEach { node ->
                        if (keep[node] == true) writer.bytes(field.number, rebuild(node, keep))
                    }
                }
            }
            GrpcFrame.wrap(writer.toByteArray(), framed)
        } catch (_: Throwable) {
            bytes
        }
    }

    /** 只读：把响应里的评论树摊平，用于打分/调试，不改字节。 */
    fun parseViews(bytes: ByteArray, replyFields: Set<Int> = DEFAULT_REPLY_FIELDS): List<CommentView> {
        if (bytes.size < 2 || bytes.size > MAX_BYTES || GrpcFrame.isCompressed(bytes)) return emptyList()
        return try {
            val (payload, _) = GrpcFrame.unwrap(bytes)
            val out = ArrayList<CommentView>()
            ProtoWire.readFields(payload)
                .filter { it.number in replyFields && it.wireType == 2 && it.payload != null }
                .forEach { field ->
                    val nodes = ArrayList<ReplyNode>()
                    parseNode(field.payload!!, 0, field.number in SINGLE_FIELDS).flatten(nodes)
                    nodes.forEach { out.add(it.view) }
                }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun rebuild(node: ReplyNode, keep: IdentityHashMap<ReplyNode, Boolean>): ByteArray {
        val writer = ProtoWriter()
        node.rawFields.forEach { writer.raw(it.raw) }
        node.children.forEach { child ->
            if (keep[child] == true) writer.bytes(1, rebuild(child, keep))
        }
        return writer.toByteArray()
    }

    private fun parseNode(bytes: ByteArray, depth: Int, topLevel: Boolean = false): ReplyNode {
        if (depth > MAX_DEPTH) throw ProtoException("reply nesting too deep")
        val fields = ProtoWire.readFields(bytes)
        val children = ArrayList<ReplyNode>(2)
        val rest = ArrayList<RawField>(fields.size)

        for (field in fields) {
            if (field.number == 1 && field.wireType == 2 && field.payload != null) {
                val child = try {
                    parseNode(field.payload, depth + 1)
                } catch (_: ProtoException) {
                    null
                }
                if (child != null) {
                    children.add(child)
                    continue
                }
            }
            rest.add(field)
        }

        return ReplyNode(extractView(rest, topLevel), rest, children)
    }

    private fun extractView(fields: List<RawField>, topLevel: Boolean): CommentView {
        val member = ProtoWire.readMessageField(fields, 13)?.let { ProtoWire.readFields(it) }
        val content = ProtoWire.readMessageField(fields, 12)?.let { ProtoWire.readFields(it) }
        val control = ProtoWire.readMessageField(fields, 14)?.let { ProtoWire.readFields(it) }

        val mid = ProtoWire.readVarintField(member ?: emptyList(), 1)
            ?: ProtoWire.readVarintField(fields, 5)
            ?: 0L
        val rpid = ProtoWire.readVarintField(fields, 2) ?: 0L
        val root = ProtoWire.readVarintField(fields, 6) ?: 0L
        val parent = ProtoWire.readVarintField(fields, 7) ?: 0L

        val name = ProtoWire.readStringField(member ?: emptyList(), 2).orEmpty()
        val level = (ProtoWire.readVarintField(member ?: emptyList(), 5) ?: 0L).toInt()
        val verify = (ProtoWire.readVarintField(member ?: emptyList(), 6) ?: -1L).toInt()
        val vip = (ProtoWire.readVarintField(member ?: emptyList(), 8) ?: 0L).toInt()

        val message = ProtoWire.readStringField(content ?: emptyList(), 1).orEmpty()
        val ats = parseAtMap(content ?: emptyList())

        val upTop = ProtoWire.readVarintField(control ?: emptyList(), 12) == 1L
        val isTop = upTop || (topLevel && fields.isNotEmpty())

        return CommentView(
            rpid = rpid,
            mid = mid,
            name = name,
            level = level,
            officialVerifyType = verify,
            vipStatus = vip,
            message = message,
            atNames = ats.first,
            atMids = ats.second,
            root = root,
            parent = parent,
            isTop = isTop,
        )
    }

    /** Content.atNameToMid: map<string, int64>，每个 entry 是 {1: key, 2: value}。 */
    private fun parseAtMap(content: List<RawField>): Pair<List<String>, List<Long>> {
        val keys = ArrayList<String>(2)
        val mids = ArrayList<Long>(2)
        content.filter { it.number == 7 && it.wireType == 2 && it.payload != null }.forEach { entry ->
            try {
                val entryFields = ProtoWire.readFields(entry.payload!!)
                val key = ProtoWire.readStringField(entryFields, 1) ?: return@forEach
                keys.add(key)
                ProtoWire.readVarintField(entryFields, 2)?.let { mids.add(it) }
            } catch (_: ProtoException) {
                // 单个 map entry 坏了不影响整体
            }
        }
        return keys to mids
    }
}
