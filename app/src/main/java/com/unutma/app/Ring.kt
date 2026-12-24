package com.unutma.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDateTime

const val ACTION_FIRE = "fire"
const val ACTION_DONE = "done"
const val ACTION_SNOOZE = "snooze"
const val ACTION_STOP = "stop"
const val ACTION_SILENCE = "silence"
private const val EXTRA_ID = "id"
private const val RING_ID = 1
private const val RING_CHANNEL = "uyari"
private const val MISSED_CHANNEL = "kacirilan"
private const val RING_MILLIS = 3 * 60_000L

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, 0)
        when (intent.action) {
            ACTION_FIRE -> ContextCompat.startForegroundService(context, Intent(context, RingService::class.java))
            ACTION_DONE -> Ringer.done(context, id)
            ACTION_SNOOZE -> Ringer.snooze(context, id, LocalDateTime.now().plusMinutes(10))
            ACTION_STOP -> RingService.running?.giveUp()
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Store.schedule()
}

object Ringer {
    /** Şu an ekranda çalan notlar; ilki gösterilir. */
    val queue = MutableStateFlow<List<Long>>(emptyList())

    fun done(context: Context, id: Long) {
        Store.update { Notes.complete(it, id, LocalDateTime.now()) }
        remove(context, id)
    }

    fun snooze(context: Context, id: Long, until: LocalDateTime) {
        Store.update { Notes.snooze(it, id, until) }
        remove(context, id)
    }

    fun remove(context: Context, id: Long) {
        context.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
        if (id !in queue.value) return
        queue.value -= id
        if (queue.value.isEmpty()) context.stopService(Intent(context, RingService::class.java))
        else RingService.running?.showCurrent()
    }
}

class RingService : Service() {
    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { giveUp() }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        running = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(RING_CHANNEL, "Tam ekran uyarı", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // Sesi ve titreşimi servis yönetir.
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(MISSED_CHANNEL, "Kaçırılan hatırlatmalar", NotificationManager.IMPORTANCE_DEFAULT),
        )
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "unutma:ring").apply { acquire(RING_MILLIS + 10_000) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SILENCE) {
            silence()
            return START_NOT_STICKY
        }
        val due = Store.takeDue()
        Ringer.queue.value = (Ringer.queue.value + due).distinct()
        showCurrent() // startForegroundService sonrası her durumda zorunlu.
        if (Ringer.queue.value.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (due.isNotEmpty()) {
            startNoise()
            handler.removeCallbacks(timeout)
            handler.postDelayed(timeout, RING_MILLIS)
            // Telefon açık ve kullanılırken sistem tam ekran bildirimi küçültür;
            // "üstte göster" izni varsa ekranı doğrudan kaplarız.
            if (Settings.canDrawOverlays(this)) runCatching { startActivity(alarmIntent()) }
        }
        return START_NOT_STICKY
    }

    private fun alarmIntent() = Intent(this, AlarmActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

    fun showCurrent() {
        val note = Store.notes.value.find { it.id == Ringer.queue.value.firstOrNull() }
        val open = PendingIntent.getActivity(this, 2, alarmIntent(), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(this, RING_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(getColor(R.color.blue))
            .setContentTitle(note?.title ?: "Unutma")
            .setContentText(note?.body?.ifBlank { null } ?: "Vakti geldi")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(open)
            .setDeleteIntent(action(ACTION_STOP, 0))
        if (note != null) b.setFullScreenIntent(open, true)
            .addAction(0, "Tamamlandı", action(ACTION_DONE, note.id))
            .addAction(0, "10 dk ertele", action(ACTION_SNOOZE, note.id))
        ServiceCompat.startForeground(this, RING_ID, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
    }

    private fun action(name: String, id: Long) = action(this, name, id)

    private fun startNoise() {
        silence()
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 300, 600, 900), 0), attrs)
        val mode = getSystemService(AudioManager::class.java).mode
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) return
        val own = Uri.parse("android.resource://$packageName/${R.raw.uyari}")
        // Kilit hiç açılmadıysa telefonun alarm sesi okunamayabilir; o zaman kendi sesimiz çalar.
        player = listOfNotNull(RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM), own)
            .firstNotNullOfOrNull { uri ->
                val p = MediaPlayer()
                try {
                    p.setAudioAttributes(attrs)
                    p.setDataSource(this, uri)
                    p.isLooping = true
                    p.prepare()
                    p.start()
                    p
                } catch (e: Exception) {
                    p.release()
                    null
                }
            }
    }

    fun silence() {
        player?.release()
        player = null
        getSystemService(Vibrator::class.java).cancel()
    }

    /** Kimse bakmadıysa sesi kes, geride kalıcı bildirimler bırak. Notlar listede "Gecikti" görünür. */
    fun giveUp() {
        val nm = getSystemService(NotificationManager::class.java)
        val open = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        for (id in Ringer.queue.value) {
            val n = Store.notes.value.find { it.id == id } ?: continue
            nm.notify(
                id.hashCode(),
                NotificationCompat.Builder(this, MISSED_CHANNEL).setSmallIcon(R.drawable.ic_stat)
                    .setColor(getColor(R.color.blue)).setContentTitle(n.title)
                    .setContentText(n.at?.let { "Kaçırıldı, ${it.toLocalTime().hm()}" }).setContentIntent(open).setAutoCancel(true)
                    .addAction(0, "Tamamlandı", action(ACTION_DONE, id)).build(),
            )
        }
        Ringer.queue.value = emptyList()
        stopSelf()
    }

    override fun onDestroy() {
        running = null
        handler.removeCallbacks(timeout)
        silence()
        wake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        var running: RingService? = null
            private set

        private fun action(c: Context, name: String, id: Long): PendingIntent = PendingIntent.getBroadcast(
            c, id.hashCode(), Intent(c, AlarmReceiver::class.java).setAction(name).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
