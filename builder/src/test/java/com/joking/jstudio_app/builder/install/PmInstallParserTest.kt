package com.joking.jstudio_app.builder.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PmInstallParserTest {

    @Test
    fun parseSessionId_readsCreatedInstallSession() {
        assertEquals(1234, PmInstallParser.parseSessionId("Success: created install session [1234]"))
    }

    @Test
    fun parseSessionId_returnsNullOnFailure() {
        assertNull(PmInstallParser.parseSessionId("Failure [INSTALL_FAILED_ALREADY_EXISTS]"))
    }

    @Test
    fun parseSessionId_returnsNullOnBlank() {
        assertNull(PmInstallParser.parseSessionId(""))
        assertNull(PmInstallParser.parseSessionId("   "))
    }

    @Test
    fun parseSessionId_readsSessionFromMultilineInstallWriteOutput() {
        val output = buildString {
            appendLine("avc: denied { read } for scontext=u:r:shell:s0")
            appendLine("Success: created install session [4321]")
            appendLine("Streaming 4096 bytes")
            append("Success")
        }
        assertEquals(4321, PmInstallParser.parseSessionId(output))
    }

    @Test
    fun isSuccess_detectsSuccessOutput() {
        assertTrue(PmInstallParser.isSuccess("Success"))
        assertTrue(PmInstallParser.isSuccess("Success: created install session [1234]"))
    }

    @Test
    fun isSuccess_rejectsFailureOutput() {
        assertFalse(PmInstallParser.isSuccess("Failure [INSTALL_FAILED_ALREADY_EXISTS]"))
        assertFalse(PmInstallParser.isSuccess(""))
    }
}
