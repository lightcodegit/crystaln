package com.crystaln.vpn.wg

import org.amnezia.awg.config.Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.StringReader

/**
 * Split tunneling for WireGuard/AmneziaWG goes through the config's
 * IncludedApplications/ExcludedApplications, which GoBackend maps to the
 * VpnService.Builder lists. The profile text must have those keys replaced
 * (not merged) by the current split-tunnel settings.
 */
class WgSplitTunnelConfigTest {

    private val base = """
        [Interface]
        PrivateKey = yAnz5TF+lXXJte14tji3zlMNq+hd2rYUIgJBgBIcFZE=
        Address = 10.0.0.2/32
        DNS = 1.1.1.1
        [Peer]
        PublicKey = HIgo9xNzJMWLKAErhoJmUij8ot538PmvIA6pMcAqQHg=
        Endpoint = demo.wireguard.com:51820
        AllowedIPs = 0.0.0.0/0
    """.trimIndent()

    private fun parse(text: String) =
        Config.parse(BufferedReader(StringReader(text))).getInterface()

    @Test
    fun includedAppsAreInjected() {
        val iface = parse(
            WgConfigNormalizer.withSplitTunnelApps(
                base,
                included = setOf("org.mozilla.firefox"),
                excluded = emptySet(),
            ),
        )
        assertEquals(setOf("org.mozilla.firefox"), iface.getIncludedApplications())
        assertTrue(iface.getExcludedApplications().isEmpty())
    }

    @Test
    fun excludedAppsAreInjected() {
        val iface = parse(
            WgConfigNormalizer.withSplitTunnelApps(
                base,
                included = emptySet(),
                excluded = setOf("org.mozilla.firefox", "com.crystaln.vpn"),
            ),
        )
        assertEquals(setOf("org.mozilla.firefox", "com.crystaln.vpn"), iface.getExcludedApplications())
        assertTrue(iface.getIncludedApplications().isEmpty())
    }

    @Test
    fun existingKeysAreReplacedNotMerged() {
        val withOld = base.replace(
            "DNS = 1.1.1.1",
            "DNS = 1.1.1.1\nExcludedApplications = com.old.app\nIncludedApplications = com.older.app",
        )
        val iface = parse(
            WgConfigNormalizer.withSplitTunnelApps(
                withOld,
                included = setOf("org.mozilla.firefox"),
                excluded = emptySet(),
            ),
        )
        assertEquals(setOf("org.mozilla.firefox"), iface.getIncludedApplications())
        assertTrue("old excluded must be gone: ${iface.getExcludedApplications()}",
            iface.getExcludedApplications().isEmpty())
    }

    @Test
    fun emptySetsInjectNothing() {
        val text = WgConfigNormalizer.withSplitTunnelApps(base, emptySet(), emptySet())
        assertTrue(!text.contains("IncludedApplications"))
        assertTrue(!text.contains("ExcludedApplications"))
        val iface = parse(text)
        assertTrue(iface.getIncludedApplications().isEmpty())
        assertTrue(iface.getExcludedApplications().isEmpty())
    }
}
