package com.joking.jstudio_app.data

import com.joking.jstudio_app.data.ModelEndpointPolicy.Reason
import com.joking.jstudio_app.data.ModelEndpointPolicy.Source
import com.joking.jstudio_app.data.ModelEndpointPolicy.UrlResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ModelEndpointPolicyTest {

    private fun valid(raw: String, source: Source): String {
        val result = ModelEndpointPolicy.checkBaseUrl(raw, source)
        assertNotNull("期望合法 URL：$raw，实际：$result", result as? UrlResult.Valid)
        return (result as UrlResult.Valid).normalized
    }

    private fun invalid(raw: String, source: Source, reason: Reason) {
        val result = ModelEndpointPolicy.checkBaseUrl(raw, source)
        assertEquals("URL: $raw", UrlResult.Invalid(reason), result)
    }


    @Test
    fun httpsUrlNormalizesHostCaseAndTrailingSlash() {
        assertEquals(
            "https://api.example.com/v1",
            valid("HTTPS://API.Example.com/v1/", Source.CUSTOM),
        )
    }

    @Test
    fun httpsUrlWithoutPathOmitsSlash() {
        assertEquals(
            "https://api.example.com",
            valid("https://api.example.com/", Source.REMOTE),
        )
        assertEquals(
            "https://api.example.com",
            valid(" https://api.example.com ", Source.REMOTE),
        )
    }

    @Test
    fun httpsUrlKeepsPortAndNestedPath() {
        assertEquals(
            "https://api.example.com:8443/openai/v1",
            valid("https://API.example.com:8443/openai/v1/", Source.CUSTOM),
        )
    }

    @Test
    fun customLoopbackCleartextIsAllowed() {
        assertEquals("http://127.0.0.1:8080/v1", valid("http://127.0.0.1:8080/v1", Source.CUSTOM))
        assertEquals("http://localhost", valid("http://localhost/", Source.CUSTOM))
        assertEquals("http://[::1]:1234/v1", valid("http://[::1]:1234/v1", Source.CUSTOM))
    }

    @Test
    fun customNonLoopbackCleartextIsRejected() {
        invalid("http://example.com/v1", Source.CUSTOM, Reason.CLEARTEXT_NOT_ALLOWED)
        invalid("http://192.168.1.10/v1", Source.CUSTOM, Reason.CLEARTEXT_NOT_ALLOWED)
    }


    @Test
    fun remotePublicHttpsIsAllowed() {
        assertEquals("https://api.example.com/v1", valid("https://api.example.com/v1", Source.REMOTE))
    }

    @Test
    fun remoteCleartextIsRejected() {
        invalid("http://api.example.com/v1", Source.REMOTE, Reason.CLEARTEXT_NOT_ALLOWED)
    }

    @Test
    fun remoteLocalhostVariantsArePrivate() {
        invalid("https://localhost/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://foo.localhost/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://127.0.0.1/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://[::1]/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://192.168.1.10/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://10.0.0.1/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://172.16.0.1/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://169.254.1.1/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://100.64.0.1/v1", Source.REMOTE, Reason.PRIVATE_HOST)
        invalid("https://0.0.0.0/v1", Source.REMOTE, Reason.PRIVATE_HOST)
    }


    @Test
    fun userInfoQueryAndFragmentAreRejected() {
        invalid("https://user:pass@example.com/v1", Source.CUSTOM, Reason.USER_INFO)
        invalid("https://example.com/v1?token=1", Source.CUSTOM, Reason.QUERY_OR_FRAGMENT)
        invalid("https://example.com/v1#frag", Source.CUSTOM, Reason.QUERY_OR_FRAGMENT)
    }

    @Test
    fun whitespaceAndControlCharsAreRejected() {
        invalid("https://exa mple.com/v1", Source.CUSTOM, Reason.CONTROL_CHARS)
        invalid("https://exa\nmple.com/v1", Source.CUSTOM, Reason.CONTROL_CHARS)
        invalid("https://exa\tmple.com/v1", Source.CUSTOM, Reason.CONTROL_CHARS)
        invalid("https://example.com/v1\u0000", Source.CUSTOM, Reason.CONTROL_CHARS)
    }

    @Test
    fun unsupportedSchemeAndMissingHostAreRejected() {
        invalid("ftp://example.com/v1", Source.CUSTOM, Reason.UNSUPPORTED_SCHEME)
        invalid("example.com/v1", Source.CUSTOM, Reason.UNSUPPORTED_SCHEME)
        invalid("https:///v1", Source.CUSTOM, Reason.MISSING_HOST)
    }

    @Test
    fun emptyAndOverlongUrlsAreRejected() {
        invalid("", Source.CUSTOM, Reason.EMPTY)
        invalid("   ", Source.REMOTE, Reason.EMPTY)
        invalid(
            "https://example.com/" + "a".repeat(ModelEndpointPolicy.MAX_URL_LENGTH),
            Source.REMOTE,
            Reason.TOO_LONG,
        )
    }

    @Test
    fun malformedUriIsRejected() {
        invalid("https://example.com/%zz", Source.CUSTOM, Reason.MALFORMED)
    }


    @Test
    fun validKeyIsPreserved() {
        assertEquals("sk-abc+/=123", ModelEndpointPolicy.sanitizeKey("sk-abc+/=123", Source.REMOTE))
        assertEquals("sk-abc", ModelEndpointPolicy.sanitizeKey("  sk-abc  ", Source.CUSTOM))
        assertEquals("", ModelEndpointPolicy.sanitizeKey("", Source.CUSTOM))
        assertEquals("", ModelEndpointPolicy.sanitizeKey("   ", Source.REMOTE))
        assertEquals(
            "a".repeat(ModelEndpointPolicy.MAX_KEY_LENGTH),
            ModelEndpointPolicy.sanitizeKey("a".repeat(ModelEndpointPolicy.MAX_KEY_LENGTH), Source.REMOTE),
        )
    }

    @Test
    fun invalidKeyIsRejected() {
        assertNull(ModelEndpointPolicy.sanitizeKey("sk abc", Source.REMOTE))
        assertNull(ModelEndpointPolicy.sanitizeKey("sk\nabc", Source.CUSTOM))
        assertNull(ModelEndpointPolicy.sanitizeKey("sk\tabc", Source.REMOTE))
        assertNull(
            ModelEndpointPolicy.sanitizeKey(
                "a".repeat(ModelEndpointPolicy.MAX_KEY_LENGTH + 1),
                Source.REMOTE,
            )
        )
    }


    @Test
    fun sanitizeTextStripsControlsAndTruncates() {
        assertEquals("abc", ModelEndpointPolicy.sanitizeText("  a\u0000b\nc  ", 16))
        assertEquals("ab", ModelEndpointPolicy.sanitizeText("abcdef", 2))
        assertEquals("", ModelEndpointPolicy.sanitizeText("abc", 0))
        assertEquals("中文", ModelEndpointPolicy.sanitizeText("  中文  ", 2))
    }

    @Test
    fun sanitizeIdTrimsAndRejectsInvalid() {
        assertEquals("model-1", ModelEndpointPolicy.sanitizeId("  model-1  "))
        assertNull(ModelEndpointPolicy.sanitizeId(""))
        assertNull(ModelEndpointPolicy.sanitizeId("   "))
        assertNull(ModelEndpointPolicy.sanitizeId("a b"))
        assertNull(ModelEndpointPolicy.sanitizeId("a\tb"))
        assertNull(ModelEndpointPolicy.sanitizeId("a\u0000b"))
        assertNull(
            ModelEndpointPolicy.sanitizeId("a".repeat(ModelEndpointPolicy.MAX_ID_LENGTH + 1))
        )
    }

    @Test
    fun clampIntBoundsToZeroAndMax() {
        assertEquals(0, ModelEndpointPolicy.clampInt(-5, 10))
        assertEquals(5, ModelEndpointPolicy.clampInt(5, 10))
        assertEquals(10, ModelEndpointPolicy.clampInt(20, 10))
        assertEquals(0, ModelEndpointPolicy.clampInt(0, 10))
    }


    @Test
    fun apiRootAppendsV1OnlyWhenMissingVersionSegment() {
        assertEquals(
            "https://api.example.com/v1",
            ModelEndpointPolicy.apiRoot("https://api.example.com", Source.CUSTOM),
        )
        assertEquals(
            "https://api.example.com/v1",
            ModelEndpointPolicy.apiRoot("https://api.example.com/v1/", Source.CUSTOM),
        )
        assertEquals(
            "https://api.example.com/V1",
            ModelEndpointPolicy.apiRoot("https://api.example.com/V1", Source.CUSTOM),
        )
    }

    @Test
    fun apiRootKeepsOfficialCompatVersionSegments() {
        assertEquals(
            "https://open.bigmodel.cn/api/paas/v4",
            ModelEndpointPolicy.apiRoot("https://open.bigmodel.cn/api/paas/v4", Source.CUSTOM),
        )
        assertEquals(
            "https://ark.cn-beijing.volces.com/api/v3",
            ModelEndpointPolicy.apiRoot("https://ark.cn-beijing.volces.com/api/v3", Source.CUSTOM),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai",
            ModelEndpointPolicy.apiRoot(
                "https://generativelanguage.googleapis.com/v1beta/openai/",
                Source.CUSTOM,
            ),
        )
        assertEquals(
            "https://qianfan.baidubce.com/v2",
            ModelEndpointPolicy.apiRoot("https://qianfan.baidubce.com/v2", Source.CUSTOM),
        )
    }

    @Test
    fun apiRootStripsPastedFullEndpoint() {
        assertEquals(
            "https://api.example.com/v1",
            ModelEndpointPolicy.apiRoot("https://api.example.com/v1/chat/completions", Source.CUSTOM),
        )
        assertEquals(
            "https://api.example.com/v1",
            ModelEndpointPolicy.apiRoot("https://api.example.com/v1/models", Source.CUSTOM),
        )
        assertEquals(
            "https://api.example.com",
            ModelEndpointPolicy.apiRoot("https://api.example.com/chat/completions", Source.CUSTOM),
        )
        assertEquals(
            "https://api.perplexity.ai/chat/completions",
            ModelEndpointPolicy.chatCompletionsUrl(
                "https://api.perplexity.ai/chat/completions",
                Source.CUSTOM,
            ),
        )
    }

    @Test
    fun endpointBuildersUseApiRoot() {
        assertEquals(
            "https://open.bigmodel.cn/api/paas/v4/chat/completions",
            ModelEndpointPolicy.chatCompletionsUrl(
                "https://open.bigmodel.cn/api/paas/v4",
                Source.CUSTOM,
            ),
        )
        assertEquals(
            "https://api.example.com/v1/models",
            ModelEndpointPolicy.modelsUrl("https://api.example.com", Source.CUSTOM),
        )
        assertNull(ModelEndpointPolicy.apiRoot("ftp://example.com/v1", Source.CUSTOM))
        assertNull(ModelEndpointPolicy.modelsUrl("http://example.com/v1", Source.CUSTOM))
    }

    @Test
    fun nativeProtocolEndpointBuilders() {
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            ModelEndpointPolicy.anthropicMessagesUrl("https://api.anthropic.com", Source.CUSTOM),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse",
            ModelEndpointPolicy.geminiStreamUrl(
                "https://generativelanguage.googleapis.com/v1beta",
                "models/gemini-2.5-flash",
                Source.CUSTOM,
            ),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-pro:streamGenerateContent?alt=sse",
            ModelEndpointPolicy.geminiStreamUrl(
                "https://generativelanguage.googleapis.com/v1beta/openai",
                "gemini-2.5-pro",
                Source.CUSTOM,
            ),
        )
        assertNull(ModelEndpointPolicy.anthropicMessagesUrl("http://example.com/v1", Source.CUSTOM))
        assertNull(ModelEndpointPolicy.geminiStreamUrl("https://example.com/v1", " ", Source.CUSTOM))
    }
}
