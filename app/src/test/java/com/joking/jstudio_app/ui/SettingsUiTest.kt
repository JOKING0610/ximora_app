package com.joking.jstudio_app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsUiTest {

    @Test
    fun searchMatches_titleOrKeywordIgnoringCase() {
        assertTrue(settingsSearchMatches("联网搜索", "web search", "搜索"))
        assertTrue(settingsSearchMatches("联网搜索", "web search", "WEB"))
        assertTrue(settingsSearchMatches("Theme", "主题", "theme"))
        assertTrue(settingsSearchMatches("外观", "appearance 风格", "风格"))
        assertFalse(settingsSearchMatches("联网搜索", "web search", "蓝牙"))
    }

    @Test
    fun searchMatches_blankQueryNeverMatches() {
        assertFalse(settingsSearchMatches("外观", "appearance", ""))
        assertFalse(settingsSearchMatches("外观", "appearance", "   "))
    }

    @Test
    fun searchMatches_queryIsTrimmedBeforeMatching() {
        assertTrue(settingsSearchMatches("外观", "appearance", "  外观  "))
        assertTrue(settingsSearchMatches("下载记录", "download history", "  history "))
    }

    @Test
    fun settingsPage_fromKeyKeepsCurrentPages() {
        assertEquals(SettingsPage.HOME, SettingsPage.fromKey("HOME"))
        assertEquals(SettingsPage.APPEARANCE, SettingsPage.fromKey("APPEARANCE"))
        assertEquals(SettingsPage.COLORS, SettingsPage.fromKey("COLORS"))
        assertEquals(SettingsPage.PERSONALIZATION, SettingsPage.fromKey("PERSONALIZATION"))
        assertEquals(SettingsPage.CHAT, SettingsPage.fromKey("CHAT"))
        assertEquals(SettingsPage.CUSTOM_API, SettingsPage.fromKey("CUSTOM_API"))
        assertEquals(SettingsPage.PHONE, SettingsPage.fromKey("PHONE"))
        assertEquals(SettingsPage.MEMORY, SettingsPage.fromKey("MEMORY"))
        assertEquals(SettingsPage.EXTENSIONS, SettingsPage.fromKey("EXTENSIONS"))
        assertEquals(SettingsPage.TOOLS, SettingsPage.fromKey("TOOLS"))
        assertEquals(SettingsPage.GENERAL, SettingsPage.fromKey("GENERAL"))
        assertEquals(SettingsPage.ABOUT, SettingsPage.fromKey("ABOUT"))
    }

    @Test
    fun settingsPage_fromKeyMapsLegacyCategoriesAndUnknowns() {
        assertEquals(SettingsPage.CHAT, SettingsPage.fromKey("MODEL"))
        assertEquals(SettingsPage.PHONE, SettingsPage.fromKey("PERMISSION"))
        assertEquals(SettingsPage.GENERAL, SettingsPage.fromKey("DOWNLOAD"))
        assertEquals(SettingsPage.ABOUT, SettingsPage.fromKey("DEVELOPER"))
        assertEquals(SettingsPage.ABOUT, SettingsPage.fromKey("BUILDER"))
        assertEquals(SettingsPage.ABOUT, SettingsPage.fromKey("ADVANCED"))
        assertEquals(SettingsPage.ABOUT, SettingsPage.fromKey("MORE"))
        assertEquals(SettingsPage.HOME, SettingsPage.fromKey("nope"))
        assertEquals(SettingsPage.HOME, SettingsPage.fromKey(null))
    }
}
