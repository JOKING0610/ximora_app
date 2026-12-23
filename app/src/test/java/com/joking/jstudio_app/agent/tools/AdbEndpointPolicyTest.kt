package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AdbEndpointPolicyTest {

    @Test
    fun acceptsIpv4AndHostnames() {
        assertNull(AdbEndpointPolicy.hostError("192.168.1.20"))
        assertNull(AdbEndpointPolicy.hostError("phone.local"))
        assertNull(AdbEndpointPolicy.hostError("adb-host_1"))
    }

    @Test
    fun rejectsSpacesMetacharsAndIpv6Literals() {
        assertNotNull(AdbEndpointPolicy.hostError(""))
        assertNotNull(AdbEndpointPolicy.hostError(" 192.168.1.2"))
        assertNotNull(AdbEndpointPolicy.hostError("a;reboot"))
        assertNotNull(AdbEndpointPolicy.hostError("a b"))
        assertNotNull(AdbEndpointPolicy.hostError("a|b"))
        assertNotNull(AdbEndpointPolicy.hostError("a\$b"))
        assertNotNull(AdbEndpointPolicy.hostError("-host"))
        assertNotNull(AdbEndpointPolicy.hostError("fe80::1"))
    }

    @Test
    fun validatesPortRange() {
        assertNull(AdbEndpointPolicy.portError(1))
        assertNull(AdbEndpointPolicy.portError(5555))
        assertNull(AdbEndpointPolicy.portError(65535))
        assertNotNull(AdbEndpointPolicy.portError(0))
        assertNotNull(AdbEndpointPolicy.portError(65536))
        assertNotNull(AdbEndpointPolicy.portError(-1))
    }

    @Test
    fun pairingCodeMustBeSixDigits() {
        assertNull(AdbEndpointPolicy.pairingCodeError("123456"))
        assertNotNull(AdbEndpointPolicy.pairingCodeError(null))
        assertNotNull(AdbEndpointPolicy.pairingCodeError("12345"))
        assertNotNull(AdbEndpointPolicy.pairingCodeError("1234567"))
        assertNotNull(AdbEndpointPolicy.pairingCodeError("12a456"))
    }
}
