package com.company.attendants.sync

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ServerUrlRulesTest {
    @Test
    fun httpsAnywhereHttpOnlyLocally() {
        assertNull(ServerUrlRules.check(""))
        assertNull(ServerUrlRules.check("https://attendance.example.com"))
        assertNull(ServerUrlRules.check("https://example.com:8443/"))
        assertNull(ServerUrlRules.check("http://10.0.2.2:8080"))
        assertNull(ServerUrlRules.check("http://192.168.1.20:8080"))
        assertNull(ServerUrlRules.check("http://172.20.0.5"))
        assertNull(ServerUrlRules.check("http://localhost:8080"))
        assertNull(ServerUrlRules.check("http://office-pc.local:8080"))
        assertNotNull(ServerUrlRules.check("http://attendance.example.com"))
        assertNotNull(ServerUrlRules.check("http://8.8.8.8"))
        assertNotNull(ServerUrlRules.check("http://172.32.0.1"))
        assertNotNull(ServerUrlRules.check("attendance.example.com"))
        assertNotNull(ServerUrlRules.check("ftp://example.com"))
        assertNotNull(ServerUrlRules.check("https://"))
    }
}
