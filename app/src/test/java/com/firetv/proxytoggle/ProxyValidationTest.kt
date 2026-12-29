package com.firetv.proxytoggle

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ProxyValidationTest {
    @Test fun acceptsIpv4AndDomains() {
        assertEquals("198.51.100.25", ProxyValidation.host(" 198.51.100.25 "))
        assertEquals("proxy.example.com", ProxyValidation.host("PROXY.EXAMPLE.COM"))
        assertEquals(8080, ProxyValidation.port("8080"))
    }

    @Test fun rejectsIpv4ErrorsAndEmbeddedCredentials() {
        rejects { ProxyValidation.host("198.51.100.999") }
        rejects { ProxyValidation.host("user:pass@proxy.example.com") }
        rejects { ProxyValidation.host("http://proxy.example.com") }
        rejects { ProxyValidation.host("proxy.example.com:8080") }
    }

    @Test fun rejectsInvalidPortsAndLabels() {
        rejects { ProxyValidation.port("0") }
        rejects { ProxyValidation.port("65536") }
        rejects { ProxyValidation.port("anything") }
        rejects { ProxyValidation.host("-proxy.local") }
        rejects { ProxyValidation.name("   ") }
    }

    private inline fun rejects(block: () -> Unit) {
        try { block(); fail("Expected IllegalArgumentException") }
        catch (_: IllegalArgumentException) { /* expected */ }
    }
}
