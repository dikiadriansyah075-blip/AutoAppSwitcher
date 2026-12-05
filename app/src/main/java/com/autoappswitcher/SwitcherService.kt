package com.autoappswitcher

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.autoappswitcher.SwitcherState.Status

class SwitcherService : Service() {

    companion object {
        const val ACTION_START = "ais.START"
        const val ACTION_PAUSE = "ais.PAUSE"
        const val ACTION_RESUME = "ais.RESUME"
        const val ACTION_STOP = "ais.STOP"
        private const val CHANNEL = "ais_channel"
        private const val NOTIF_ID = 1

        fun send(c: Context, action: String) {
            val i = Intent(c, SwitcherService::class.java).setAction(action)
            if (action == ACTION_START) c.startForegroundService(i) else c.startService(i)
        }
    }

    private val S = SwitcherState
    private val handler = Handler(Looper.getMainLooper())
    private var d1 = 15
    private var d2 = 10
    private var maxCycles = 0
    private var cyclesDone = 0
    private var endAt = 0L
    private var lastSec = -1L

    private val tick = object : Runnable {
        override fun run() {
            if (S.status != Status.RUNNING) return
            val rem = endAt - SystemClock.elapsedRealtime()
            if (rem <= 0) {
                advance()
            } else {
                S.remainingMs = rem
                val sec = (rem + 999) / 1000
                if (sec != lastSec) { lastSec = sec; notifyUpdate() }
                S.publish()
            }
            if (S.status == Status.RUNNING) handler.postDelayed(this, 200)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start()
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_STOP -> stopAll(false)
            else -> if (S.status == Status.IDLE) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start() {
        createChannel()
        val list = Prefs.apps(this)
        goForeground()
        if (list.isEmpty()) { stopAll(false); return }
        d1 = Prefs.d1(this).coerceAtLeast(1)
        d2 = Prefs.d2(this).coerceAtLeast(1)
        maxCycles = Prefs.maxCycles(this)
        cyclesDone = 0
        S.apps = list
        S.index = 0
        S.round = 1
        S.cycle = 1
        S.finished = false
        S.status = Status.RUNNING
        enterSlot()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun pause() {
        if (S.status != Status.RUNNING) return
        S.remainingMs = (endAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
        S.status = Status.PAUSED
        handler.removeCallbacks(tick)
        notifyUpdate(); S.publish()
    }

    private fun resume() {
        if (S.status != Status.PAUSED) return
        endAt = SystemClock.elapsedRealtime() + S.remainingMs
        S.status = Status.RUNNING
        handler.removeCallbacks(tick)
        handler.post(tick)
        notifyUpdate(); S.publish()
    }

    /** Pindah ke aplikasi berikutnya. Hanya ada Putaran 1 dan Putaran 2 yang bergantian. */
    private fun advance() {
        S.index++
        if (S.index >= S.apps.size) {
            S.index = 0
            if (S.round == 1) {
                S.round = 2
            } else {
                S.round = 1
                cyclesDone++
                if (maxCycles > 0 && cyclesDone >= maxCycles) { stopAll(true); return }
                S.cycle = cyclesDone + 1
            }
        }
        enterSlot()
    }

    private fun enterSlot() {
        val dur = (if (S.round == 1) d1 else d2) * 1000L
        endAt = SystemClock.elapsedRealtime() + dur
        S.remainingMs = dur
        lastSec = -1
        S.current?.let { launchApp(it) }
        notifyUpdate(); S.publish()
    }

    /** Membawa aplikasi ke depan tanpa menutup aplikasi sebelumnya (tetap di background). */
    private fun launchApp(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            val ctx: Context = AutoSwitchAccessibilityService.instance ?: this
            ctx.startActivity(intent)
        } catch (_: Exception) { }
    }

    private fun stopAll(finished: Boolean) {
        handler.removeCallbacks(tick)
        S.status = Status.IDLE
        S.remainingMs = 0
        S.finished = finished
        stopForeground(STOP_FOREGROUND_REMOVE)
        launchApp(packageName) // kembali ke dashboard
        S.publish()
        stopSelf()
    }

    // ---------- Notifikasi ----------
    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Auto App Switcher", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun goForeground() {
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)
    }

    private fun notifyUpdate() {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
    }

    private fun label(pkg: String?): String = try {
        if (pkg == null) "-" else packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager).toString()
    } catch (_: Exception) { pkg ?: "-" }

    private fun action(title: String, act: String): Notification.Action {
        val pi = PendingIntent.getService(
            this, act.hashCode(), Intent(this, SwitcherService::class.java).setAction(act),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), title, pi).build()
    }

    private fun buildNotification(): Notification {
        val paused = S.status == Status.PAUSED
        val text = if (S.apps.isEmpty()) "Menyiapkan..." else
            "Putaran ${S.round} • ${label(S.current)} • ${(S.remainingMs + 999) / 1000} dtk"
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (paused) "Auto App Switcher (dijeda)" else "Auto App Switcher berjalan")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
        b.addAction(if (paused) action("RESUME", ACTION_RESUME) else action("PAUSE", ACTION_PAUSE))
        b.addAction(action("STOP", ACTION_STOP))
        return b.build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }
}
