package com.crystaln.vpn.wg

import android.content.Context
import com.crystaln.vpn.data.Profile
import com.crystaln.vpn.data.SettingsStore
import com.crystaln.vpn.service.splitTunnelPlan
import java.io.BufferedReader
import java.io.StringReader
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.Config
import org.amnezia.awg.crypto.Key

/**
 * Plain WireGuard tunnel. Runs on the AmneziaWG userspace core
 * (amneziawg-go is a WireGuard superset: standard wg-quick configs work
 * unchanged; junk/obfuscation params simply stay at defaults).
 */
class WireGuardTunnel(context: Context, private val profile: Profile) : Tunnel {

    private val appContext = context.applicationContext
    private val backend = GoBackend(appContext)
    private val config: Config = Config.parse(
        BufferedReader(StringReader(applySplitTunnel(appContext, WgConfigNormalizer.normalize(profile.wgConfig)))),
    )

    /** Public key of the first [Peer], used to look up its handshake stats. */
    private val peerKey: Key? = config.peers.firstOrNull()?.publicKey

    @Volatile
    private var up = false

    override fun getName(): String =
        "cn" + profile.id.hashCode().toString(16).take(10).ifBlank { "wg" }

    override fun onStateChange(newState: Tunnel.State) {
        up = newState == Tunnel.State.UP
    }

    fun up() {
        backend.setState(this, Tunnel.State.UP, config)
        up = true
    }

    fun down() {
        backend.setState(this, Tunnel.State.DOWN, null)
        up = false
    }

    fun isUp(): Boolean = up

    fun traffic(): Pair<Long, Long>? {
        if (!isUp()) return null
        val stats = backend.getStatistics(this) ?: return null
        return stats.totalRx() to stats.totalTx()
    }

    /**
     * True once the peer has completed at least one Noise handshake — the
     * only real proof that the server is alive and the keys match (a tunnel
     * being "UP" merely means the config was applied).
     */
    fun handshakeHappened(): Boolean {
        val key = peerKey ?: return true // nothing to verify against
        val stats = backend.getStatistics(this) ?: return false
        return (stats.peer(key)?.latestHandshakeEpochMillis ?: 0L) > 0L
    }

    /** Epoch millis of the peer's last handshake, or 0 if there was none yet. */
    fun lastHandshakeAt(): Long {
        val key = peerKey ?: return 0L
        val stats = backend.getStatistics(this) ?: return 0L
        return stats.peer(key)?.latestHandshakeEpochMillis ?: 0L
    }
}

/**
 * Applies Android split-tunnel settings to a normalized WG/AWG config text:
 * GoBackend turns IncludedApplications/ExcludedApplications into the
 * VpnService allowed/disallowed lists (must not be mixed — the plan
 * guarantees exactly one side is populated).
 */
internal fun applySplitTunnel(context: Context, normalizedConfig: String): String {
    val plan = splitTunnelPlan(
        mode = SettingsStore.splitMode(context),
        splitApps = SettingsStore.splitApps(context),
        ownPackage = context.packageName,
    )
    val excluded = if (plan.disallowAllInstalled) {
        try {
            context.packageManager.getInstalledApplications(0).map { it.packageName }.toSet()
        } catch (_: Throwable) {
            plan.disallowed
        }
    } else {
        plan.disallowed
    }
    return WgConfigNormalizer.withSplitTunnelApps(
        normalizedConfig,
        included = plan.allowed,
        excluded = excluded,
    )
}
