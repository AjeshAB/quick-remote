package com.widgetremote.remote.atv

/**
 * Just enough protobuf for the Android TV remote messages: varints and length-delimited fields, written by hand so
 * there is no protobuf dependency. Messages on the wire are framed by a varint length ([frame], [FrameReader]).
 */
class ProtoWriter {
    private val out = ArrayList<Byte>()

    fun varint(field: Int, value: Long) = apply { tag(field, 0); raw(value) }
    fun varint(field: Int, value: Int) = varint(field, value.toLong())
    fun bytes(field: Int, value: ByteArray) = apply { tag(field, 2); raw(value.size.toLong()); value.forEach { out += it } }
    fun string(field: Int, value: String) = bytes(field, value.encodeToByteArray())
    fun message(field: Int, body: ProtoWriter.() -> Unit) = bytes(field, ProtoWriter().apply(body).build())

    fun build(): ByteArray = out.toByteArray()

    private fun tag(field: Int, wireType: Int) = raw((field.toLong() shl 3) or wireType.toLong())

    private fun raw(value: Long) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) { out += v.toByte(); return }
            out += ((v and 0x7F) or 0x80).toByte()
            v = v ushr 7
        }
    }
}

/** A parsed message: field number to its values, each a [Long] (varint) or a [ByteArray] (length-delimited). */
class ProtoMessage(private val fields: Map<Int, List<Any>>) {
    val numbers: Set<Int> get() = fields.keys
    fun has(field: Int) = field in fields
    fun long(field: Int, default: Long = 0): Long = (fields[field]?.firstOrNull() as? Long) ?: default
    fun int(field: Int, default: Int = 0): Int = long(field, default.toLong()).toInt()
    fun bytes(field: Int): ByteArray? = fields[field]?.firstOrNull() as? ByteArray
    fun string(field: Int): String? = bytes(field)?.decodeToString()
    fun message(field: Int): ProtoMessage? = bytes(field)?.let(::parseProto)

    override fun toString() = fields.entries.joinToString(prefix = "{", postfix = "}") { (k, v) ->
        "$k=" + v.joinToString { if (it is ByteArray) "[${it.size}b]" else it.toString() }
    }
}

fun parseProto(data: ByteArray): ProtoMessage {
    val fields = LinkedHashMap<Int, MutableList<Any>>()
    var i = 0
    fun varint(): Long {
        var shift = 0
        var result = 0L
        while (true) {
            require(i < data.size) { "truncated varint" }
            val b = data[i++].toInt() and 0xff
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
    }
    while (i < data.size) {
        val key = varint()
        val field = (key ushr 3).toInt()
        val value: Any = when ((key and 7).toInt()) {
            0 -> varint()
            2 -> { val n = varint().toInt(); require(i + n <= data.size) { "truncated field $field" }; data.copyOfRange(i, i + n).also { i += n } }
            5 -> data.copyOfRange(i, i + 4).also { i += 4 }
            1 -> data.copyOfRange(i, i + 8).also { i += 8 }
            else -> error("wire type ${key and 7} in field $field")
        }
        fields.getOrPut(field) { mutableListOf() } += value
    }
    return ProtoMessage(fields)
}

/** A message with its varint length in front, as sent on the socket. */
fun frame(message: ByteArray): ByteArray {
    val head = ArrayList<Byte>()
    var n = message.size
    while (true) {
        if (n and 0x7F.inv() == 0) { head += n.toByte(); break }
        head += ((n and 0x7F) or 0x80).toByte()
        n = n ushr 7
    }
    return head.toByteArray() + message
}

/** Takes bytes as they arrive and hands out whole messages. */
class FrameReader {
    private var buffer = ByteArray(0)

    fun feed(bytes: ByteArray) { buffer += bytes }

    /** The next whole message, or null until more bytes arrive. */
    fun next(): ByteArray? {
        var i = 0
        var shift = 0
        var length = 0
        while (true) {
            if (i >= buffer.size) return null
            val b = buffer[i++].toInt() and 0xff
            length = length or ((b and 0x7f) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        if (buffer.size - i < length) return null
        val message = buffer.copyOfRange(i, i + length)
        buffer = buffer.copyOfRange(i + length, buffer.size)
        return message
    }
}
