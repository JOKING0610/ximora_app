package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.core.ToolSideEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSecurityCatalogTest {

    @Test
    fun adbIsDestructiveAndRequiresConfirmation() {
        val meta = ToolSecurityCatalog.forName("adb")
        assertEquals(ToolSideEffect.DESTRUCTIVE, meta.sideEffect)
        assertTrue(meta.requiresConfirmation)
        assertFalse(meta.allowFullAccess)
        assertEquals(10, meta.rateLimitPerMinute)
    }

    @Test
    fun chatAllowsOnlyGetForHttpRequest() {
        assertTrue(ToolSecurityCatalog.chatModeAllows("http_request", mapOf("method" to "GET")))
        assertTrue(ToolSecurityCatalog.chatModeAllows("http_request", mapOf("method" to "HEAD")))
        assertFalse(ToolSecurityCatalog.chatModeAllows("http_request", mapOf("method" to "POST")))
        assertFalse(ToolSecurityCatalog.chatModeAllows("adb", mapOf("action" to "shell")))
    }

    @Test
    fun chatAllowsOnlyReadForClipboard() {
        assertTrue(ToolSecurityCatalog.chatModeAllows("clipboard", mapOf("action" to "read")))
        assertFalse(ToolSecurityCatalog.chatModeAllows("clipboard", mapOf("action" to "write")))
    }

    @Test
    fun highRiskPackagesAreOffByDefault() {
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.ADB, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.COMMUNICATION, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.CAPTURE, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.ADVANCED_DEVICE, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.CLIPBOARD, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.NOTIFICATIONS, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.NOVEL, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.DELEGATION, ""))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.DEV_RUNTIME, ""))
        assertTrue(ToolPackageCatalog.isEnabled(ToolPackage.WEB, ""))
        assertTrue(ToolPackageCatalog.isEnabled(ToolPackage.SYSTEM, ""))
    }

    @Test
    fun moduleAndDocumentToolsMapToExpectedPackages() {
        assertEquals(ToolPackage.DEV_RUNTIME, ToolPackageCatalog.packageOf("python"))
        assertEquals(ToolPackage.DEV_RUNTIME, ToolPackageCatalog.packageOf("start_web_service"))
        assertEquals(ToolPackage.DELEGATION, ToolPackageCatalog.packageOf("deep_read"))
        assertEquals(ToolPackage.ADVANCED_DEVICE, ToolPackageCatalog.packageOf("location_get"))
        assertEquals(ToolPackage.ADVANCED_DEVICE, ToolPackageCatalog.packageOf("usage_stats"))
        assertEquals(ToolPackage.CLIPBOARD, ToolPackageCatalog.packageOf("clipboard_read"))
        assertEquals(ToolPackage.NOTIFICATIONS, ToolPackageCatalog.packageOf("notifications_list"))
        assertEquals(ToolPackage.NOVEL, ToolPackageCatalog.packageOf("novel_search"))
        assertEquals(ToolPackage.FILES_DOCS, ToolPackageCatalog.packageOf("document_write"))
        assertEquals(ToolPackage.FILES_DOCS, ToolPackageCatalog.packageOf("image_render"))
    }

    @Test
    fun fileShareRequiresConfirmationAndCannotBeFullyAuthorized() {
        val meta = ToolSecurityCatalog.forName("file_share")
        assertEquals(ToolSideEffect.EXTERNAL_WRITE, meta.sideEffect)
        assertTrue(meta.requiresConfirmation)
        assertFalse(meta.allowFullAccess)
    }

    @Test
    fun packageOverridesEnableAndDisable() {
        assertTrue(ToolPackageCatalog.isEnabled(ToolPackage.ADB, "adb=1"))
        assertFalse(ToolPackageCatalog.isEnabled(ToolPackage.WEB, "web=0"))
        assertTrue(ToolPackageCatalog.isEnabled(ToolPackage.CORE, "core=0"))
    }

    @Test
    fun redactionMasksSecretsAndPhoneNumbers() {
        val masked = Redaction.mask("Authorization: Bearer abc123 token=xyz 手机 13812345678")
        assertFalse(masked.contains("abc123"))
        assertFalse(masked.contains("xyz"))
        assertFalse(masked.contains("13812345678"))
    }
}
