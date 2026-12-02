package com.crystaln.vpn.desktop.net

/**
 * Sanitize a wg-quick config before running it as root.
 *
 * `wg-quick` executes PreUp/PostUp/PreDown/PostDown hook commands as the
 * invoking user (root). Imported profiles are untrusted, so strip hooks and
 * other root-sensitive keys. Keep only keys wg-quick needs for tunneling.
 */
object WgQuickSanitize {

    private val stripKeys = setOf(
        "preup", "postup", "predown", "postdown", // root command hooks
        "saveconfig", // can rewrite config as root
        "table", // can change routing table
        "fwmark", // can change firewall marks
        "listenport", // can bind privileged port
        "include", // can pull in arbitrary files
    )

    fun sanitize(config: String): String {
        val out = StringBuilder()
        for (raw in config.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) {
                out.append(raw).append('\n')
                continue
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                out.append(raw).append('\n')
                continue
            }
            val key = line.substringBefore('=').trim().lowercase()
            if (key in stripKeys) continue
            out.append(raw).append('\n')
        }
        return out.toString().trimEnd().plus("\n")
    }
}
