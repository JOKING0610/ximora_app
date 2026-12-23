package com.joking.jstudio_app.builder.build

import java.io.File
import java.io.RandomAccessFile

object ZipAligner {

    private const val SIG_LOCAL = 0x04034B50
    private const val SIG_CENTRAL = 0x02014b50.toInt()
    private const val SIG_EOCD = 0x06054b50.toInt()

    private const val METHOD_STORED = 0

    fun align(src: File, dst: File) {
        if (dst.exists()) dst.delete()
        val eocd = readEocd(src)
        val cdOffset = eocd.cdOffset
        val cdLen = eocd.cdSize
        val entries = readCentralDirectory(src, cdOffset, cdLen)
        RandomAccessFile(dst, "rw").use { out ->
            out.setLength(0L)
            val newOffsets = HashMap<String, Long>(entries.size)
            val padByIndex = IntArray(entries.size)
            var offset = 0L
            for ((idx, e) in entries.withIndex()) {
                val pad = if (e.method == METHOD_STORED) {
                    ((4 - ((offset + 30L + e.name.size + e.extra.size) % 4L)) % 4L).toInt()
                } else {
                    0
                }
                padByIndex[idx] = pad
                val extra = if (pad == 0) e.extra else e.extra.copyOf(e.extra.size + pad)
                val entryStart = offset
                val csize = if (e.method == METHOD_STORED) e.size else e.compressedSize
                out.writeIntLe(SIG_LOCAL)
                out.writeShortLe(20)
                out.writeShortLe(0)
                out.writeShortLe(e.method)
                out.writeShortLe(0)
                out.writeShortLe(0)
                out.writeIntLe(e.crc)
                out.writeIntLe(csize)
                out.writeIntLe(e.size)
                out.writeShortLe(e.name.size)
                out.writeShortLe(extra.size)
                out.write(e.name)
                out.write(extra)
                if (e.method == METHOD_STORED) {
                    src.readBytes(e.offset + 30 + e.name.size + e.extra.size, e.size, out)
                    offset += 30L + e.name.size + extra.size + e.size
                } else {
                    src.readBytes(e.offset + 30 + e.name.size + e.extra.size, e.compressedSize, out)
                    offset += 30L + e.name.size + extra.size + e.compressedSize
                }
                newOffsets[e.key] = entryStart
            }
            writeCentralDirectory(src, cdOffset, entries, padByIndex, newOffsets, out)
        }
    }

    fun misalignment(apk: File, entryName: String): String? {
        RandomAccessFile(apk, "r").use { raf ->
            val eocd = readEocd(apk)
            val entries = readCentralDirectory(apk, eocd.cdOffset, eocd.cdSize)
            val e = entries.firstOrNull { it.key == entryName } ?: return "条目缺失"
            if (e.method != METHOD_STORED) return "resources.arsc 被压缩（必须 STORED）"
            raf.seek(e.offset)
            val lh = ByteArray(30)
            raf.fill(lh)
            if (le16(lh, 26) != e.name.size) return "resources.arsc local/central 名称长度不一致"
            val localExtraLen = le16(lh, 28)
            val dataOffset = e.offset + 30 + e.name.size + localExtraLen
            return if (dataOffset % 4L != 0L) "resources.arsc 未 4 字节对齐（offset=$dataOffset）" else null
        }
    }

    fun bytesContains(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.size > haystack.size) return false
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }


    private class Eocd(val cdOffset: Long, val cdSize: Long)

    private class Entry(
        val key: String,
        val name: ByteArray,
        val method: Int,
        val crc: Int,
        val size: Int,
        val compressedSize: Int,
        val extra: ByteArray,
        val offset: Long,
    )

    private fun readEocd(f: File): Eocd {
        val len = f.length()
        require(len > 22) { "zip too small: ${f.name}" }
        val scanFrom = (len - 22 - 65536).coerceAtLeast(0L)
        RandomAccessFile(f, "r").use { raf ->
            raf.seek(scanFrom)
            val tail = ByteArray((len - scanFrom).toInt())
            raf.fill(tail)
            for (i in (tail.size - 4) downTo 0) {
                if (tail[i] == 0x50.toByte() && tail[i + 1] == 0x4B.toByte() &&
                    tail[i + 2] == 0x05.toByte() && tail[i + 3] == 0x06.toByte()
                ) {
                    val sig = ((tail[i + 3].toInt() and 0xff) shl 24) or
                        ((tail[i + 2].toInt() and 0xff) shl 16) or
                        ((tail[i + 1].toInt() and 0xff) shl 8) or
                        (tail[i].toInt() and 0xff)
                    check(sig == SIG_EOCD) { "EOCD sig mismatch" }
                    val cdSize = le32(tail, i + 12).toLong() and 0xffffffffL
                    val cdOffset = le32(tail, i + 16).toLong() and 0xffffffffL
                    return Eocd(cdOffset, cdSize)
                }
            }
        }
        error("EOCD not found in ${f.name}")
    }

    private fun readCentralDirectory(f: File, cdOffset: Long, cdSize: Long): List<Entry> {
        val out = ArrayList<Entry>((cdSize / 64).toInt().coerceAtLeast(4))
        RandomAccessFile(f, "r").use { raf ->
            raf.seek(cdOffset)
            var pos = cdOffset
            while (pos < cdOffset + cdSize) {
                val buf = ByteArray(46)
                raf.fill(buf)
                check(le32(buf, 0) == SIG_CENTRAL) { "bad central entry at $pos" }
                val method = le16(buf, 10)
                val crc = le32(buf, 16)
                val compSize = le32(buf, 20)
                val size = le32(buf, 24)
                val nameLen = le16(buf, 28)
                val extraLen = le16(buf, 30)
                val commentLen = le16(buf, 32)
                val offset = le32(buf, 42).toLong() and 0xffffffffL
                val name = ByteArray(nameLen).also { raf.fill(it) }
                val extra = ByteArray(extraLen).also { raf.fill(it) }
                raf.skipBytes(commentLen)
                pos += 46L + nameLen + extraLen + commentLen
                out.add(
                    Entry(
                        key = String(name),
                        name = name,
                        method = method,
                        crc = crc,
                        size = size,
                        compressedSize = compSize,
                        extra = extra,
                        offset = offset,
                    ),
                )
            }
        }
        return out
    }

    private fun writeCentralDirectory(
        src: File,
        cdOffset: Long,
        entries: List<Entry>,
        padByIndex: IntArray,
        newOffsets: Map<String, Long>,
        out: RandomAccessFile,
    ) {
        RandomAccessFile(src, "r").use { raf ->
            var pos = cdOffset
            val cdStart = out.length()
            var cdLen = 0L
            for ((idx, e) in entries.withIndex()) {
                raf.seek(pos)
                val head = ByteArray(46)
                raf.fill(head)
                val nameLen = le16(head, 28)
                val extraLen = le16(head, 30)
                val commentLen = le16(head, 32)
                val name = ByteArray(nameLen).also { raf.fill(it) }
                val extra = ByteArray(extraLen).also { raf.fill(it) }
                val comment = ByteArray(commentLen).also { raf.fill(it) }
                pos += 46L + nameLen + extraLen + commentLen
                val newOffset = newOffsets[e.key] ?: e.offset
                val madeBy = le16(head, 4)
                val verNeeded = le16(head, 6)
                val pad = padByIndex.getOrNull(idx) ?: 0
                val extraOut = if (pad == 0) extra else extra.copyOf(extra.size + pad)
                out.writeIntLe(SIG_CENTRAL)
                out.writeShortLe(madeBy)
                out.writeShortLe(verNeeded)
                out.writeShortLe(0)
                out.writeShortLe(e.method)
                out.writeShortLe(0)
                out.writeShortLe(0)
                out.writeIntLe(e.crc)
                out.writeIntLe(e.compressedSize)
                out.writeIntLe(e.size)
                out.writeShortLe(name.size)
                out.writeShortLe(extraOut.size)
                out.writeShortLe(comment.size)
                out.writeShortLe(0)
                out.writeShortLe(0)
                out.writeIntLe(0)
                out.writeIntLe(newOffset.toInt())
                out.write(name)
                out.write(extraOut)
                out.write(comment)
                cdLen += 46L + name.size + extraOut.size + comment.size
            }
            out.writeIntLe(SIG_EOCD)
            out.writeIntLe(0)
            out.writeShortLe(entries.size)
            out.writeShortLe(entries.size)
            out.writeIntLe(cdLen.toInt())
            out.writeIntLe(cdStart.toInt())
            out.writeShortLe(0)
        }
    }

    private fun RandomAccessFile.writeIntLe(v: Int) {
        write((v and 0xff).toInt())
        write(((v ushr 8) and 0xff).toInt())
        write(((v ushr 16) and 0xff).toInt())
        write(((v ushr 24) and 0xff).toInt())
    }

    private fun RandomAccessFile.writeShortLe(v: Int) {
        write((v and 0xff).toInt())
        write(((v ushr 8) and 0xff).toInt())
    }

    private fun RandomAccessFile.fill(buf: ByteArray) {
        var left = buf.size
        var off = 0
        while (left > 0) {
            val n = read(buf, off, left)
            if (n < 0) throw java.io.EOFException("unexpected EOF while parsing zip")
            off += n
            left -= n
        }
    }

    private fun le16(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8)
    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xff) or
            ((b[o + 1].toInt() and 0xff) shl 8) or
            ((b[o + 2].toInt() and 0xff) shl 16) or
            ((b[o + 3].toInt() and 0xff) shl 24)

    private fun File.readBytes(from: Long, len: Int, out: RandomAccessFile) {
        if (len <= 0) return
        RandomAccessFile(this, "r").use { in_ ->
            in_.seek(from)
            val buf = ByteArray(minOf(len, 64 * 1024))
            var left = len
            while (left > 0) {
                val n = in_.read(buf, 0, minOf(left, buf.size))
                if (n < 0) break
                out.write(buf, 0, n)
                left -= n
            }
        }
    }
}
