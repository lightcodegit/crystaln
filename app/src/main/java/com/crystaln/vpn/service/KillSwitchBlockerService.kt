package com.crystaln.vpn.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.crystaln.vpn.R
import com.crystaln.vpn.ui.MainActivity
import java.io.FileInputStream

/**
 * Kill-switch blocker for Android: a blackhole TUN interface that absorbs
 * (reads and discards) every packet. VpnManager starts it when the active
 * tunnel dies unexpectedly while the kill-switch setting is on, and stops
 * it on connect()/stop(). Traffic stalls in the unread fd buffer / drain
 * thread instead of leaking out the physical network. Protection lasts
 * while this process lives; Android always-on + lockdown covers reboot.
 */
class KillSwitchBlockerService : VpnService() {

    @Volatile
    private var running = false

    private var tun: ParcelFileDescriptor? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdown()
                VpnManager.notifyBlockerStopped()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                if (running) return START_STICKY
                startForegroundCompat()
                running = true
                acquireWakeLock()
                // The dying tunnel service may still be registered with the
                // system when we start: establish() then returns null until
                // it fully tears down. Retry briefly instead of giving up.
                Thread({
                    var fd: ParcelFileDescriptor? = null
                    var attempts = 0
                    while (running && fd == null && attempts < 20) {
                        fd = try {
                            establishBlackhole()
                        } catch (t: Throwable) {
                            Log.d("KillSwitchBlocker", "establish failed: ${t.javaClass.simpleName}: ${t.message}")
                            null
                        }
                        if (fd == null) {
                            attempts++
                            try {
                                Thread.sleep(250)
                            } catch (_: InterruptedException) {
                                break
                            }
                        }
                    }
                    if (fd == null) {
                        Log.d("KillSwitchBlocker", "giving up after $attempts attempts")
                        if (running) {
                            // No VPN permission (never granted) or another VPN
                            // won: nothing we can block with, give up quietly.
                            VpnManager.notifyBlockerStopped()
                            stopSelf()
                        }
                        return@Thread
                    }
                    tun = fd
                    Log.d("KillSwitchBlocker", "blackhole established")
                    if (!running) {
                        shutdown()
                        return@Thread
                    }
                    drain(fd)
                }, "killswitch-blocker").start()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun establishBlackhole(): ParcelFileDescriptor? {
        // Default blocking fd: the drain thread reads and discards forever.
        // Builder requires at least one interface address before establish().
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .addAddress("26.26.26.1", 30)
        var routed = false
        try {
            builder.addRoute("0.0.0.0", 0)
            routed = true
        } catch (_: Throwable) {
        }
        try {
            builder.addRoute("::", 0)
            routed = true
        } catch (_: Throwable) {
        }
        if (!routed) return null
        return builder.establish()
    }

    private fun drain(fd: ParcelFileDescriptor) {
        val buf = ByteArray(32 * 1024)
        try {
            val input = FileInputStream(fd.fileDescriptor)
            while (running) {
                val n = input.read(buf)
                if (n < 0) break
            }
        } catch (_: Throwable) {
            // fd closed on shutdown: normal exit path.
        }
    }

    private fun shutdown() {
        running = false
        releaseWakeLock()
        try {
            tun?.close()
        } catch (_: Throwable) {
        }
        tun = null
    }

    override fun onRevoke() {
        shutdown()
        stopSelf()
    }

    override fun onDestroy() {
        shutdown()
        VpnManager.notifyBlockerStopped()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock?.isHeld == true) return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CrystalN:KillSwitch")
            wakeLock?.setReferenceCounted(false)
            wakeLock?.acquire()
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {
        }
        wakeLock = null
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CrystalVpnService.CHANNEL_ID,
                    getString(R.string.notif_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, KillSwitchBlockerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            3,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CrystalVpnService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.kill_switch_title))
            .setContentText(getString(R.string.kill_switch_blocked_text))
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    companion object {
        const val ACTION_START = "com.crystaln.vpn.KILL_SWITCH_START"
        const val ACTION_STOP = "com.crystaln.vpn.KILL_SWITCH_STOP"
        const val NOTIF_ID = 3

        fun startIntent(context: Context): Intent =
            Intent(context, KillSwitchBlockerService::class.java).setAction(ACTION_START)

        fun stopIntent(context: Context): Intent =
            Intent(context, KillSwitchBlockerService::class.java).setAction(ACTION_STOP)
    }
}
