package com.crystaln.vpn.desktop.net

import com.crystaln.vpn.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Desktop split tunneling math: AllowedIPs excision for WireGuard and
 *  route lines for OpenVPN (Xray-family routing is covered elsewhere). */
class SplitTunnelDesktopTest {

    @Test
    fun onlyModeKeepsIncludedNetworks() {
        val out = SplitTunnelDesktop.splitAllowedIps(
            current = listOf("0.0.0.0/0", "::/0"),
            mode = SettingsStore.SplitTunnelMode.ONLY,
            resolvedRules = listOf("10.0.0.0/8", "192.168.1.5"),
        )
        assertEquals(listOf("10.0.0.0/8", "192.168.1.5/32"), out)
    }

    @Test
    fun excludeModeComputesComplement() {
        val out = SplitTunnelDesktop.splitAllowedIps(
            current = listOf("0.0.0.0/0"),
            mode = SettingsStore.SplitTunnelMode.EXCLUDE,
            resolvedRules = listOf("10.0.0.0/8"),
        )
        assertEquals(
            listOf(
                "0.0.0.0/5", "8.0.0.0/7", "11.0.0.0/8", "12.0.0.0/6",
                "16.0.0.0/4", "32.0.0.0/3", "64.0.0.0/2", "128.0.0.0/1",
            ),
            out,
        )
    }

    @Test
    fun excludeV4KeepsV6Default() {
        val out = SplitTunnelDesktop.splitAllowedIps(
            current = listOf("0.0.0.0/0", "::/0"),
            mode = SettingsStore.SplitTunnelMode.EXCLUDE,
            resolvedRules = listOf("10.0.0.0/8"),
        )
        assertTrue(out.contains("::/0"))
        assertFalse(out.contains("0.0.0.0/0"))
    }

    @Test
    fun offModeIsUnchanged() {
        val current = listOf("0.0.0.0/0", "::/0")
        assertEquals(
            current,
            SplitTunnelDesktop.splitAllowedIps(current, SettingsStore.SplitTunnelMode.OFF, listOf("10.0.0.0/8")),
        )
    }

    @Test
    fun wgConfigAllowedIpsRewritten() {
        val config = """
            [Interface]
            PrivateKey = abc
            Address = 10.0.0.2/32

            [Peer]
            PublicKey = def
            AllowedIPs = 0.0.0.0/0, ::/0
            Endpoint = example.com:51820
        """.trimIndent()
        val out = SplitTunnelDesktop.applyToWgConfig(
            config,
            SettingsStore.SplitTunnelMode.ONLY,
            listOf("10.0.0.0/8"),
        )
        assertTrue(out.contains("AllowedIPs = 10.0.0.0/8"))
        assertFalse(out.contains("0.0.0.0/0"))
    }

    @Test
    fun openVpnOnlyModeAddsRoutes() {
        val out = SplitTunnelDesktop.applyToOpenVpnConfig(
            "client\nremote example.com 1194\n",
            SettingsStore.SplitTunnelMode.ONLY,
            listOf("10.0.0.0/8"),
        )
        assertTrue(out.contains("route-nopull"))
        assertTrue(out.contains("route 10.0.0.0 255.0.0.0 vpn_gateway"))
    }

    @Test
    fun openVpnExcludeModeAddsNetGatewayRoutes() {
        val out = SplitTunnelDesktop.applyToOpenVpnConfig(
            "client\nremote example.com 1194\n",
            SettingsStore.SplitTunnelMode.EXCLUDE,
            listOf("192.168.0.0/16"),
        )
        assertFalse(out.contains("route-nopull"))
        assertTrue(out.contains("route 192.168.0.0 255.255.0.0 net_gateway"))
    }
}
