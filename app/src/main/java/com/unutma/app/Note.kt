package com.unutma.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

enum class Repeat(val label: String, val unit: ChronoUnit?) {
    NONE("Tekrar yok", null),
    DAILY("Her gün", ChronoUnit.DAYS),
    WEEKLY("Her hafta", ChronoUnit.WEEKS),
    MONTHLY("Her ay", ChronoUnit.MONTHS),
    YEARLY("Her yıl", ChronoUnit.YEARS),
}

/**
 * Saatler duvar saati olarak tutulur; saat dilimi değişince alarm yeniden hesaplanır.
 * [start] tekrarın ilk tarihi (ayın 31'i gibi günler kaymasın diye), [at] sıradaki tekrar.
 */
data class Note(
    val id: Long,
    val title: String,
    val body: String = "",
    val start: LocalDateTime? = null,
    val at: LocalDateTime? = null,
    val repeat: Repeat = Repeat.NONE,
    val snooze: LocalDateTime? = null,
    val lastFired: LocalDateTime? = null,
    val doneAt: LocalDateTime? = null,
    /** Tekrarlı bir notun tamamlanmış kopyasıysa asıl notun numarası. */
    val parentId: Long? = null,
) {
    val done get() = doneAt != null
    val shownAt get() = snooze ?: at

    /** t'den sonraki ilk tekrar. */
    fun nextOccurrence(t: LocalDateTime): LocalDateTime? {
        val unit = repeat.unit ?: return null
        val s = start ?: return null
        if (s > t) return s
        var k = unit.between(s, t)
        while (s.plus(k, unit) <= t) k++
        return s.plus(k, unit)
    }

    /** Bir sonraki çalma anı; geçmişteyse kaçırılmıştır ve hemen çalmalıdır. */
    fun nextTrigger(): LocalDateTime? {
        if (done || at == null) return null
        val fired = lastFired
        val own = if (fired == null || fired < at) at else nextOccurrence(fired)
        return listOfNotNull(snooze, own).minOrNull()
    }

    fun fired(now: LocalDateTime): Note {
        var current = at ?: return this
        while (true) {
            val n = nextOccurrence(current) ?: break
            if (n > now) break
            current = n
        }
        // Yalnızca erteleme çaldıysa ve asıl vakit henüz gelmediyse o vakit korunur.
        val fired = if (at > now) lastFired else now
        return copy(at = current, lastFired = fired, snooze = snooze?.takeIf { it > now })
    }

    /** Bugünden sonraki günlerde görünen, henüz sırası gelmemiş tekrar. */
    fun projectedOn(day: LocalDate): LocalDateTime? {
        val a = at ?: return null
        if (done || repeat == Repeat.NONE || day <= a.toLocalDate()) return null
        return nextOccurrence(day.atStartOfDay().minusNanos(1))?.takeIf { it.toLocalDate() == day }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("body", body); put("repeat", repeat.name)
        start?.let { put("start", it.toString()) }
        at?.let { put("at", it.toString()) }
        snooze?.let { put("snooze", it.toString()) }
        lastFired?.let { put("lastFired", it.toString()) }
        doneAt?.let { put("doneAt", it.toString()) }
        parentId?.let { put("parentId", it) }
    }

    companion object {
        fun fromJson(o: JSONObject): Note {
            fun time(k: String) = if (o.has(k)) LocalDateTime.parse(o.getString(k)) else null
            return Note(
                o.getLong("id"), o.getString("title"), o.optString("body"), time("start"), time("at"),
                Repeat.valueOf(o.optString("repeat", "NONE")), time("snooze"), time("lastFired"), time("doneAt"),
                if (o.has("parentId")) o.getLong("parentId") else null,
            )
        }
    }
}

object Notes {
    fun encode(notes: List<Note>): String =
        JSONObject().put("app", "unutma").put("version", 1)
            .put("notes", JSONArray(notes.map { it.toJson() })).toString(1)

    fun decode(text: String): List<Note> {
        val o = JSONObject(text)
        require(o.optString("app") == "unutma") { "Unutma yedeği değil" }
        val a = o.getJSONArray("notes")
        return (0 until a.length()).map { Note.fromJson(a.getJSONObject(it)) }
    }

    fun newId(notes: List<Note>) = maxOf(System.currentTimeMillis(), (notes.maxOfOrNull { it.id } ?: 0) + 1)

    fun complete(notes: List<Note>, id: Long, now: LocalDateTime): List<Note> {
        val n = notes.find { it.id == id && !it.done } ?: return notes
        if (n.repeat == Repeat.NONE || n.at == null)
            return notes.map { if (it.id == id) n.copy(doneAt = now, snooze = null) else it }
        val record = n.copy(id = newId(notes), repeat = Repeat.NONE, snooze = null, doneAt = now, parentId = id)
        val next = n.copy(at = n.nextOccurrence(maxOf(now, n.at)), snooze = null, lastFired = null)
        return notes.map { if (it.id == id) next else it } + record
    }

    fun undo(notes: List<Note>, id: Long, now: LocalDateTime): List<Note> {
        val n = notes.find { it.id == id && it.done } ?: return notes
        // Vakti geçmiş bir notu geri almak onu yeniden çaldırmasın.
        val fired = if (n.at != null && n.at <= now) now else null
        val parent = notes.find { it.id == n.parentId }
        if (parent?.at != null && n.at != null && n.at < parent.at)
            return notes.filter { it.id != id }
                .map { if (it.id == parent.id) it.copy(at = n.at, lastFired = fired, snooze = null) else it }
        return notes.map { if (it.id == id) n.copy(doneAt = null, lastFired = fired, parentId = null) else it }
    }

    fun snooze(notes: List<Note>, id: Long, until: LocalDateTime) =
        notes.map { if (it.id == id && !it.done) it.copy(snooze = until) else it }

    /** Tekrarlı notların tamamlanma kayıtları sonsuza dek birikmesin. */
    fun prune(notes: List<Note>, now: LocalDateTime) =
        notes.filterNot { it.parentId != null && it.doneAt != null && it.doneAt < now.minusDays(60) }
}
