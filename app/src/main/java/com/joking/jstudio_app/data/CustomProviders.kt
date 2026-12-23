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

data class CustomProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val key: String = "",
    val apiType: String = "openai",
    val contextLength: Int = 0,
    val outputLength: Int = 0,
    val thinkingLevels: List<String> = emptyList(),
    val reasoningMode: String = "auto",
)

object CustomProviders {

    private const val MAX_PROVIDERS = 64

    private val _providers = MutableStateFlow<List<CustomProvider>>(emptyList())
    val providers: StateFlow<List<CustomProvider>> = _providers.asStateFlow()

    private val mutex = Mutex()


    private var initialized = false

    @Volatile
    private var storeFile: File? = null

    suspend fun init(context: Context) {
        mutex.withLock {
            if (initialized) return@withLock
            val file = File(context.applicationContext.filesDir, "custom_providers.json")
            storeFile = file
            val loaded = withContext(Dispatchers.IO) {
                if (!file.isFile) {
                    emptyList<CustomProvider>() to false
                } else {
                    runCatching { parse(file.readText()) }
                        .getOrElse { emptyList<CustomProvider>() to false }
                }
            }
            _providers.value = loaded.first
            initialized = true
            if (loaded.second) persistLocked(loaded.first)
        }
    }

    suspend fun save(provider: CustomProvider): Boolean {
        val clean = validate(provider) ?: return false
        return mutex.withLock {
            val current = _providers.value
            val next = if (current.any { it.id == clean.id }) {
                current.map { if (it.id == clean.id) clean else it }
            } else {
                if (current.size >= MAX_PROVIDERS) return@withLock false
                current + clean
            }
            persistLocked(next)
        }
    }

    suspend fun remove(id: String): Boolean = mutex.withLock {
        persistLocked(_providers.value.filterNot { it.id == id })
    }

    fun find(id: String): CustomProvider? =
        if (id.isEmpty()) null else _providers.value.firstOrNull { it.id == id }

    fun newId(): String = "prov-" + System.currentTimeMillis()

    private fun validate(provider: CustomProvider): CustomProvider? {
        val id = ModelEndpointPolicy.sanitizeId(provider.id) ?: return null
        val name = ModelEndpointPolicy.sanitizeText(provider.name, ModelEndpointPolicy.MAX_NAME_LENGTH)
        if (name.isEmpty()) return null
        val baseUrl = when (
            val result = ModelEndpointPolicy.checkBaseUrl(provider.baseUrl, ModelEndpointPolicy.Source.CUSTOM)
        ) {
            is ModelEndpointPolicy.UrlResult.Valid -> result.normalized
            is ModelEndpointPolicy.UrlResult.Invalid -> return null
        }
        val key = ModelEndpointPolicy.sanitizeKey(provider.key, ModelEndpointPolicy.Source.CUSTOM) ?: return null
        val apiType = ModelEndpointPolicy.sanitizeText(provider.apiType, ModelEndpointPolicy.MAX_API_TYPE_LENGTH)
            .ifBlank { "openai" }
        val thinkingLevels = ThinkingLevels.sanitize(provider.thinkingLevels)
        val reasoningMode = ModelEndpointPolicy.sanitizeText(
            provider.reasoningMode,
            ModelEndpointPolicy.MAX_API_TYPE_LENGTH,
        ).lowercase().ifBlank { "auto" }
        return provider.copy(
            id = id,
            name = name,
            baseUrl = baseUrl,
            key = key,
            apiType = apiType,
            contextLength = ModelEndpointPolicy.clampInt(
                provider.contextLength,
                ModelEndpointPolicy.MAX_CONTEXT_LENGTH,
            ),
            outputLength = ModelEndpointPolicy.clampInt(
                provider.outputLength,
                ModelEndpointPolicy.MAX_OUTPUT_LENGTH,
            ),
            thinkingLevels = thinkingLevels,
            reasoningMode = reasoningMode,
        )
    }

    private suspend fun persistLocked(list: List<CustomProvider>): Boolean {
        val file = storeFile ?: return false
        val text = serialize(list) ?: return false
        val ok = withContext(Dispatchers.IO) { writeAtomically(file, text) }
        if (ok) _providers.value = list
        return ok
    }

    private fun serialize(list: List<CustomProvider>): String? = runCatching {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        JSONObject().put("providers", arr).toString()
    }.getOrNull()

    private fun toJson(p: CustomProvider): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("base_url", p.baseUrl)
        put("api_type", p.apiType)
        put("context_length", p.contextLength)
        put("output_length", p.outputLength)
        put("thinking_levels", JSONArray(p.thinkingLevels))
        put("reasoning_mode", p.reasoningMode)
        if (!SecretStore.putKey(this, p.key)) error("provider key encryption failed")
    }

    private fun parse(text: String): Pair<List<CustomProvider>, Boolean> = runCatching {
        val arr = JSONObject(text).optJSONArray("providers")
            ?: return@runCatching emptyList<CustomProvider>() to false
        var legacyPlainKey = false
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            if (o.optString("key", "").isNotBlank()) legacyPlainKey = true
            val id = o.optString("id").trim()
            val baseUrl = o.optString("base_url").trim()
            if (id.isEmpty() || baseUrl.isEmpty()) return@mapNotNull null
            CustomProvider(
                id = id,
                name = o.optString("name").trim().ifBlank { id },
                baseUrl = baseUrl,
                key = SecretStore.readKey(o),
                apiType = o.optString("api_type").trim().ifBlank { "openai" },
                contextLength = o.optInt("context_length", 0).coerceAtLeast(0),
                outputLength = o.optInt("output_length", 0).coerceAtLeast(0),
                thinkingLevels = o.optJSONArray("thinking_levels")?.let { t ->
                    ThinkingLevels.sanitize((0 until t.length()).map { idx -> t.optString(idx) })
                }.orEmpty(),
                reasoningMode = o.optString("reasoning_mode").trim().lowercase()
                    .ifBlank { "auto" },
            )
        }
        list to legacyPlainKey
    }.getOrDefault(emptyList<CustomProvider>() to false)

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
}
