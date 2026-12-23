package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.ui.detectTextCharset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okio.BufferedSource
import okio.ByteString
import okio.buffer
import okio.source
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.Charset

internal class LargeFileReader private constructor(
    val file: File,
    val charset: Charset,
    val stats: FileStats,
    private val anchorChars: LongArray,
    private val anchorBytes: LongArray,
    private val anchorLines: LongArray,
) {

    suspend fun readChars(charStart: Long, count: Int): ReadChars {
        currentCoroutineContext().ensureActive()
        if (count <= 0 || charStart >= stats.chars) return ReadChars("", false)
        val fileLen = file.length()
        val anchor = nearestAnchor(charStart)
        val bytePos = anchor.second
        val skipChars = (charStart - anchor.first).toInt()
        val want = count + skipChars
        var windowBytes = (want.toLong() * 3 + 128).coerceAtMost(fileLen - bytePos)
        while (true) {
            currentCoroutineContext().ensureActive()
            val decoded = decodeWindow(bytePos, windowBytes)
            if (decoded.length >= want || bytePos + windowBytes >= fileLen) {
                val from = skipChars.coerceAtMost(decoded.length)
                val to = want.coerceAtMost(decoded.length)
                val text = decoded.substring(from, to)
                return ReadChars(text, charStart + text.length < stats.chars)
            }
            windowBytes = (windowBytes * 2).coerceAtMost(fileLen - bytePos)
        }
    }

    suspend fun lineRangeAt(charStart: Long, batchText: String): Pair<Long, Long>? {
        if (stats.binary || batchText.isEmpty() || charStart >= stats.chars) return null
        var lo = 0
        var hi = anchorChars.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (anchorChars[mid] <= charStart) lo = mid else hi = mid - 1
        }
        val gapChars = (charStart - anchorChars[lo]).toInt()
        val startLine = if (gapChars > 0) {
            anchorLines[lo] + countLineTerminators(decodeChars(anchorBytes[lo], gapChars))
        } else {
            anchorLines[lo]
        }
        val terminators = countLineTerminators(batchText)
        val endLine = if (batchText.endsWith("\n") || batchText.endsWith("\r")) {
            startLine + terminators - 1
        } else {
            startLine + terminators
        }
        return startLine.coerceAtLeast(1) to endLine.coerceAtLeast(startLine)
    }

    private fun decodeChars(bytePos: Long, count: Int): String {
        val fileLen = file.length()
        var windowBytes = (count.toLong() * 3 + 128).coerceAtMost(fileLen - bytePos)
        while (true) {
            val decoded = decodeWindow(bytePos, windowBytes)
            if (decoded.length >= count || bytePos + windowBytes >= fileLen) {
                return decoded.substring(0, count.coerceAtMost(decoded.length))
            }
            windowBytes = (windowBytes * 2).coerceAtMost(fileLen - bytePos)
        }
    }

    fun lineFlow(): Flow<LineAt> = flow {
        val walk = LineWalk()
        file.source().buffer().use { src ->
            walkLines(src, charset, walk) {
                currentCoroutineContext().ensureActive()
                emit(LineAt(walk.lineNo, walk.charPos, walk.text))
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun decodeWindow(bytePos: Long, byteCount: Long): String {
        if (byteCount <= 0) return ""
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(bytePos)
            val bytes = ByteArray(byteCount.toInt())
            var read = 0
            while (read < bytes.size) {
                val n = raf.read(bytes, read, bytes.size - read)
                if (n < 0) break
                read += n
            }
            return String(bytes, 0, read, charset)
        }
    }

    private fun nearestAnchor(charStart: Long): Pair<Long, Long> {
        var lo = 0
        var hi = anchorChars.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (anchorChars[mid] <= charStart) lo = mid else hi = mid - 1
        }
        return anchorChars[lo] to anchorBytes[lo]
    }

    internal companion object {

        private val LF_CR: ByteString = ByteString.of(0x0A, 0x0D)

        private const val HEAD_BYTES = 120_000

        private const val SAMPLE_CHARS = 6000

        private var cachedPath: String? = null
        private var cachedModified = 0L
        private var cachedSize = 0L
        private var cached: LargeFileReader? = null

        @Synchronized
        fun of(file: File): LargeFileReader {
            cached?.let {
                if (cachedPath == file.absolutePath && cachedModified == file.lastModified() &&
                    cachedSize == file.length()
                ) return it
            }
            val opened = open(file)
            cachedPath = file.absolutePath
            cachedModified = file.lastModified()
            cachedSize = file.length()
            cached = opened
            return opened
        }

        private fun open(file: File): LargeFileReader {
            val fileLen = file.length()
            val headSize = minOf(fileLen, HEAD_BYTES.toLong()).toInt()
            val head = file.source().buffer().use { src ->
                if (headSize == 0) ByteArray(0) else src.readByteArray(headSize.toLong())
            }
            val charset = detectTextCharset(head, truncated = fileLen > headSize)
            val anchorChars = ArrayList<Long>(64)
            val anchorBytes = ArrayList<Long>(64)
            val anchorLines = ArrayList<Long>(64)
            anchorChars.add(0L)
            anchorBytes.add(0L)
            anchorLines.add(1L)
            var nextAnchor = READ_FILE_BATCH_CHARS.toLong()
            val sample = StringBuilder(SAMPLE_CHARS)
            val walk = LineWalk()
            file.source().buffer().use { src ->
                walkLines(src, charset, walk) {
                    if (walk.charPos >= nextAnchor) {
                        anchorChars.add(walk.charPos)
                        anchorBytes.add(walk.bytePos)
                        anchorLines.add(walk.lineNo)
                        nextAnchor = walk.charPos + READ_FILE_BATCH_CHARS
                    }
                    if (sample.length < SAMPLE_CHARS) {
                        sample.append(walk.text, 0, minOf(walk.text.length, SAMPLE_CHARS - sample.length))
                    }
                }
            }
            val totalChars = walk.totalChars
            val binary = looksLikeBinaryText(sample.toString())
            return LargeFileReader(
                file, charset,
                FileStats(totalChars, walk.lineNo, charset, binary),
                anchorChars.toLongArray(), anchorBytes.toLongArray(),
                anchorLines.toLongArray(),
            )
        }

        private inline fun walkLines(
            src: BufferedSource,
            charset: Charset,
            walk: LineWalk,
            onLine: (LineWalk) -> Unit,
        ) {
            walk.reset()
            while (true) {
                val term = src.indexOfElement(LF_CR)
                if (term == -1L) {
                    val rest = src.readByteString()
                    if (rest.size > 0L) {
                        walk.lineNo++
                        walk.text = rest.string(charset)
                        walk.termChars = 0
                        onLine(walk)
                        walk.totalChars = walk.charPos + walk.text.length
                    }
                    return
                }
                walk.lineNo++
                walk.text = if (term > 0) src.readByteString(term).string(charset) else ""
                val termBytes = readTerminator(src)
                onLine(walk)
                walk.termChars = if (termBytes >= 2) 2 else 1
                walk.charPos += walk.text.length + walk.termChars
                walk.bytePos += term + termBytes
                walk.totalChars = walk.charPos
            }
        }

        private fun readTerminator(src: BufferedSource): Int {
            val first = src.readByte()
            if (first != 0x0D.toByte()) return 1
            return if (src.request(1) && src.buffer[0L] == 0x0A.toByte()) {
                src.skip(1)
                2
            } else 1
        }
    }
}

private class LineWalk {    var lineNo = 0L
    var charPos = 0L
    var bytePos = 0L
    var text = ""
    var termChars = 0

    var totalChars = 0L

    fun reset() {
        lineNo = 0L
        charPos = 0L
        bytePos = 0L
        text = ""
        termChars = 0
        totalChars = 0L
    }
}

internal data class LineAt(val lineNo: Long, val charPos: Long, val text: String)

internal fun countLineTerminators(text: String): Long {
    var count = 0L
    var i = 0
    val n = text.length
    while (i < n) {
        when (text[i]) {
            '\n' -> { count++; i++ }
            '\r' -> {
                count++
                i += if (i + 1 < n && text[i + 1] == '\n') 2 else 1
            }
            else -> i++
        }
    }
    return count
}

internal data class ReadChars(val text: String, val hasMore: Boolean)

internal fun lineFlowOfText(text: String): Flow<LineAt> = flow {
    var lineNo = 0L
    var charPos = 0L
    var i = 0
    while (i < text.length) {
        val nl = text.indexOf('\n', i)
        val cr = text.indexOf('\r', i)
        val end = when {
            nl < 0 && cr < 0 -> -1
            nl < 0 -> cr
            cr < 0 -> nl
            else -> minOf(nl, cr)
        }
        lineNo++
        if (end < 0) {
            emit(LineAt(lineNo, charPos, text.substring(i)))
            return@flow
        }
        emit(LineAt(lineNo, charPos, text.substring(i, end)))
        var next = end + 1
        var termChars = 1
        if (text[end] == '\r' && next < text.length && text[next] == '\n') {
            next++
            termChars = 2
        }
        charPos += (end - i) + termChars
        i = next
    }
}.flowOn(Dispatchers.Default)
