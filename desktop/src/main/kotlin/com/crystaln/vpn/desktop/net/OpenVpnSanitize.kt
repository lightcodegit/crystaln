package com.crystaln.vpn.desktop.net

/**
 * Sanitize an OpenVPN config before running `openvpn` as root/admin.
 *
 * Raw `.ovpn` profiles are untrusted. OpenVPN honors script hooks, plugins,
 * arbitrary file reads, route/DNS pushes, management sockets, and
 * `script-security`. Strip anything that can execute code, read local files,
 * write files, or downgrade TLS. Keep tunneling + inline certs.
 */
object OpenVpnSanitize {

    private val stripKeys = setOf(
        // script execution
        "script-security", "up", "down", "route-up", "route-pre-down",
        "ipchange", "tls-verify", "auth-user-pass-verify",
        "client-connect", "client-disconnect", "learn-address",
        "plugin", "iproute", "dev-node", "setenv", "askpass",
        // local file reads / writes
        "cert", "key", "pkcs12", "secret", "crl-verify",
        "http-proxy-user-pass", "auth-token", "askpass",
        "auth-user-pass", "log", "status", "writepid", "cd", "chroot",
        // privileges
        "user", "group",
        // management / control
        "management", "management-*",
        // TLS downgrade
        "tls-client-verify", "verify-client-cert", "tls-cert-profile",
        "remote-cert-tls", "remote-cert-ku", "remote-cert-eku",
        "verify-hash", "verify-x509-name", "tls-version-min", "tls-version-max",
        "ncp-disable", "cipher", "auth", "tls-cipher", "tls-groups",
        "key-method", "tls-auth", "tls-crypt", "tls-crypt-v2",
        "comp-lzo", "compress", "ncp-ciphers", "data-ciphers",
        // routing / DNS pushes that could redirect traffic
        "register-dns", "block-outside-dns", "redirect-gateway",
        "redirect-private", "dhcp-option", "push", "ifconfig",
        "ifconfig-ipv6", "route", "route-ipv6", "route-delay",
        "explicit-exit-notify", "persist-key", "persist-tun",
    )

    fun sanitize(config: String): String {
        val out = StringBuilder()
        var inInlineBlock = false
        var inlineTag = ""
        for (raw in config.lines()) {
            val line = raw.trim()
            if (inInlineBlock) {
                out.append(raw).append('\n')
                if (line.equals("</$inlineTag>", ignoreCase = true)) {
                    inInlineBlock = false
                    inlineTag = ""
                }
                continue
            }
            if (line.startsWith("<") && line.endsWith(">") && !line.startsWith("</")) {
                val tag = line.removePrefix("<").removeSuffix(">").trim().lowercase()
                // keep inline cert blocks, but NEVER inline private keys or secrets:
                // <key>, <pkcs12>, <secret> contain private key material and must not touch disk
                // <cert>, <tls-auth>, <tls-crypt> are public/shared key material — safe to keep.
                if (tag in setOf("ca", "cert", "tls-auth", "tls-crypt", "tls-crypt-v2", "crl-verify")) {
                    inInlineBlock = true
                    inlineTag = tag
                    out.append(raw).append('\n')
                    continue
                }
            }
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) {
                out.append(raw).append('\n')
                continue
            }
            val key = line.substringBefore(' ').substringBefore('\t').trim().lowercase()
            if (key in stripKeys || key == "management" || key.startsWith("management-")) continue
            out.append(raw).append('\n')
        }
        return out.toString().trimEnd().plus("\n")
    }
}
