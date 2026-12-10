package com.example.sleeptimer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlin.math.roundToInt

class TimerService : Service() {
    companion object {
        const val ACTION_START = "start"
        const val ACTION_ADD = "add"
        const val ACTION_STOP = "stop"
        const val EXTRA_MS = "ms"
        private const val CHANNEL = "timer"
        private const val NOTIF_ID = 1
        private const val FADE_MS = 60_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private lateinit var audio: AudioManager
    private var wake: PowerManager.WakeLock? = null
    private var endAt = 0L
    private var lastShownSec = -1L
    private var origVol = -1
    private var finishing = false

    private val tickRunnable = object : Runnable {
        override fun run() { tick() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // Если прошлый запуск убили посреди убавления звука — вернуть громкость.
        if (prefs.savedVol >= 0) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, prefs.savedVol, 0)
            prefs.savedVol = -1
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Таймер сна", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(intent.getLongExtra(EXTRA_MS, 30 * 60_000L))
            ACTION_ADD -> if (TimerState.running && !finishing) {
                val add = prefs.stepMin * 60_000L
                endAt += add
                TimerState.totalMs += add
                restoreVolume()
                tick()
            }
            ACTION_STOP -> { stopTimer() }
            else -> if (!TimerState.running) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start(ms: Long) {
        if (TimerState.running) return
        finishing = false
        endAt = SystemClock.elapsedRealtime() + ms
        TimerState.totalMs = ms
        TimerState.remainingMs = ms
        TimerState.running = true
        lastShownSec = -1
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(ms),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SleepTimer:run").apply {
            acquire(13 * 60 * 60 * 1000L)
        }
        tick()
    }

    private fun tick() {
        handler.removeCallbacks(tickRunnable)
        if (!TimerState.running || finishing) return
        val rem = endAt - SystemClock.elapsedRealtime()
        if (rem <= 0) {
            TimerState.remainingMs = 0
            finishTimer()
            return
        }
        TimerState.remainingMs = rem
        val sec = (rem + 999) / 1000
        if (sec != lastShownSec) {
            lastShownSec = sec
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, buildNotification(rem))
        }
        if (prefs.fade && rem <= FADE_MS) fadeVolume(rem)
        handler.postDelayed(tickRunnable, 250)
    }

    private fun fadeVolume(rem: Long) {
        if (origVol < 0) {
            origVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            prefs.savedVol = origVol
        }
        val target = (origVol * rem / FADE_MS.toDouble()).roundToInt()
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) != target) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }

    private fun restoreVolume() {
        if (origVol >= 0) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, origVol, 0)
            origVol = -1
            prefs.savedVol = -1
        }
    }

    private fun finishTimer() {
        finishing = true
        // Пауза всех плееров: запрос аудиофокуса + кнопка «пауза».
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener { }
            .build()
        audio.requestAudioFocus(focus)
        stopKey()
        // Экран погас — ещё раз остановить плеер, если он успел запуститься.
        val off = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                stopKey()
                handler.postDelayed({ stopKey() }, 700)
            }
        }
        registerReceiver(off, IntentFilter(Intent.ACTION_SCREEN_OFF))
        screenOff = off
        handler.postDelayed({
            LockService.lock()
            handler.postDelayed({ stopKey() }, 2500)
            handler.postDelayed({
                restoreVolume()
                audio.abandonAudioFocusRequest(focus)
                stopTimer()
            }, 20_000)
        }, 1500)
    }

    private var screenOff: BroadcastReceiver? = null

    private fun unregisterScreenOff() {
        screenOff?.let { try { unregisterReceiver(it) } catch (_: Exception) { } }
        screenOff = null
    }

    private fun stopKey() {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_STOP))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_STOP))
    }

    private fun stopTimer() {
        handler.removeCallbacksAndMessages(null)
        unregisterScreenOff()
        restoreVolume()
        TimerState.running = false
        TimerState.remainingMs = 0
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterScreenOff()
        restoreVolume()
        TimerState.running = false
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private fun buildNotification(remMs: Long): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun act(a: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, TimerService::class.java).setAction(a),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val v = android.widget.RemoteViews(packageName, R.layout.notif_timer)
        v.setTextViewText(R.id.n_text, "Осталось " + formatTime(remMs))
        v.setTextViewText(R.id.n_add, "+${prefs.stepMin} мин")
        v.setOnClickPendingIntent(R.id.n_add, act(ACTION_ADD, 1))
        v.setOnClickPendingIntent(R.id.n_stop, act(ACTION_STOP, 2))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_moon)
            .setColor(0xFFE0A030.toInt())
            .setContentTitle("Таймер сна")
            .setContentText("Осталось " + formatTime(remMs))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(v)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
