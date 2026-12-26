package com.crystaln.vpn.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Share-link parsing is user-facing import: regressions here silently break servers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareLinkParserTest {

    @Test
    fun parsesVlessWithFragmentAndNetwork() {
        val p = ShareLinkParser.parse(
            "vless://uuid@example.com:443?network=ws&path=%2Fpath&host=cdn.example.com&security=tls#My%20Server",
        )
        assertNotNull(p)
        assertEquals("My Server", p!!.name)
        assertEquals(Protocol.VLESS, p.protocol)
        assertEquals("example.com", p.address)
        assertEquals(443, p.port)
        assertEquals("uuid", p.fields["uuid"])
        assertEquals("ws", p.fields["network"])
        assertEquals("/path", p.fields["path"])
        assertEquals("cdn.example.com", p.fields["host"])
        assertEquals("true", p.fields["tls"])
    }

    @Test
    fun parsesVmessV2rayNJson() {
        val json = """
            {"add":"vm.example.com","port":8443,"id":"vm-uuid","aid":0,
             "net":"tcp","tls":"tls","sni":"sni.example.com","ps":"VMess node"}
        """.trimIndent()
        val b64 = android.util.Base64.encodeToString(json.toByteArray(), android.util.Base64.NO_WRAP)
        val p = ShareLinkParser.parse("vmess://$b64")
        assertNotNull(p)
        assertEquals("VMess node", p!!.name)
        assertEquals(Protocol.VMESS, p.protocol)
        assertEquals("vm.example.com", p.address)
        assertEquals(8443, p.port)
        assertEquals("vm-uuid", p.fields["uuid"])
        assertEquals("tcp", p.fields["network"])
        assertEquals("true", p.fields["tls"])
        assertEquals("sni.example.com", p.fields["sni"])
    }

    @Test
    fun parsesSchemeCaseInsensitively() {
        val ssCred = android.util.Base64.encodeToString(
            "aes-256-gcm:secret".toByteArray(),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
        )
        val ss = ShareLinkParser.parse("SS://$ssCred@ss.example.com:8388#SS")
        assertNotNull(ss)
        assertEquals(Protocol.SHADOWSOCKS, ss!!.protocol)

        val json = """{"add":"vm.example.com","port":8443,"id":"vm-uuid","aid":0}"""
        val b64 = android.util.Base64.encodeToString(json.toByteArray(), android.util.Base64.NO_WRAP)
        val vmess = ShareLinkParser.parse("VMESS://$b64")
        assertNotNull(vmess)
        assertEquals(Protocol.VMESS, vmess!!.protocol)
    }

    @Test
    fun parsesSip002Shadowsocks() {
        val cred = android.util.Base64.encodeToString(
            "aes-256-gcm:secret".toByteArray(),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
        )
        val p = ShareLinkParser.parse("ss://$cred@ss.example.com:8388#SS")
        assertNotNull(p)
        assertEquals(Protocol.SHADOWSOCKS, p!!.protocol)
        assertEquals("ss.example.com", p.address)
        assertEquals(8388, p.port)
        assertEquals("aes-256-gcm", p.fields["method"])
        assertEquals("secret", p.fields["password"])
    }

    @Test
    fun parsesTrojanAndSkipsGarbage() {
        val text = """
            not a link
            trojan://pass@trojan.example.com:443#Trojan
        """.trimIndent()
        val parsed = ShareLinkParser.parseAll(text)
        assertEquals(1, parsed.size)
        assertEquals(Protocol.TROJAN, parsed[0].protocol)
        assertEquals("Trojan", parsed[0].name)
        assertEquals("trojan.example.com", parsed[0].address)
        assertEquals("pass", parsed[0].fields["password"])
    }

    @Test
    fun rejectsIncompleteLinks() {
        assertNull(ShareLinkParser.parse("vless://example.com:443"))
        assertNull(ShareLinkParser.parse("vmess://not-base64!!"))
        assertNull(ShareLinkParser.parse("ss://bad"))
    }

    // ── SOCKS5 ──────────────────────────────────────────────────────────

    @Test
    fun parsesSocks5WithAuth() {
        val p = ShareLinkParser.parse("socks5://user:pass@socks.example.com:1080#My SOCKS")
        assertNotNull(p)
        assertEquals(Protocol.SOCKS, p!!.protocol)
        assertEquals("My SOCKS", p.name)
        assertEquals("socks.example.com", p.address)
        assertEquals(1080, p.port)
        assertEquals("user", p.fields["username"])
        assertEquals("pass", p.fields["password"])
    }

    @Test
    fun parsesSocks5WithoutAuth() {
        val p = ShareLinkParser.parse("socks5://socks.example.com:1080")
        assertNotNull(p)
        assertEquals(Protocol.SOCKS, p!!.protocol)
        assertEquals("socks.example.com", p.address)
        assertEquals(1080, p.port)
        assertTrue(p!!.fields.isEmpty())
    }

    @Test
    fun parsesSocksSchemeAlias() {
        val p = ShareLinkParser.parse("socks://user@socks.example.com:1080")
        assertNotNull(p)
        assertEquals(Protocol.SOCKS, p!!.protocol)
        assertEquals("user", p.fields["username"])
    }

    // ── HTTP proxy ─────────────────────────────────────────────────────

    @Test
    fun parsesHttpProxyWithAuth() {
        val p = ShareLinkParser.parse("http://user:pass@proxy.example.com:8080#HTTP Proxy")
        assertNotNull(p)
        assertEquals(Protocol.HTTP, p!!.protocol)
        assertEquals("HTTP Proxy", p.name)
        assertEquals("proxy.example.com", p.address)
        assertEquals(8080, p.port)
        assertEquals("user", p.fields["username"])
        assertEquals("pass", p.fields["password"])
    }

    @Test
    fun parsesHttpProxyWithoutAuth() {
        val p = ShareLinkParser.parse("http://proxy.example.com:3128")
        assertNotNull(p)
        assertEquals(Protocol.HTTP, p!!.protocol)
        assertEquals("proxy.example.com", p.address)
        assertEquals(3128, p.port)
    }

    // ── HTTPS proxy ────────────────────────────────────────────────────

    @Test
    fun parsesHttpsProxyWithAuth() {
        val p = ShareLinkParser.parse("https://user:pass@https-proxy.example.com:443#HTTPS Proxy")
        assertNotNull(p)
        assertEquals(Protocol.HTTPS, p!!.protocol)
        assertEquals("HTTPS Proxy", p.name)
        assertEquals("https-proxy.example.com", p.address)
        assertEquals(443, p.port)
        assertEquals("user", p.fields["username"])
        assertEquals("pass", p.fields["password"])
    }

    @Test
    fun parsesHttpsProxyWithoutAuth() {
        val p = ShareLinkParser.parse("https://https-proxy.example.com:8443")
        assertNotNull(p)
        assertEquals(Protocol.HTTPS, p!!.protocol)
        assertEquals("https-proxy.example.com", p.address)
        assertEquals(8443, p.port)
    }

    // ── Hysteria2 ──────────────────────────────────────────────────────

    @Test
    fun parsesHysteria2() {
        val p = ShareLinkParser.parse("hysteria2://password@hy2.example.com:443?sni=example.com&obfs=salamander&obfs-password=obf#Hy2")
        assertNotNull(p)
        assertEquals(Protocol.HYSTERIA2, p!!.protocol)
        assertEquals("Hy2", p.name)
        assertEquals("hy2.example.com", p.address)
        assertEquals(443, p.port)
        assertEquals("password", p.fields["password"])
        assertEquals("example.com", p.fields["sni"])
        assertEquals("salamander", p.fields["obfs"])
        assertEquals("obf", p.fields["obfsPassword"])
    }

    @Test
    fun parsesHysteria2Hy2Alias() {
        val p = ShareLinkParser.parse("hy2://pw@hy2.example.com:443#alias")
        assertNotNull(p)
        assertEquals(Protocol.HYSTERIA2, p!!.protocol)
        assertEquals("alias", p!!.name)
    }

    @Test
    fun parsesHysteria2Insecure() {
        val p = ShareLinkParser.parse("hysteria2://pw@hy2.example.com:443?insecure=1#insecure")
        assertNotNull(p)
        assertEquals("true", p!!.fields["allowInsecure"])
    }

    // ── TUIC ───────────────────────────────────────────────────────────

    @Test
    fun parsesTuic() {
        val p = ShareLinkParser.parse("tuic://uuid:password@tuic.example.com:443?sni=tuic.example.com&congestion_control=bbr#TUIC")
        assertNotNull(p)
        assertEquals(Protocol.TUIC, p!!.protocol)
        assertEquals("TUIC", p.name)
        assertEquals("tuic.example.com", p.address)
        assertEquals(443, p.port)
        assertEquals("uuid", p.fields["uuid"])
        assertEquals("password", p.fields["password"])
        assertEquals("tuic.example.com", p.fields["sni"])
        assertEquals("bbr", p.fields["congestionControl"])
    }

    // ── AnyTLS ─────────────────────────────────────────────────────────

    @Test
    fun parsesAnytls() {
        val p = ShareLinkParser.parse("anytls://password@anytls.example.com:443?sni=anytls.example.com#AnyTLS")
        assertNotNull(p)
        assertEquals(Protocol.ANYTLS, p!!.protocol)
        assertEquals("AnyTLS", p.name)
        assertEquals("anytls.example.com", p.address)
        assertEquals(443, p.port)
        assertEquals("password", p.fields["password"])
        assertEquals("anytls.example.com", p.fields["sni"])
    }

    // ── Hysteria v1 ────────────────────────────────────────────────────

    @Test
    fun parsesHysteria1() {
        val p = ShareLinkParser.parse("hysteria://hy1.example.com:443?auth=secret&peer=hy1.example.com&upmbps=100&downmbps=200&insecure=1#Hysteria1")
        assertNotNull(p)
        assertEquals(Protocol.HYSTERIA1, p!!.protocol)
        assertEquals("Hysteria1", p.name)
        assertEquals("hy1.example.com", p.address)
        assertEquals(443, p.port)
        assertEquals("secret", p.fields["password"])
        assertEquals("hy1.example.com", p.fields["sni"])
        assertEquals("100", p.fields["upMbps"])
        assertEquals("200", p.fields["downMbps"])
        assertEquals("true", p.fields["allowInsecure"])
    }

    // ── Shadowsocks legacy ─────────────────────────────────────────────

    @Test
    fun parsesLegacyShadowsocks() {
        val json = "aes-256-gcm:secret@ss.example.com:8388"
        val b64 = android.util.Base64.encodeToString(json.toByteArray(), android.util.Base64.NO_WRAP)
        val p = ShareLinkParser.parse("ss://$b64#Legacy SS")
        assertNotNull(p)
        assertEquals(Protocol.SHADOWSOCKS, p!!.protocol)
        assertEquals("Legacy SS", p.name)
        assertEquals("ss.example.com", p.address)
        assertEquals(8388, p.port)
        assertEquals("aes-256-gcm", p.fields["method"])
        assertEquals("secret", p.fields["password"])
    }

    // ── Round-trip: parse then share link ──────────────────────────────

    @Test
    fun httpsProxyRoundTripThroughShareLink() {
        val parsed = ShareLinkParser.parse("https://user:pass@https-proxy.example.com:443#RoundTrip")
        assertNotNull(parsed)
        val shared = ProfileShareLink.shareText(parsed!!)
        assertNotNull(shared)
        assertTrue(shared!!.startsWith("https://"))
        assertTrue(shared!!.contains("user:pass"))
        assertTrue(shared!!.contains("https-proxy.example.com:443"))
        val reparsed = ShareLinkParser.parse(shared!!)
        assertNotNull(reparsed)
        assertEquals(Protocol.HTTPS, reparsed!!.protocol)
        assertEquals("https-proxy.example.com", reparsed.address)
        assertEquals(443, reparsed.port)
    }
}
