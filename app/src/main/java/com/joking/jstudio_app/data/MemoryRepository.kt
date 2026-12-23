package com.joking.jstudio_app.data

import android.content.Context
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.math.roundToInt

class MemoryRepository private constructor(private val db: AppDatabase) {

    private val memoryDao = db.memoryDao()
    private val summaryDao = db.memorySummaryDao()

    private val writeLock = Mutex()

    val memories: Flow<List<MemoryEntity>> = memoryDao.observeAll()

    val count: Flow<Int> = memoryDao.observeCount()

    val summary: Flow<MemorySummaryEntity?> = summaryDao.observe(SUMMARY_ID)

    suspend fun loadAll(): List<MemoryEntity> = memoryDao.getAll()

    suspend fun loadSummary(): MemorySummaryEntity? = summaryDao.get(SUMMARY_ID)

    suspend fun countMemoriesSince(since: Long): Int = memoryDao.countSince(since)

    suspend fun addIfAbsent(items: List<String>, cap: Int = MAX_TOTAL): Int = writeLock.withLock {
        val cleaned = items.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return@withLock 0
        var existing = memoryDao.getAll()
        val covered = summaryFactKeys(summaryDao.get(SUMMARY_ID)?.content.orEmpty())
        val known = existing.map { normalize(it.content) }.toMutableSet()
        val fresh = mutableListOf<String>()
        for (item in cleaned) {
            if (normalize(item) in covered) continue
            if (known.add(normalize(item))) fresh.add(item)
        }
        if (fresh.isEmpty()) return@withLock 0
        if (existing.size >= cap) {
            val consolidatedAt = summaryDao.get(SUMMARY_ID)?.consolidatedAt ?: 0L
            memoryDao.deleteOldestUpTo(consolidatedAt, cap / 2)
            existing = memoryDao.getAll()
            FileLogger.log("memory", "已达记忆上限 $cap 条，清理已汇总的旧记忆后重试（当前 ${existing.size} 条）")
        }
        val room = (cap - existing.size).coerceAtLeast(0)
        if (room <= 0) {
            FileLogger.log("memory", "已达记忆上限 $cap 条，跳过本次新增")
            return@withLock 0
        }
        val accepted = fresh.take(room)
        val now = System.currentTimeMillis()
        memoryDao.insertAll(
            accepted.map {
                MemoryEntity(
                    id = UUID.randomUUID().toString(),
                    content = it,
                    createdAt = now,
                    updatedAt = now,
                )
            },
        )
        accepted.size
    }

    suspend fun update(id: String, content: String) {
        val text = content.trim().take(MAX_CONTENT_CHARS)
        if (text.isEmpty()) return
        memoryDao.update(id, text, System.currentTimeMillis())
    }

    suspend fun delete(id: String) = writeLock.withLock {
        val target = memoryDao.getAll().firstOrNull { it.id == id }
        memoryDao.deleteById(id)
        if (target == null) return@withLock
        val summary = summaryDao.get(SUMMARY_ID) ?: return@withLock
        val key = normalize(target.content)
        val kept = summary.content.lines().filterNot { line ->
            val bare = stripFactLine(line)
            bare.isNotEmpty() && normalize(bare) == key
        }
        val next = kept.joinToString("\n").trim()
        if (next == summary.content.trim()) return@withLock
        summaryDao.upsert(
            MemorySummaryEntity(
                id = SUMMARY_ID,
                content = next,
                updatedAt = System.currentTimeMillis(),
                consolidatedAt = summary.consolidatedAt,
            ),
        )
        FileLogger.log("memory", "删除零散记忆时同步从汇总移除该条事实（汇总 ${summary.content.length} → ${next.length} 字）")
    }

    suspend fun editSummary(
        content: String,
        append: Boolean = false,
        maxChars: Int = DEFAULT_MAX_SUMMARY_CHARS,
    ): Boolean = writeLock.withLock {
        val limit = clampSummaryChars(maxChars)
        val incoming = content.trim().take(limit + 1)
        val now = System.currentTimeMillis()
        val current = summaryDao.get(SUMMARY_ID)
        val next = if (append) {
            val base = current?.content?.trim().orEmpty()
            val existing = summaryFactKeys(base)
            val added = incoming.lines()
                .filter { normalize(stripFactLine(it)) !in existing }
                .joinToString("\n")
                .trim()
            if (base.isEmpty()) added else if (added.isEmpty()) base else "$base\n$added"
        } else {
            incoming
        }
        if (next.length > limit) return@withLock false
        summaryDao.upsert(
            MemorySummaryEntity(
                id = SUMMARY_ID,
                content = next,
                updatedAt = now,
                consolidatedAt = current?.consolidatedAt ?: 0L,
            ),
        )
        true
    }

    suspend fun applyConsolidatedSummary(
        content: String,
        consolidatedAt: Long,
        maxChars: Int = DEFAULT_MAX_SUMMARY_CHARS,
        deleteIds: List<String> = emptyList(),
    ): Boolean = writeLock.withLock {
        val text = content.trim().take(clampSummaryChars(maxChars))
        if (text.isEmpty()) return@withLock false
        val now = System.currentTimeMillis()
        summaryDao.upsert(
            MemorySummaryEntity(
                id = SUMMARY_ID,
                content = text,
                updatedAt = now,
                consolidatedAt = consolidatedAt,
            ),
        )
        if (deleteIds.isNotEmpty()) {
            val deleted = memoryDao.deleteByIds(deleteIds)
            if (deleted > 0) FileLogger.log("memory", "汇总完成后按模型选择删除零散记忆 $deleted 条")
        }
        true
    }

    suspend fun clear() = writeLock.withLock {
        memoryDao.deleteAll()
        summaryDao.deleteAll()
    }

    companion object {
        const val SUMMARY_ID = "main"

        const val MAX_TOTAL = 200

        const val MAX_CONTENT_CHARS = 120

        const val DEFAULT_MAX_SUMMARY_CHARS = 5000
        const val MIN_SUMMARY_CHARS = 100
        const val MAX_SUMMARY_CHARS_LIMIT = 10000

        const val SUMMARY_CHARS_STEP = 100

        fun clampSummaryChars(value: Int): Int {
            val clamped = value.coerceIn(MIN_SUMMARY_CHARS, MAX_SUMMARY_CHARS_LIMIT)
            val ticks = clamped.toFloat() / SUMMARY_CHARS_STEP
            return ticks.roundToInt() * SUMMARY_CHARS_STEP
        }

        fun normalize(text: String): String =
            text.trim().lowercase().replace(Regex("[\\s\\p{P}\\p{S}]+"), "")

        fun summaryFactKeys(summary: String): Set<String> =
            summary.lines()
                .map { normalize(stripFactLine(it)) }
                .filter { it.isNotEmpty() }
                .toSet()

        fun stripFactLine(line: String): String = line.trim()
            .trimStart('-', '*', '•', '#').trim()
            .replace(Regex("^\\d+[.、)]\\s*"), "").trim()

        @Volatile
        private var INSTANCE: MemoryRepository? = null

        fun getInstance(context: Context): MemoryRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: MemoryRepository(AppDatabase.getInstance(context)).also { INSTANCE = it }
            }
    }
}