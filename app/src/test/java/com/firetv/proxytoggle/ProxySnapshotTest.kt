package com.firetv.proxytoggle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regressao: HTTP_PROXY=:0 sozinho nao significa proxy integralmente desligado. */
class ProxySnapshotTest {
    private fun snapshot(
        legacy: String = ":0",
        host: String = "",
        port: String = "0",
        exclusions: String = "",
        pac: String = "",
        effective: String? = null,
        verified: Boolean = true
    ): ProxySnapshot = ProxySnapshot(
        legacy, host, port, exclusions, pac, effective, verified
    )

    @Test fun confirmsOffOnlyWhenAllKeysAndConnectivityAreClear() {
        val state = snapshot()
        assertTrue(state.fullyDisabled)
        assertFalse(state.globalConfigured)
        assertEquals(null, state.activeEndpoint)
    }

    @Test fun refusesOffWhenAuxiliaryHostIsStale() {
        val state = snapshot(host = "198.51.100.5", port = "3128")
        assertFalse(state.fullyDisabled)
        assertTrue(state.globalConfigured)
        assertEquals("198.51.100.5:3128", state.activeEndpoint)
    }

    @Test fun refusesOffWhenPacRemains() {
        val state = snapshot(pac = "https://example.test/proxy.pac")
        assertFalse(state.fullyDisabled)
        assertEquals("PAC: https://example.test/proxy.pac", state.activeEndpoint)
    }

    @Test fun refusesOffForResidualPortOrExclusions() {
        assertFalse(snapshot(port = "3128").fullyDisabled)
        assertFalse(snapshot(exclusions = "example.test").fullyDisabled)
    }

    @Test fun refusesOffForLiveNetworkProxyEvenIfGlobalIsClear() {
        val state = snapshot(effective = "198.51.100.5:8080")
        assertFalse(state.fullyDisabled)
        assertTrue(state.networkOrCachedProxy)
        assertEquals("198.51.100.5:8080", state.activeEndpoint)
    }

    @Test fun refusesOffIfConnectivityCannotBeVerified() {
        assertFalse(snapshot(verified = false).fullyDisabled)
    }

    @Test fun prioritizesServiceOverLegacySettings() {
        val state = snapshot(
            legacy = "198.51.100.2:8080",
            effective = "198.51.100.3:3128"
        )
        assertEquals("198.51.100.3:3128", state.activeEndpoint)
        assertTrue(state.globalConfigured)
    }

    @Test fun handlesUnsetAndNullSettings() {
        val state = snapshot(legacy = "null", host = "null", port = "null", pac = "null")
        assertTrue(state.fullyDisabled)
    }

    @Test fun clearsAllFiveKeysInOrderToRefreshNetworkService() {
        assertEquals(
            listOf(
                "http_proxy" to ":0",
                "global_http_proxy_host" to "",
                "global_http_proxy_port" to "0",
                "global_http_proxy_exclusion_list" to "",
                "global_proxy_pac_url" to ""
            ),
            ProxyGlobalPolicy.clearSequence
        )
    }
}
