package com.joking.jstudio_app.data

import android.content.Context
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class ScreenSkillRepository private constructor(private val db: AppDatabase) {

    private val dao = db.screenSkillDao()
    private val json = Json { ignoreUnknownKeys = true }

    val skills: Flow<List<ScreenSkillEntity>> = dao.observeAll()

    val skillCount: Flow<Int> = dao.observeCount()

    suspend fun loadAll(): List<ScreenSkillEntity> = dao.getAll()

    suspend fun count(): Int = dao.count()

    suspend fun remember(
        appLabel: String,
        packageName: String?,
        goal: String,
        steps: List<String>,
    ): ScreenSkillEntity? {
        val g = goal.trim()
        val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }
        if (g.isEmpty() || cleanSteps.isEmpty()) return null
        val label = appLabel.trim().ifBlank { packageName.orEmpty() }
        val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() }
        val now = System.currentTimeMillis()
        val existing = dao.findSame(g, pkg, label)
        val entity = ScreenSkillEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            appLabel = label,
            packageName = pkg,
            goal = g.take(MAX_GOAL_CHARS),
            stepsJson = json.encodeToString(cleanSteps.map { it.take(MAX_STEP_CHARS) }),
            useCount = existing?.useCount ?: 0,
            lastUsedAt = existing?.lastUsedAt ?: 0,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        dao.upsert(entity)
        dao.prune(MAX_TOTAL)
        FileLogger.log(
            "screen_skill",
            if (existing == null) "记住屏幕技能：[$label] $g（${cleanSteps.size} 步）"
            else "更新屏幕技能：[$label] $g（${cleanSteps.size} 步）",
        )
        return entity
    }

    suspend fun forget(id: String) = dao.deleteById(id)

    suspend fun clear() = dao.deleteAll()

    suspend fun update(id: String, app: String, goal: String, steps: List<String>): ScreenSkillEntity? {
        val existing = dao.getById(id) ?: return null
        val g = goal.trim()
        val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }
        if (g.isEmpty() || cleanSteps.isEmpty()) return null
        val (label, pkg) = splitApp(app)
        val entity = existing.copy(
            appLabel = label.ifBlank { pkg.orEmpty() },
            packageName = pkg,
            goal = g.take(MAX_GOAL_CHARS),
            stepsJson = json.encodeToString(cleanSteps.map { it.take(MAX_STEP_CHARS) }),
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsert(entity)
        FileLogger.log("screen_skill", "编辑屏幕技能：[${entity.appLabel}] ${entity.goal}（${cleanSteps.size} 步）")
        return entity
    }

    suspend fun addManual(app: String, goal: String, steps: List<String>): ScreenSkillEntity? {
        val (label, pkg) = splitApp(app)
        return remember(appLabel = label, packageName = pkg, goal = goal, steps = steps)
    }

    suspend fun markUsed(id: String) = dao.markUsed(id, System.currentTimeMillis())

    suspend fun recall(query: String, appLabel: String = "", packageName: String = "", limit: Int = 3): List<ScreenSkillEntity> {
        val all = runCatching { dao.getAll() }.getOrDefault(emptyList())
        if (all.isEmpty()) return emptyList()
        val q = query.trim()
        if (q.isEmpty() && appLabel.isBlank() && packageName.isBlank()) return emptyList()
        val haystack = buildString {
            append(q)
            if (appLabel.isNotBlank()) append(' ').append(appLabel)
            if (packageName.isNotBlank()) append(' ').append(packageName)
        }
        return all
            .map { it to scoreSkill(
                skillGoal = it.goal,
                skillAppLabel = it.appLabel,
                skillPackageName = it.packageName,
                haystack = haystack,
                appLabel = appLabel,
                packageName = packageName,
            ) }
            .filter { it.second >= MATCH_MIN_SCORE }
            .sortedWith(compareByDescending<Pair<ScreenSkillEntity, Double>> { it.second }
                .thenByDescending { it.first.updatedAt })
            .take(limit)
            .map { it.first }
    }

    suspend fun buildPromptBlock(skills: List<ScreenSkillEntity>): String? {
        if (skills.isEmpty()) return null
        return buildString {
            append("【你以前在这个场景里学会的做法】\n")
            skills.forEach { s ->
                val where = s.appLabel.ifBlank { s.packageName.orEmpty() }
                append("- ").append(if (where.isBlank()) "" else "在「$where」里，").append(s.goal).append("：")
                append(decodeSteps(s).joinToString(" → ").take(PROMPT_STEPS_CHARS))
                append('\n')
            }
            append("（这是你自己记下的经验，可直接参考；界面变了就按实际情况调整，不要硬套。）")
        }
    }

    fun decodeSteps(skill: ScreenSkillEntity): List<String> = runCatching {
        json.decodeFromString<List<String>>(skill.stepsJson)
    }.getOrDefault(emptyList())

    companion object {
        const val MAX_TOTAL = 120

        const val MAX_GOAL_CHARS = 200
        const val MAX_STEP_CHARS = 200

        const val MATCH_MIN_SCORE = 0.25

        const val APP_MATCH_BONUS = 0.5

        private const val PROMPT_STEPS_CHARS = 300

        fun splitApp(app: String): Pair<String, String?> {
            val a = app.trim()
            val looksLikePackage = a.contains('.') && a.none { it.isWhitespace() } && a.length > 3
            return if (looksLikePackage) "" to a else a to null
        }

        fun scoreSkill(
            skillGoal: String,
            skillAppLabel: String,
            skillPackageName: String?,
            haystack: String,
            appLabel: String,
            packageName: String,
        ): Double {
            val goalScore = overlapScore(skillGoal, haystack)
            val appHit = (appLabel.isNotBlank() && skillAppLabel.isNotBlank() &&
                (skillAppLabel.contains(appLabel, true) || appLabel.contains(skillAppLabel, true))) ||
                (packageName.isNotBlank() && skillPackageName == packageName)
            return goalScore + if (appHit) APP_MATCH_BONUS else 0.0
        }

        private fun tokenize(text: String): List<String> {
            val out = LinkedHashSet<String>()
            val word = StringBuilder()
            for (c in text) {
                if (c.isLetterOrDigit()) {
                    word.append(c)
                } else {
                    if (word.length >= 2) out.add(word.toString().lowercase())
                    word.setLength(0)
                }
            }
            if (word.length >= 2) out.add(word.toString().lowercase())
            val clean = text.filter { it.isLetterOrDigit() }
            for (i in 0 until clean.length - 1) out.add(clean.substring(i, i + 2).lowercase())
            return out.toList()
        }

        private fun overlapScore(source: String, target: String): Double {
            val tokens = tokenize(source)
            if (tokens.isEmpty()) return 0.0
            val hit = tokens.count { target.contains(it) }
            return hit.toDouble() / tokens.size
        }

        @Volatile
        private var INSTANCE: ScreenSkillRepository? = null

        fun getInstance(context: Context): ScreenSkillRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: ScreenSkillRepository(AppDatabase.getInstance(context)).also { INSTANCE = it }
            }
    }
}
