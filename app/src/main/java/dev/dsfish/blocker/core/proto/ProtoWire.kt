package dev.dsfish.blocker.core.proto

import java.io.ByteArrayOutputStream

class ProtoException(message: String) : Exception(message)

/** 最小 protobuf wire 读取器，只做「切字段」和「读基本类型」。 */
class ProtoReader(private val buf: ByteArray) {
    var pos: Int = 0
        private set

    fun hasMore(): Boolean = pos < buf.size

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (pos >= buf.size) throw ProtoException("truncated varint")
            val b = buf[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 63) throw ProtoException("varint too long")
        }
    }

    fun readTag(): Int {
        val value = readVarint()
        if (value <= 0 || value > Int.MAX_VALUE) throw ProtoException("bad tag: $value")
        return value.toInt()
    }

    fun readLength(): Int {
        val value = readVarint()
        if (value < 0 || value > Int.MAX_VALUE) throw ProtoException("bad length: $value")
        return value.toInt()
    }

    fun readBytes(): ByteArray {
        val length = readLength()
        if (length < 0 || pos + length > buf.size) throw ProtoException("truncated bytes")
        val out = buf.copyOfRange(pos, pos + length)
        pos += length
        return out
    }

    fun skip(wireType: Int, fieldNumber: Int) {
        when (wireType) {
            0 -> readVarint()
            1 -> advance(8)
            2 -> {
                val length = readLength()
                advance(length)
            }
            3 -> {
                // 已废弃的 group：一直读到同号的 end group
                while (true) {
                    if (!hasMore()) throw ProtoException("unterminated group")
                    val tag = readTag()
                    val number = tag ushr 3
                    val wire = tag and 7
                    if (wire == 4) {
                        if (number != fieldNumber) throw ProtoException("mismatched end group")
                        return
                    }
                    skip(wire, number)
                }
            }
            4 -> throw ProtoException("unexpected end group")
            5 -> advance(4)
            else -> throw ProtoException("unknown wire type: $wireType")
        }
    }

    private fun advance(count: Int) {
        if (count < 0 || pos + count > buf.size) throw ProtoException("truncated fixed field")
        pos += count
    }
}

/** 最小 protobuf wire 写入器；未知字段通过 [raw] 原样写回。 */
class ProtoWriter {
    private val out = ByteArrayOutputStream(256)

    fun raw(bytes: ByteArray) {
        out.write(bytes)
    }

    fun varint(value: Long) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
    }

    fun tag(fieldNumber: Int, wireType: Int) {
        varint(((fieldNumber shl 3) or wireType).toLong())
    }

    fun bytes(fieldNumber: Int, payload: ByteArray) {
        tag(fieldNumber, 2)
        varint(payload.size.toLong())
        out.write(payload)
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

data class RawField(
    val number: Int,
    val wireType: Int,
    /** 含 tag 的原始字节，重建时直接透传。 */
    val raw: ByteArray,
    /** 仅 length-delimited 字段有值。 */
    val payload: ByteArray? = null,
)

object ProtoWire {
    fun readFields(bytes: ByteArray): List<RawField> {
        val reader = ProtoReader(bytes)
        val fields = ArrayList<RawField>(8)
        while (reader.hasMore()) {
            val start = reader.pos
            val tag = reader.readTag()
            val number = tag ushr 3
            val wire = tag and 7
            if (number == 0) throw ProtoException("field number 0")
            val payload = if (wire == 2) reader.readBytes() else {
                reader.skip(wire, number)
                null
            }
            fields.add(RawField(number, wire, bytes.copyOfRange(start, reader.pos), payload))
        }
        return fields
    }

    fun readVarintField(fields: List<RawField>, number: Int): Long? {
        val field = fields.firstOrNull { it.number == number && it.wireType == 0 } ?: return null
        return ProtoReader(field.raw).let {
            it.readTag()
            it.readVarint()
        }
    }

    fun readStringField(fields: List<RawField>, number: Int): String? {
        val field = fields.firstOrNull { it.number == number && it.wireType == 2 } ?: return null
        return field.payload?.toString(Charsets.UTF_8)
    }

    fun readMessageField(fields: List<RawField>, number: Int): ByteArray? =
        fields.firstOrNull { it.number == number && it.wireType == 2 }?.payload
}
