package com.crystaln.vpn.service

import android.app.Notification
import android.app.NotificationChannel
import android.os.PowerManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.crystaln.vpn.R
import com.crystaln.vpn.data.Profile
import com.crystaln.vpn.data.ProfileStore
import com.crystaln.vpn.data.SettingsStore
import com.crystaln.vpn.hysteria.HysteriaCore
import com.crystaln.vpn.singbox.SingBoxCore
import com.crystaln.vpn.ui.MainActivity
import com.crystaln.vpn.xray.XrayConfigBuilder
import com.crystaln.vpn.xray.XrayCore
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Which apps a [VpnService.Builder] gets for the split-tunnel mode. */
internal data class SplitTunnelPlan(
    val allowed: Set<String>,
    val disallowed: Set<String>,
    val disallowAllInstalled: Boolean,
)

/**
 * Pure split-tunnel decision (unit-testable without a device). The Builder
 * lists are mutually exclusive — mixing them throws
 * UnsupportedOperationException — so exactly one side is populated.
 */
internal fun splitTunnelPlan(mode: Int, splitApps: Set<String>, ownPackage: String): SplitTunnelPlan {
    val selected = splitApps - ownPackage
    return when {
        // ONLY + selection: allowed-list mode (own core bypasses automatically).
        mode == 2 && selected.isNotEmpty() ->
            SplitTunnelPlan(selected, emptySet(), disallowAllInstalled = false)
        // EXCLUDE: selected bypass via the disallowed list; own always there.
        mode == 1 ->
            SplitTunnelPlan(emptySet(), selected + ownPackage, disallowAllInstalled = false)
        // ONLY + empty selection: nothing goes through the VPN.
        mode == 2 ->
            SplitTunnelPlan(emptySet(), setOf(ownPackage), disallowAllInstalled = true)
        else ->
            SplitTunnelPlan(emptySet(), setOf(ownPackage), disallowAllInstalled = false)
    }
}

/** Applies the current split-tunnel settings to a [VpnService.Builder]. */
internal fun applySplitTunnelPlan(builder: VpnService.Builder, context: Context) {
    val plan = splitTunnelPlan(
        mode = SettingsStore.splitMode(context),
        splitApps = SettingsStore.splitApps(context),
        ownPackage = context.packageName,
    )
    plan.allowed.forEach { pkg ->
        try { builder.addAllowedApplication(pkg) } catch (_: Throwable) { }
    }
    plan.disallowed.forEach { pkg ->
        try { builder.addDisallowedApplication(pkg) } catch (_: Throwable) { }
    }
    if (plan.disallowAllInstalled) {
        // ONLY mode with an empty selection: nothing uses the VPN.
        try {
            context.packageManager.getInstalledApplications(0).forEach { ai ->
                try { builder.addDisallowedApplication(ai.packageName) } catch (_: Throwable) { }
            }
        } catch (_: Throwable) { }
    }
}

/**
 * VpnService for the Xray-family protocols.
 *
 * Runs the Xray core with a TUN inbound bound to the interface established
 * here. The app's own package is disallowed from the VPN so core traffic
 * bypasses the tunnel (no protect() per-socket dance needed).
 */
class CrystalVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tun: ParcelFileDescriptor? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var running = false

    /** Echoed from the start intent; guards stale callbacks. */
    @Volatile
    private var sessionToken: String? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // ignore stale stop tokens from an old session; notification/app stop has none
                val stopToken = intent?.getStringExtra(EXTRA_TOKEN)
                if (stopToken != null && stopToken != sessionToken) return START_NOT_STICKY
                shutdown()
                return START_NOT_STICKY
            }

            ACTION_START, null -> {
                val id = intent?.getStringExtra(EXTRA_PROFILE_ID)
                val profile = id?.let { ProfileStore.load(this).firstOrNull { p -> p.id == it } }
                    ?: ProfileStore.selected(this)
                if (profile == null || profile.isWireGuardFamily || profile.isOpenVpn) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                running = true
                sessionToken = intent?.getStringExtra(EXTRA_TOKEN)
                acquireWakeLock()
                startTunnel(profile)
            }
        }
        return START_STICKY
    }

    private fun startTunnel(profile: Profile) {
        notifyConnecting(profile.name)
        VpnManager.notifyState(VpnManager.State.STARTING, profile, sessionToken)
        scope.launch {
            try {
                XrayCore.initEnv(applicationContext)
                val fd = establishInterface(profile)
                if (fd == null) {
                    fail("establish() returned null")
                    return@launch
                }
                tun = fd
                // Hysteria2: the hysteria core (child process) must be up and
                // serving its local SOCKS before the Xray router starts — its
                // outbound points there.
                if (profile.isHysteria) {
                    try {
                        HysteriaCore.start(applicationContext, profile)
                    } catch (t: Throwable) {
                        fail(t.message ?: "hysteria core failed to start")
                        return@launch
                    }
                }
                // Sing-box family (TUIC/AnyTLS/Hysteria v1): same pattern.
                if (profile.isSingBoxFamily) {
                    try {
                        SingBoxCore.start(applicationContext, profile)
                    } catch (t: Throwable) {
                        fail(t.message ?: "sing-box core failed to start")
                        return@launch
                    }
                }
                // A started core says nothing about the server: it binds the
                // TUN happily even with the server off. Wait for the first
                // bytes received through the proxy outbound (system network
                // validation probes the new VPN within seconds) before
                // claiming CONNECTED.
                val configJson = XrayConfigBuilder.build(
                    profile,
                    XrayConfigBuilder.Options(
                        dnsViaTunnel = SettingsStore.dnsViaTunnel(applicationContext),
                        dnsServer = SettingsStore.dnsServer(applicationContext),
                        blockAds = SettingsStore.blockAds(applicationContext),
                        probePort = PROBE_SOCKS_PORT,
                    ),
                )
                XrayCore.start(configJson, fd.fd)
                VpnManager.notifyChecking(true, sessionToken)
                val timeoutMs = SettingsStore.checkTimeoutSec(applicationContext)
                    .coerceIn(3, 60) * 1000L
                if (!awaitConnectionProof(
                        applicationContext,
                        timeoutMs,
                    )
                ) {
                    fail(getString(R.string.server_unreachable))
                    return@launch
                }
                VpnManager.notifyChecking(false, sessionToken)
                VpnManager.notifyState(VpnManager.State.CONNECTED, profile, sessionToken)
                notifyConnected(profile.name)
            } catch (t: Throwable) {
                fail(t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private fun establishInterface(profile: Profile): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession(profile.name)
            .setMtu(XrayConfigBuilder.TUN_MTU)
            .addAddress("26.26.26.1", 30)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")
            .addDnsServer("8.8.8.8")
        // Split tunneling (plan keeps Builder lists unmixed; in allowed-list
        // mode every un-added app — this core included — bypasses the VPN,
        // which also keeps core outbound traffic from looping into the TUN).
        applySplitTunnelPlan(builder, applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        return builder.establish()
    }

    /**
     * Waits until the connection is proven live, using the user's configured
     * check URL and timeout. Two independent proofs, either is enough:
     * 1. An active HTTP probe through the tunnel: the app connects to the
     *    core's local SOCKS inbound (the app itself is excluded from the
     *    TUN, so a plain request would bypass the VPN) and requests the URL.
     * 2. The passive byte-wait fallback: the core's outbound reports
     *    received bytes (system validation traffic flowing through).
     */
    private suspend fun awaitConnectionProof(
        context: Context,
        timeoutMs: Long,
    ): Boolean {
        val url = SettingsStore.checkUrl(context)
        val deadline = System.currentTimeMillis() + timeoutMs
        // Probe attempts and the passive traffic wait run concurrently: a
        // slow/hanging probe (up to its timeout) must not delay noticing
        // tunnel bytes, and both sides poll fast so CONNECTED fires as soon
        // as either proof lands instead of at the next 600 ms tick.
        return coroutineScope {
            val probeJob = async(Dispatchers.IO) {
                while (running && System.currentTimeMillis() < deadline) {
                    val remaining = (deadline - System.currentTimeMillis()).coerceIn(200L, 4000L)
                    if (runHttpProbe(url, remaining)) return@async true
                    delay(100)
                }
                false
            }
            try {
                withTimeoutOrNull(timeoutMs) {
                    while (running) {
                        if (probeJob.isCompleted) return@withTimeoutOrNull probeJob.await()
                        val traffic = XrayCore.traffic()
                        if (traffic != null && traffic.first > 0) return@withTimeoutOrNull true
                        delay(50)
                    }
                    false
                } ?: false
            } finally {
                probeJob.cancel()
            }
        }
    }

    private fun runHttpProbe(url: String, timeoutMs: Long): Boolean = try {
        // SSRF-защита: не пробуем приватные/локальные адреса даже если URL
        // попал в настройки мимо валидатора SettingsStore.setCheckUrl
        // (через бэкап, прямую запись SharedPreferences и т.д.).
        if (!isSafeProbeUrl(url)) return false
        val conn = URL(url).openConnection(
            Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", PROBE_SOCKS_PORT)),
        ) as HttpURLConnection
        conn.connectTimeout = timeoutMs.toInt()
        conn.readTimeout = timeoutMs.toInt()
        conn.instanceFollowRedirects = false
        conn.useCaches = false
        val ok = conn.responseCode in 200..399
        conn.disconnect()
        ok
    } catch (_: Throwable) {
        false
    }

    /** SSRF-защита для URL проверки соединения. Блокирует loopback, link-local,
 * site-local/private диапазоны и не-HTTP(S) схемы. */
private fun isSafeProbeUrl(url: String): Boolean {
    return try {
        val uri = java.net.URI(url)
        if (!uri.scheme.equals("http", ignoreCase = true) &&
            !uri.scheme.equals("https", ignoreCase = true)
        ) return false
        if (uri.host.isNullOrBlank()) return false
        java.net.InetAddress.getAllByName(uri.host!!).none { addr ->
            addr.isLoopbackAddress || addr.isAnyLocalAddress ||
                addr.isLinkLocalAddress || addr.isSiteLocalAddress
        }
    } catch (_: Exception) {
        false
    }
}

    private fun fail(message: String) {
        running = false
        shutdown()
        VpnManager.notifyError(message, sessionToken)
        stopSelf()
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock?.isHeld == true) return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CrystalN:VpnTunnel")
            wakeLock?.setReferenceCounted(false)
            wakeLock?.acquire()
        } catch (_: Throwable) { }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) { }
        wakeLock = null
    }

    private fun shutdown() {
        running = false
        releaseWakeLock()
        XrayCore.stop()
        HysteriaCore.stop()
        SingBoxCore.stop()
        try {
            tun?.close()
        } catch (_: Exception) {
        }
        tun = null
    }

    override fun onRevoke() {
        shutdown()
        VpnManager.notifyState(VpnManager.State.OFF, null, sessionToken)
        stopSelf()
    }

    override fun onDestroy() {
        shutdown()
        scope.cancel()
        VpnManager.notifyState(VpnManager.State.OFF, null, sessionToken)
        super.onDestroy()
    }

    private fun notifyConnecting(name: String) = notify(buildNotification(name, getString(R.string.notif_connecting)))

    private fun notifyConnected(name: String) {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CrystalVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        // Hands the foreground notification over to the status ticker: it
        // keeps posting on NOTIF_ID with live speed, replacing this row.
        VpnStatusNotification.startForeground(this, NOTIF_ID, CHANNEL_ID, name, stopIntent)
    }

    private fun buildNotification(name: String, text: String): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CrystalVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSubText(name)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun notify(n: Notification) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        startForeground(NOTIF_ID, n)
    }

    companion object {
        const val CHANNEL_ID = "crystaln_vpn"
        const val NOTIF_ID = 1
        const val ACTION_START = "com.crystaln.vpn.START"
        const val ACTION_STOP = "com.crystaln.vpn.STOP"
        const val EXTRA_PROFILE_ID = "profile_id"
        const val EXTRA_TOKEN = "session_token"

        /** Max wait for the first server response before declaring failure. */
        const val PROBE_TIMEOUT_MS = 15_000L

        /** Local SOCKS inbound port for the active connectivity probe. */
        private const val PROBE_SOCKS_PORT = 17533

        fun startIntent(context: Context, profile: Profile): Intent =
            Intent(context, CrystalVpnService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PROFILE_ID, profile.id)
                .putExtra(EXTRA_TOKEN, VpnManager.currentToken())

        fun stopIntent(context: Context): Intent =
            Intent(context, CrystalVpnService::class.java).setAction(ACTION_STOP)
                .putExtra(EXTRA_TOKEN, VpnManager.currentToken())
    }
}
