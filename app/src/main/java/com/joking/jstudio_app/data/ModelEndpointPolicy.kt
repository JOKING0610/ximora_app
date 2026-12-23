package com.joking.jstudio_app.data

import java.net.InetAddress
import java.net.URI

object ModelEndpointPolicy {

    const val MAX_ENTRIES = 200
    const val MAX_MANIFEST_CHARS = 1_048_576
    const val MAX_URL_LENGTH = 2048
    const val MAX_KEY_LENGTH = 4096
    const val MAX_ID_LENGTH = 64
    const val MAX_NAME_LENGTH = 80
    const val MAX_MODEL_LENGTH = 200
    const val MAX_PROVIDER_LENGTH = 80
    const val MAX_API_TYPE_LENGTH = 32
    const val MAX_TAGS = 20
    const val MAX_TAG_LENGTH = 32
    const val MAX_CONTEXT_LENGTH = 1_000_000
    const val MAX_OUTPUT_LENGTH = 1_000_000
    const val MAX_MINUTES = 525_600

    enum class Source { REMOTE, CUSTOM }

    enum class Reason {
        EMPTY,
        TOO_LONG,
        CONTROL_CHARS,
        MALFORMED,
        UNSUPPORTED_SCHEME,
        MISSING_HOST,
        USER_INFO,
        QUERY_OR_FRAGMENT,
        CLEARTEXT_NOT_ALLOWED,
        PRIVATE_HOST,
    }

    sealed class UrlResult {
        data class Valid(val normalized: String) : UrlResult()
        data class Invalid(val reason: Reason) : UrlResult()
    }

    private val IPV4_LITERAL = Regex(
        "^(?:(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )

    private val IPV6_LITERAL = Regex("^[0-9a-fA-F:.]+$")

    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "::1")

    private val VERSION_SEGMENT = Regex("^v\\d+(?:[a-z]+\\d*)?$", RegexOption.IGNORE_CASE)

    private val FULL_ENDPOINT_SUFFIXES = listOf("/chat/completions", "/completions", "/models")

    fun apiRoot(baseUrl: String, source: Source): String? {
        val normalized = when (val result = checkBaseUrl(baseUrl, source)) {
            is UrlResult.Valid -> result.normalized
            is UrlResult.Invalid -> return null
        }
        var base = normalized.trimEnd('/')
        var pastedFullEndpoint = false
        for (suffix in FULL_ENDPOINT_SUFFIXES) {
            if (base.endsWith(suffix, ignoreCase = true)) {
                base = base.dropLast(suffix.length).trimEnd('/')
                pastedFullEndpoint = true
                break
            }
        }
        if (base.isEmpty()) return null
        if (pastedFullEndpoint) return base
        val lastSegment = base.substringAfterLast('/')
        return if (VERSION_SEGMENT.matches(lastSegment) || lastSegment.equals("openai", true)) {
            base
        } else {
            "$base/v1"
        }
    }

    fun chatCompletionsUrl(baseUrl: String, source: Source): String? =
        apiRoot(baseUrl, source)?.let { "$it/chat/completions" }

    fun modelsUrl(baseUrl: String, source: Source): String? =
        apiRoot(baseUrl, source)?.let { "$it/models" }

    fun anthropicMessagesUrl(baseUrl: String, source: Source): String? =
        apiRoot(baseUrl, source)?.let { "$it/messages" }

    fun geminiStreamUrl(baseUrl: String, model: String, source: Source): String? {
        var root = apiRoot(baseUrl, source) ?: return null
        if (root.endsWith("/openai", ignoreCase = true)) {
            root = root.dropLast("/openai".length).trimEnd('/')
        }
        val name = model.trim().removePrefix("models/")
        if (name.isEmpty()) return null
        val encoded = java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        return "$root/models/$encoded:streamGenerateContent?alt=sse"
    }

    fun checkBaseUrl(raw: String, source: Source): UrlResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return UrlResult.Invalid(Reason.EMPTY)
        if (trimmed.length > MAX_URL_LENGTH) return UrlResult.Invalid(Reason.TOO_LONG)
        if (trimmed.any { it.isWhitespace() || Character.isSpaceChar(it) || it.isISOControl() }) {
            return UrlResult.Invalid(Reason.CONTROL_CHARS)
        }

        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return UrlResult.Invalid(Reason.MALFORMED)

        val scheme = uri.scheme?.lowercase() ?: return UrlResult.Invalid(Reason.UNSUPPORTED_SCHEME)
        if (scheme != "http" && scheme != "https") {
            return UrlResult.Invalid(Reason.UNSUPPORTED_SCHEME)
        }
        if (uri.rawUserInfo != null) return UrlResult.Invalid(Reason.USER_INFO)

        val hostRaw = uri.host
        if (hostRaw.isNullOrBlank()) return UrlResult.Invalid(Reason.MISSING_HOST)

        if (!uri.rawQuery.isNullOrEmpty() || !uri.rawFragment.isNullOrEmpty()) {
            return UrlResult.Invalid(Reason.QUERY_OR_FRAGMENT)
        }

        val host = stripBrackets(hostRaw).lowercase()

        if (scheme == "http" && host !in LOOPBACK_HOSTS) {
            return UrlResult.Invalid(Reason.CLEARTEXT_NOT_ALLOWED)
        }

        if (source == Source.REMOTE) {
            val private = host == "localhost" ||
                host.endsWith(".localhost") ||
                isPrivateIpLiteral(host)
            if (private) return UrlResult.Invalid(Reason.PRIVATE_HOST)
        }

        val path = normalizePath(uri.rawPath.orEmpty())
        val hostOut = if (host.contains(':')) "[$host]" else host
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        return UrlResult.Valid("$scheme://$hostOut$portPart$path")
    }

    @Suppress("UNUSED_PARAMETER")
    fun sanitizeKey(raw: String, source: Source): String? {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        if (value.length > MAX_KEY_LENGTH) return null
        if (value.any { it.isWhitespace() || Character.isSpaceChar(it) || it.isISOControl() }) return null
        return value
    }

    fun sanitizeText(raw: String, maxLength: Int): String =
        raw.trim().filterNot { it.isISOControl() }.take(maxLength.coerceAtLeast(0))

    fun sanitizeId(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty() || value.length > MAX_ID_LENGTH) return null
        if (value.any { it.isWhitespace() || Character.isSpaceChar(it) || it.isISOControl() }) return null
        return value
    }

    fun clampInt(value: Int, max: Int): Int = value.coerceIn(0, max)

    private fun stripBrackets(host: String): String =
        if (host.length >= 2 && host.startsWith("[") && host.endsWith("]")) {
            host.substring(1, host.length - 1)
        } else {
            host
        }

    private fun isPrivateIpLiteral(host: String): Boolean {
        val isIpv4 = IPV4_LITERAL.matches(host)
        val isIpv6 = !isIpv4 && host.count { it == ':' } >= 2 && IPV6_LITERAL.matches(host)
        if (!isIpv4 && !isIpv6) return false
        return runCatching {
            val address = InetAddress.getByName(host)
            address.isAnyLocalAddress ||
                address.isLoopbackAddress ||
                address.isLinkLocalAddress ||
                address.isSiteLocalAddress ||
                address.isMulticastAddress ||
                (isIpv4 && isCgnat(address)) ||
                (!isIpv4 && isUniqueLocalIpv6(address))
        }.getOrDefault(false)
    }

    private fun isCgnat(address: InetAddress): Boolean {
        val bytes = address.address
        return bytes.size == 4 && bytes[0].toInt() == 100 &&
            bytes[1].toInt() in 64..127
    }

    private fun isUniqueLocalIpv6(address: InetAddress): Boolean {
        val bytes = address.address
        return bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC
    }

    private fun normalizePath(rawPath: String): String {
        if (rawPath.isEmpty() || rawPath == "/") return ""
        val withLeadingSlash = if (rawPath.startsWith("/")) rawPath else "/$rawPath"
        return withLeadingSlash.trimEnd('/')
    }
}
