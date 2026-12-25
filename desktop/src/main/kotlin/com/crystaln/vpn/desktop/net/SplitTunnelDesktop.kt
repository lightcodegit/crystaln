package com.crystaln.vpn.desktop.net

import com.crystaln.vpn.data.SettingsStore
import java.math.BigInteger
import java.net.InetAddress

/**
 * Desktop split tunneling for the non-Xray backends. Xray-family profiles
 * already route by domain/IP inside the Xray config; WireGuard needs
 * AllowedIPs arithmetic and OpenVPN needs explicit route lines. All
 * functions here are pure (DNS resolution is a separate, best-effort step)
 * so the address math is unit-testable.
 */
internal object SplitTunnelDesktop {

    private data class Interval(val start: BigInteger, val end: BigInteger)

    private data class Parsed(val bits: Int, val start: BigInteger, val end: BigInteger, val prefix: Int)

    /**
     * Resolves domain rules to IP strings; IP/CIDR rules pass through
     * (validated). Unresolvable domains are skipped silently: callers log
     * when nothing at all resolved.
     */
    fun resolveRuleStrings(rules: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in rules) {
            val r = raw.trim()
            if (r.isEmpty()) continue
            val ipPart = r.substringBefore('/')
            val looksIp = ipPart.all { it.isDigit() || it == '.' } ||
                (':' in ipPart && ipPart.all { it.isLetterOrDigit() || it == ':' })
            if (looksIp) {
                if (parseInterval(r) != null) out.add(r)
                continue
            }
            try {
                InetAddress.getAllByName(ipPart).forEach { addr ->
                    addr.hostAddress?.let { out.add(it) }
                }
            } catch (_: Throwable) {
                // DNS is best-effort at connect time; the rule simply misses.
            }
        }
        return out.toList()
    }

    /**
     * Computes the effective AllowedIPs for [mode]. [resolvedRules] must
     * already be IP/CIDR strings (see [resolveRuleStrings]). ONLY with no
     * valid rules falls back to [current] so a DNS outage cannot produce
     * an empty AllowedIPs that wg-quick would reject.
     */
    fun splitAllowedIps(
        current: List<String>,
        mode: SettingsStore.SplitTunnelMode,
        resolvedRules: List<String>,
    ): List<String> = when (mode) {
        SettingsStore.SplitTunnelMode.OFF -> current
        SettingsStore.SplitTunnelMode.ONLY -> {
            val included = intervalsOf(resolvedRules)
            cidrsText(included).ifEmpty { current }
        }
        SettingsStore.SplitTunnelMode.EXCLUDE -> {
            val base = intervalsOf(current)
            val cut = intervalsOf(resolvedRules)
            val result = base.keys.associateWith { bits ->
                subtract(base.getValue(bits), cut[bits].orEmpty())
            }
            cidrsText(result)
        }
    }

    /** Rewrites the AllowedIPs line(s) of a wg-quick style config. */
    fun applyToWgConfig(
        config: String,
        mode: SettingsStore.SplitTunnelMode,
        resolvedRules: List<String>,
    ): String {
        if (mode == SettingsStore.SplitTunnelMode.OFF) return config
        val lines = config.lines().toMutableList()
        val allowedIdx = lines.indices.filter { isAllowedIpsLine(lines[it]) }
        val current = allowedIdx.flatMap { idx ->
            lines[idx].substringAfter('=', "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }
        val base = current.ifEmpty { listOf("0.0.0.0/0", "::/0") }
        val computed = splitAllowedIps(base, mode, resolvedRules)
        if (computed.isEmpty()) return config
        val joined = computed.joinToString(", ")
        if (allowedIdx.isEmpty()) {
            val peerIdx = lines.indexOfFirst { it.trim().equals("[Peer]", ignoreCase = true) }
            if (peerIdx < 0) return config
            lines.add(peerIdx + 1, "AllowedIPs = $joined")
        } else {
            lines[allowedIdx.first()] = "AllowedIPs = $joined"
            for (idx in allowedIdx.drop(1).asReversed()) lines.removeAt(idx)
        }
        return lines.joinToString("\n").trimEnd() + "\n"
    }

    /** Appends OpenVPN route lines for [mode]; IPv4 rules only. */
    fun applyToOpenVpnConfig(
        config: String,
        mode: SettingsStore.SplitTunnelMode,
        resolvedRules: List<String>,
    ): String {
        if (mode == SettingsStore.SplitTunnelMode.OFF) return config
        val v4 = resolvedRules.mapNotNull { v4NetworkMask(it) }
        if (v4.isEmpty()) return config
        val gateway = if (mode == SettingsStore.SplitTunnelMode.ONLY) "vpn_gateway" else "net_gateway"
        val extra = buildList {
            if (mode == SettingsStore.SplitTunnelMode.ONLY) add("route-nopull")
            v4.forEach { (network, mask) -> add("route $network $mask $gateway") }
        }
        return config.trimEnd() + "\n" + extra.joinToString("\n") + "\n"
    }

    // -- address math -------------------------------------------------------

    private fun isAllowedIpsLine(line: String): Boolean =
        Regex("""^\s*AllowedIPs\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(line)

    private fun intervalsOf(entries: List<String>): Map<Int, List<Interval>> =
        entries.mapNotNull { parseInterval(it) }
            .groupBy({ it.bits }, { Interval(it.start, it.end) })
            .mapValues { (_, list) -> merge(list) }

    private fun cidrsText(byBits: Map<Int, List<Interval>>): List<String> =
        byBits.entries.sortedBy { it.key }.flatMap { (bits, intervals) -> intervalsToCidrs(intervals, bits) }

    private fun parseInterval(entry: String): Parsed? {
        val trimmed = entry.trim()
        val ipPart = trimmed.substringBefore('/')
        val addr = try {
            InetAddress.getByName(ipPart)
        } catch (_: Throwable) {
            return null
        }
        val bytes = addr.address
        val bits = bytes.size * 8
        val ip = BigInteger(1, bytes)
        val prefix = if ('/' in trimmed) {
            trimmed.substringAfter('/').trim().toIntOrNull() ?: return null
        } else {
            bits
        }
        if (prefix !in 0..bits) return null
        val hostBits = bits - prefix
        val start = ip.shiftRight(hostBits).shiftLeft(hostBits)
        val end = start + BigInteger.ONE.shiftLeft(hostBits) - BigInteger.ONE
        return Parsed(bits, start, end, prefix)
    }

    private fun merge(intervals: List<Interval>): List<Interval> {
        if (intervals.isEmpty()) return emptyList()
        val sorted = intervals.sortedBy { it.start }
        val out = mutableListOf(sorted.first())
        for (iv in sorted.drop(1)) {
            val last = out.last()
            if (iv.start <= last.end + BigInteger.ONE) {
                if (iv.end > last.end) out[out.lastIndex] = Interval(last.start, iv.end)
            } else {
                out.add(iv)
            }
        }
        return out
    }

    private fun subtract(base: List<Interval>, cut: List<Interval>): List<Interval> {
        if (cut.isEmpty()) return base
        val out = mutableListOf<Interval>()
        for (b in base) {
            var cur = b.start
            for (c in cut) {
                if (c.end < cur) continue
                if (c.start > b.end) break
                if (c.start > cur) out.add(Interval(cur, c.start - BigInteger.ONE))
                if (c.end >= cur) cur = c.end + BigInteger.ONE
                if (cur > b.end) break
            }
            if (cur <= b.end) out.add(Interval(cur, b.end))
        }
        return merge(out)
    }

    private fun intervalsToCidrs(intervals: List<Interval>, bits: Int): List<String> {
        val out = mutableListOf<String>()
        for (iv in intervals) {
            var start = iv.start
            val end = iv.end
            while (start <= end) {
                val align = maxAlign(start, bits)
                val range = maxRange(end - start + BigInteger.ONE)
                val size = minOf(align, range)
                val prefix = bits - (size.bitLength() - 1)
                out.add("${ipString(start, bits)}/$prefix")
                start += size
            }
        }
        return out
    }

    private fun maxAlign(start: BigInteger, bits: Int): BigInteger =
        if (start == BigInteger.ZERO) BigInteger.ONE.shiftLeft(bits)
        else start.and(start.negate())

    private fun maxRange(count: BigInteger): BigInteger =
        BigInteger.ONE.shiftLeft(count.bitLength() - 1)

    private fun ipString(value: BigInteger, bits: Int): String {
        if (bits == 128 && value == BigInteger.ZERO) return "::"
        val raw = value.toByteArray()
        val len = bits / 8
        val bytes = ByteArray(len)
        val copyLen = minOf(len, raw.size)
        System.arraycopy(raw, raw.size - copyLen, bytes, len - copyLen, copyLen)
        return InetAddress.getByAddress(bytes).hostAddress.orEmpty()
    }

    private fun v4NetworkMask(entry: String): Pair<String, String>? {
        val parsed = parseInterval(entry.trim()) ?: return null
        if (parsed.bits != 32) return null
        val mask = if (parsed.prefix == 0) BigInteger.ZERO
        else (BigInteger.ONE.shiftLeft(parsed.prefix) - BigInteger.ONE).shiftLeft(32 - parsed.prefix)
        return ipString(parsed.start, 32) to ipString(mask, 32)
    }
}
