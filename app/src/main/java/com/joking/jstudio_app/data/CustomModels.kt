package com.joking.jstudio_app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object CustomModels {

    private val _models = MutableStateFlow<List<RemoteModelEntry>>(emptyList())
    val models: StateFlow<List<RemoteModelEntry>> = _models.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val mutex = Mutex()

    private var initialized = false

    @Volatile
    private var storeFile: File? = null


    private const val MAX_MODELS = 1200

    suspend fun init(context: Context) {
        mutex.withLock {
            if (initialized) return@withLock
            val file = File(context.applicationContext.filesDir, "custom_models.json")
            storeFile = file
            val loaded = withContext(Dispatchers.IO) {
                if (!file.isFile) {
                    emptyList<RemoteModelEntry>() to false
                } else {
                    runCatching { parse(file.readText()) }
                        .getOrElse { emptyList<RemoteModelEntry>() to false }
                }
            }
            _models.value = loaded.first
            initialized = true
            _ready.value = true
            if (loaded.second) persistLocked(loaded.first)
        }
    }

    suspend fun save(entry: RemoteModelEntry): Boolean {
        val clean = validate(entry) ?: return false
        return mutex.withLock {
            val current = _models.value
            val next = if (current.any { it.id == clean.id }) {
                current.map { if (it.id == clean.id) clean else it }
            } else {
                current + clean
            }
            persistLocked(next)
        }
    }

    suspend fun saveAll(entries: List<RemoteModelEntry>): Boolean {
        if (entries.isEmpty()) return true
        val cleaned = entries.map { validate(it) ?: return false }
        return mutex.withLock {
            val merged = LinkedHashMap<String, RemoteModelEntry>()
            _models.value.forEach { merged[it.id] = it }
            cleaned.forEach { merged[it.id] = it }
            if (merged.size > MAX_MODELS) return@withLock false
            persistLocked(merged.values.toList())
        }
    }

    suspend fun replaceProviderModels(providerId: String, entries: List<RemoteModelEntry>): Boolean {
        val cleanProviderId = ModelEndpointPolicy.sanitizeText(providerId, ModelEndpointPolicy.MAX_ID_LENGTH)
        if (cleanProviderId.isEmpty()) return false
        if (entries.size > MAX_MODELS) return false
        val cleaned = entries.map { validate(it.copy(providerId = cleanProviderId)) ?: return false }
        return mutex.withLock {
            val next = _models.value.filterNot { it.providerId == cleanProviderId } + cleaned
            if (next.size > MAX_MODELS) return@withLock false
            persistLocked(next)
        }
    }

    suspend fun removeByProvider(providerId: String): Boolean {
        val cleanProviderId = ModelEndpointPolicy.sanitizeText(providerId, ModelEndpointPolicy.MAX_ID_LENGTH)
        if (cleanProviderId.isEmpty()) return false
        return mutex.withLock {
            persistLocked(_models.value.filterNot { it.providerId == cleanProviderId })
        }
    }

    suspend fun remove(id: String): Boolean = mutex.withLock {
        persistLocked(_models.value.filterNot { it.id == id })
    }

    fun find(id: String): RemoteModelEntry? =
        if (id.isEmpty()) null else _models.value.firstOrNull { it.id == id }

    fun newId(): String = "custom-" + System.currentTimeMillis()

    private fun validate(entry: RemoteModelEntry): RemoteModelEntry? {
        val id = ModelEndpointPolicy.sanitizeId(entry.id) ?: return null

        val name = ModelEndpointPolicy.sanitizeText(entry.name, ModelEndpointPolicy.MAX_NAME_LENGTH)
        if (name.isEmpty()) return null
        val upstreamModelId = ModelEndpointPolicy.sanitizeText(
            entry.upstreamModelId,
            ModelEndpointPolicy.MAX_MODEL_LENGTH,
        )
        if (upstreamModelId.isEmpty()) return null

        val baseUrl = when (
            val result = ModelEndpointPolicy.checkBaseUrl(entry.baseUrl, ModelEndpointPolicy.Source.CUSTOM)
        ) {
            is ModelEndpointPolicy.UrlResult.Valid -> result.normalized
            is ModelEndpointPolicy.UrlResult.Invalid -> return null
        }

        val key = ModelEndpointPolicy.sanitizeKey(entry.key, ModelEndpointPolicy.Source.CUSTOM) ?: return null
        val provider = ModelEndpointPolicy.sanitizeText(entry.provider, ModelEndpointPolicy.MAX_PROVIDER_LENGTH)
        val providerId = ModelEndpointPolicy.sanitizeText(entry.providerId, ModelEndpointPolicy.MAX_ID_LENGTH)
        val apiType = ModelEndpointPolicy.sanitizeText(entry.apiType, ModelEndpointPolicy.MAX_API_TYPE_LENGTH)
        val category = ModelCategory.normalize(entry.category)
        val usageResetAt = ModelEndpointPolicy.sanitizeText(entry.usageResetAt, 64)

        val tags = entry.tags
            .map { ModelEndpointPolicy.sanitizeText(it, ModelEndpointPolicy.MAX_TAG_LENGTH) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(ModelEndpointPolicy.MAX_TAGS)

        val thinkingLevels = ThinkingLevels.sanitize(entry.thinkingLevels)

        return entry.copy(
            id = id,
            name = name,
            baseUrl = baseUrl,
            apiType = apiType,
            category = category,
            upstreamModelId = upstreamModelId,
            contextLength = ModelEndpointPolicy.clampInt(
                entry.contextLength,
                ModelEndpointPolicy.MAX_CONTEXT_LENGTH,
            ),
            outputLength = ModelEndpointPolicy.clampInt(
                entry.outputLength,
                ModelEndpointPolicy.MAX_OUTPUT_LENGTH,
            ),
            key = key,
            tags = tags,
            thinkingLevels = thinkingLevels,
            provider = provider,
            providerId = providerId,
            dailyMinutes = ModelEndpointPolicy.clampInt(entry.dailyMinutes, ModelEndpointPolicy.MAX_MINUTES),
            weeklyMinutes = ModelEndpointPolicy.clampInt(entry.weeklyMinutes, ModelEndpointPolicy.MAX_MINUTES),
            monthlyMinutes = ModelEndpointPolicy.clampInt(entry.monthlyMinutes, ModelEndpointPolicy.MAX_MINUTES),
            usageResetAt = usageResetAt,
        )
    }

    private suspend fun persistLocked(list: List<RemoteModelEntry>): Boolean {
        val file = storeFile ?: return false
        val text = serialize(list) ?: return false
        val ok = withContext(Dispatchers.IO) { writeAtomically(file, text) }
        if (ok) _models.value = list
        return ok
    }

    private fun serialize(list: List<RemoteModelEntry>): String? = runCatching {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        JSONObject().put("models", arr).toString()
    }.getOrNull()

    private fun writeAtomically(target: File, text: String): Boolean {
        val tmp = File(target.parentFile, target.name + ".tmp")
        return runCatching {
            tmp.writeText(text)
            if (!tmp.renameTo(target)) error("rename failed")
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

    private fun toJson(e: RemoteModelEntry): JSONObject = JSONObject().apply {
        put("id", e.id)
        put("name", e.name)
        put("provider", e.provider)
        put("provider_id", e.providerId)
        put("base_url", e.baseUrl)
        put("api_type", e.apiType)
        put("model", e.upstreamModelId)
        put("context_length", e.contextLength)
        put("output_length", e.outputLength)
        if (!SecretStore.putKey(this, e.key)) error("model key encryption failed")
        put("tags", JSONArray(e.tags))
        put("thinking_levels", JSONArray(e.thinkingLevels))
        put("daily_minutes", e.dailyMinutes)
        put("weekly_minutes", e.weeklyMinutes)
        put("monthly_minutes", e.monthlyMinutes)
        put("usage_reset_at", e.usageResetAt)
        put("image_input", e.imageInput)
        put("tools", e.tools)
        put("reasoning_mode", e.reasoningMode)
        put("category", ModelCategory.normalize(e.category))
    }

    private fun parse(text: String): Pair<List<RemoteModelEntry>, Boolean> = runCatching {
        val arr = JSONObject(text).optJSONArray("models")
            ?: return@runCatching emptyList<RemoteModelEntry>() to false
        var legacyPlainKey = false
        val entries = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            if (o.optString("key", "").isNotBlank()) legacyPlainKey = true
            val id = o.optString("id").trim()
            val baseUrl = o.optString("base_url").trim()
            val upstreamModelId = o.optString("model").trim()
            if (id.isEmpty() || baseUrl.isEmpty() || upstreamModelId.isEmpty()) {
                return@mapNotNull null
            }
            RemoteModelEntry(
                id = id,
                name = o.optString("name").trim().ifBlank { upstreamModelId },
                baseUrl = baseUrl,
                apiType = o.optString("api_type").trim().ifBlank { "openai" },
                upstreamModelId = upstreamModelId,
                contextLength = o.optInt("context_length", 0),
                outputLength = o.optInt("output_length", 0),
                key = SecretStore.readKey(o),
                tags = o.optJSONArray("tags")?.let { t ->
                    (0 until t.length()).mapNotNull { idx ->
                        t.optString(idx).trim().takeIf { it.isNotEmpty() }
                    }
                }.orEmpty(),
                thinkingLevels = o.optJSONArray("thinking_levels")?.let { t ->
                    ThinkingLevels.sanitize((0 until t.length()).map { idx -> t.optString(idx) })
                }.orEmpty(),
                provider = o.optString("provider").trim(),
                providerId = o.optString("provider_id").trim(),
                dailyMinutes = o.optInt("daily_minutes", 0).coerceAtLeast(0),
                weeklyMinutes = o.optInt("weekly_minutes", 0).coerceAtLeast(0),
                monthlyMinutes = o.optInt("monthly_minutes", 0).coerceAtLeast(0),
                usageResetAt = o.optString("usage_reset_at").trim(),
                imageInput = o.optBoolean("image_input", false),
                tools = o.optBoolean("tools", true),
                reasoningMode = o.optString("reasoning_mode").trim().lowercase(),
                category = ModelCategory.normalize(o.optString("category")),
            )
        }
        entries to legacyPlainKey
    }.getOrDefault(emptyList<RemoteModelEntry>() to false)
}
