package com.joking.jstudio_app.network

import com.joking.jstudio_app.data.CustomProvider
import com.joking.jstudio_app.data.ModelEndpointPolicy
import com.joking.jstudio_app.data.ProviderModel
import com.joking.jstudio_app.data.ProviderModelCatalog
import com.joking.jstudio_app.util.FileLogger
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request

object ProviderModelsClient {

    sealed class Result {
        data class Success(val models: List<ProviderModel>) : Result()
        data class Failure(val kind: Kind, val status: Int = 0, val detail: String = "") : Result()

        enum class Kind {
            INVALID_URL,
            INVALID_KEY,
            EMPTY_KEY,
            TIMEOUT,
            DNS,
            CONNECTION,
            TLS,
            NETWORK,
            AUTH,
            NOT_FOUND,
            RATE_LIMIT,
            SERVER,
            HTTP,
            INVALID_RESPONSE,
            EMPTY,
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetch(provider: CustomProvider): Result = withContext(Dispatchers.IO) {
        val url = ModelEndpointPolicy.modelsUrl(provider.baseUrl, ModelEndpointPolicy.Source.CUSTOM)
            ?: return@withContext Result.Failure(Result.Kind.INVALID_URL)
        val key = ModelEndpointPolicy.sanitizeKey(provider.key, ModelEndpointPolicy.Source.CUSTOM)
            ?: return@withContext Result.Failure(Result.Kind.INVALID_KEY)

        val attempts = buildList {
            add(AuthStyle.BEARER)
            if (key.isNotBlank()) {
                add(AuthStyle.ANTHROPIC)
                if (isGoogleGenerativeHost(url)) add(AuthStyle.GOOGLE)
            }
        }
        var lastFailure: Result.Failure? = null
        for ((index, style) in attempts.withIndex()) {
            val result = try {
                requestOnce(url, key, style)
            } catch (e: IOException) {
                val kind = classifyNetworkError(e)
                FileLogger.log("provider", "模型列表请求失败（${e.javaClass.simpleName} / $kind）")
                Result.Failure(kind, detail = e.message.orEmpty())
            }
            when (result) {
                is Result.Success -> return@withContext result
                is Result.Failure -> {
                    lastFailure = result
                    val retryAuth = result.kind == Result.Kind.AUTH && index < attempts.lastIndex
                    if (!retryAuth) {
                        return@withContext if (result.kind == Result.Kind.AUTH && key.isBlank()) {
                            Result.Failure(Result.Kind.EMPTY_KEY, result.status, result.detail)
                        } else {
                            result
                        }
                    }
                }
            }
        }
        lastFailure ?: Result.Failure(Result.Kind.NETWORK)
    }

    suspend fun test(provider: CustomProvider): Result = fetch(provider)

    private enum class AuthStyle { BEARER, ANTHROPIC, GOOGLE }

    private fun requestOnce(url: String, key: String, style: AuthStyle): Result {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .apply {
                if (key.isNotBlank()) {
                    when (style) {
                        AuthStyle.BEARER -> header("Authorization", "Bearer $key")
                        AuthStyle.ANTHROPIC -> {
                            header("x-api-key", key)
                            header("anthropic-version", "2023-06-01")
                        }
                        AuthStyle.GOOGLE -> header("x-goog-api-key", key)
                    }
                }
            }
            .build()
        client.newCall(request).execute().use { response ->
            val body = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
            if (!response.isSuccessful) {
                FileLogger.log("provider", "模型列表 HTTP ${response.code}")
                val kind = when {
                    response.code == 401 || response.code == 403 -> Result.Kind.AUTH
                    response.code == 404 -> Result.Kind.NOT_FOUND
                    response.code == 429 -> Result.Kind.RATE_LIMIT
                    response.code in 500..599 -> Result.Kind.SERVER
                    else -> Result.Kind.HTTP
                }
                return Result.Failure(kind, response.code, parseErrorMessage(body))
            }
            val models = ProviderModelCatalog.parse(body)
                ?: return Result.Failure(Result.Kind.INVALID_RESPONSE)
            if (models.isEmpty()) return Result.Failure(Result.Kind.EMPTY)
            FileLogger.log("provider", "模型列表拉取成功 count=${models.size}")
            return Result.Success(models)
        }
    }

    private fun classifyNetworkError(e: IOException): Result.Kind = when {
        e is SocketTimeoutException -> Result.Kind.TIMEOUT
        e is UnknownHostException -> Result.Kind.DNS
        e is SSLException -> Result.Kind.TLS
        e is ConnectException -> Result.Kind.CONNECTION
        e.message?.contains("timeout", ignoreCase = true) == true -> Result.Kind.TIMEOUT
        else -> Result.Kind.NETWORK
    }

    private fun isGoogleGenerativeHost(url: String): Boolean {
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return host == "generativelanguage.googleapis.com" ||
            host.endsWith(".googleapis.com") && url.contains("/v1beta", ignoreCase = true)
    }

    private fun parseErrorMessage(body: String): String {
        if (body.isBlank()) return ""
        val message = runCatching {
            val root = json.parseToJsonElement(body)
            val error = root.jsonObject["error"]
            when {
                error is JsonObject && error["message"] is JsonPrimitive ->
                    (error["message"] as JsonPrimitive).content
                root.jsonObject["message"] is JsonPrimitive ->
                    (root.jsonObject["message"] as JsonPrimitive).content
                else -> ""
            }
        }.getOrDefault("")
        return ModelEndpointPolicy.sanitizeText(message, 200)
    }
}
