package com.joking.jstudio_app.browser.security


import java.net.URI

data class ExternalLink(val url: String, val packageName: String?)

object UrlPolicy {
    private val BROWSER_SCHEMES = setOf("http", "https", "file", "content", "javascript", "data", "about", "blob")

    private val SCHEME_RE = Regex("^[A-Za-z][A-Za-z0-9+.-]*$")
    private val PACKAGE_NAME_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    private val STORE_PAGES = listOf(
        "play.google.com" to "/store/apps",
        "market.android.com" to "/details",
        "apps.apple.com" to "/",
        "itunes.apple.com" to "/",
    )

    fun checkNavigable(url: String): String? {
        val u = url.trim()
        if (u.isEmpty()) return "the URL is empty"
        val scheme = scheme(u) ?: return "the URL must start with http:// or https://"
        if (external(u) != null) return "this is a link that opens an app, so it is not opened in the browser; when the task needs that app, open it on the phone"
        if (scheme == "file") {
            val path = u.removePrefix("file://").substringBefore('?').substringBefore('#')
            if (path.isBlank()) return "the file:// URL has no path"
            return null
        }
        if (scheme != "http" && scheme != "https") return "only http/https/file URLs can be opened, not $scheme:"
        if (host(u) == null) return "the URL has no domain"
        return null
    }

    fun external(url: String): ExternalLink? {
        val u = url.trim()
        val scheme = scheme(u) ?: return null
        when (scheme) {
            "intent" -> {
                val pkg = u.substringAfter("#Intent;", "").split(';')
                    .firstOrNull { it.startsWith("package=") }?.removePrefix("package=")
                return ExternalLink(u, validPackage(pkg))
            }
            "market" -> return ExternalLink(u, validPackage(queryParam(u, "id")))
            "http", "https" -> {
                val h = host(u) ?: return null
                val path = runCatching { URI(u).rawPath }.getOrNull().orEmpty().ifEmpty { "/" }
                if (STORE_PAGES.none { (sh, prefix) -> h == sh && path.startsWith(prefix) }) return null
                return ExternalLink(u, validPackage(queryParam(u, "id")))
            }
        }
        return if (scheme in BROWSER_SCHEMES) null else ExternalLink(u, null)
    }

    fun host(url: String): String? {
        val h = rawHost(url) ?: return null
        return h.lowercase().removePrefix("www.")
    }

    fun sameSite(a: String, b: String): Boolean {
        val ha = registrable(host(a) ?: return false) ?: return false
        val hb = registrable(host(b) ?: return false)
        return ha == hb
    }

    fun registrable(host: String): String? {
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size < 2) return host
        val two = parts.takeLast(2).joinToString(".")
        if (parts.size >= 3 && (two == "co.uk" || two == "com.cn" || two == "com.hk" || two == "com.tw" || two == "co.jp" || two == "com.au")) {
            return parts.takeLast(3).joinToString(".")
        }
        return two
    }

    fun sameOrigin(a: String, b: String): Boolean {
        val oa = origin(a) ?: return false
        return oa == origin(b)
    }

    private fun origin(url: String): Triple<String, String, Int>? {
        val u = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase() ?: return null
        val h = rawHost(url) ?: return null
        val port = u.port.takeIf { it >= 0 } ?: when (scheme) { "http" -> 80; "https" -> 443; else -> -1 }
        return Triple(scheme, h, port)
    }

    private fun rawHost(url: String): String? {
        val rest = url.trim().substringAfter("://", "").substringBefore('/')
        val authority = rest.substringBefore('?').substringBefore('#').substringAfterLast('@')
        val host = if (authority.startsWith("[")) authority.substringBefore(']').removePrefix("[") else authority.substringBefore(':')
        val h = host.trim()
        if (h.isEmpty() || h == "about:") return null
        if (!url.trim().contains("://")) return null
        return h
    }

    private fun validPackage(raw: String?): String? {
        val p = raw?.trim() ?: return null
        return p.takeIf(PACKAGE_NAME_RE::matches)
    }

    private fun scheme(url: String): String? {
        val i = url.indexOf(':')
        if (i <= 0) return null
        val s = url.substring(0, i)
        if (!SCHEME_RE.matches(s) || !s.all { it.code < 128 }) return null
        val rest = url.substring(i + 1)
        if ('.' in s || (rest.isNotEmpty() && rest.takeWhile { it != '/' }.all(Char::isDigit) && rest.first().isDigit())) return null
        return s.lowercase()
    }

    private fun queryParam(url: String, name: String): String? =
        url.substringAfter('?', "").substringBefore('#').split('&')
            .firstOrNull { it.startsWith("$name=") }?.removePrefix("$name=")?.takeIf { it.isNotBlank() }
}
