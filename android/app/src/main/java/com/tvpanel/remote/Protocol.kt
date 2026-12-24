package com.tvpanel.remote

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream

/** Android TV Remote mesajları için gereken kadar protobuf: yazma, okuma, çerçeveleme. */
class Proto {
    private val out = ByteArrayOutputStream()

    fun int(field: Int, value: Int) = apply {
        varint(out, field shl 3)
        varint(out, value)
    }

    fun bytes(field: Int, value: ByteArray) = apply {
        varint(out, field shl 3 or 2)
        varint(out, value.size)
        out.write(value)
    }

    fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun message(field: Int, value: Proto) = bytes(field, value.toByteArray())

    fun toByteArray(): ByteArray = out.toByteArray()

    /** Uzunluk önekiyle tek seferde gönderir. */
    fun writeTo(stream: OutputStream) {
        val body = toByteArray()
        val frame = ByteArrayOutputStream()
        varint(frame, body.size)
        frame.write(body)
        stream.write(frame.toByteArray())
        stream.flush()
    }
}

/** Okunan mesaj: alan numarasına göre değerler. */
class Fields(data: ByteArray) {
    private val values = HashMap<Int, Any>()

    init {
        var index = 0
        fun next(): Long {
            var result = 0L
            var shift = 0
            while (index < data.size) {
                val byte = data[index++].toInt()
                result = result or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) break
                shift += 7
            }
            return result
        }
        while (index < data.size) {
            val tag = next().toInt()
            when (tag and 7) {
                0 -> values[tag shr 3] = next()
                1 -> index += 8
                2 -> {
                    val length = next().toInt()
                    check(length >= 0 && length <= data.size - index) { "Bozuk mesaj." }
                    values[tag shr 3] = data.copyOfRange(index, index + length)
                    index += length
                }
                5 -> index += 4
                else -> error("Bozuk mesaj.")
            }
        }
    }

    fun has(field: Int) = field in values

    fun int(field: Int) = (values[field] as? Long)?.toInt() ?: 0

    fun message(field: Int): Fields? = (values[field] as? ByteArray)?.let { Fields(it) }

    fun text(field: Int): String? = (values[field] as? ByteArray)?.toString(Charsets.UTF_8)
}

fun DataInputStream.readFrame(): Fields {
    var length = 0
    var shift = 0
    do {
        val byte = readUnsignedByte()
        length = length or ((byte and 0x7F) shl shift)
        shift += 7
    } while (byte and 0x80 != 0 && shift < 28)
    check(length in 0..MAX_FRAME) { "Bozuk mesaj." }
    return Fields(ByteArray(length).also { readFully(it) })
}

private const val MAX_FRAME = 1 shl 20

private fun varint(out: ByteArrayOutputStream, value: Int) {
    var rest = value
    while (rest and 0x7F.inv() != 0) {
        out.write(rest and 0x7F or 0x80)
        rest = rest ushr 7
    }
    out.write(rest)
}
