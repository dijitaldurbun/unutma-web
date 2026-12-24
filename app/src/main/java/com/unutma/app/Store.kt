package com.unutma.app

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}

object Store {
    val notes = MutableStateFlow<List<Note>>(emptyList())
    private lateinit var app: Context
    private lateinit var file: AtomicFile

    fun init(context: Context) {
        // Cihaz korumalı alan: gece yeniden başlayan telefonda kilit açılmadan da alarm çalabilsin.
        app = context.createDeviceProtectedStorageContext()
        val f = File(app.filesDir, "notlar.json")
        file = AtomicFile(f)
        notes.value = try {
            Notes.decode(file.readFully().decodeToString())
        } catch (e: java.io.FileNotFoundException) {
            emptyList()
        } catch (e: Exception) {
            f.copyTo(File(app.filesDir, "notlar-okunamadi-${System.currentTimeMillis()}.json"), true)
            emptyList()
        }
    }

    @Synchronized
    fun update(change: (List<Note>) -> List<Note>) {
        val next = Notes.prune(change(notes.value), LocalDateTime.now())
        val out = file.startWrite()
        try {
            out.write(Notes.encode(next).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        notes.value = next
        schedule()
    }

    /** Tek alarm yeter: her zaman en yakın hatırlatmaya kurulur. */
    fun schedule() {
        val am = app.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(
            app, 0, Intent(app, AlarmReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = notes.value.mapNotNull { it.nextTrigger() }.minOrNull()
        if (next == null) {
            am.cancel(fire)
            return
        }
        val show = PendingIntent.getActivity(
            app, 1, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), fire)
    }

    /** Vakti gelenleri çalmış sayar ve numaralarını döndürür. */
    @Synchronized
    fun takeDue(): List<Long> {
        val now = LocalDateTime.now()
        val due = notes.value.filter { n -> n.nextTrigger()?.let { it <= now } == true }.sortedBy { it.shownAt }.map { it.id }
        if (due.isEmpty()) schedule() else update { l -> l.map { if (it.id in due) it.fired(now) else it } }
        return due
    }
}
