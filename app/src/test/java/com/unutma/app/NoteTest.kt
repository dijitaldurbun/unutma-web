package com.unutma.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class NoteTest {
    private fun t(s: String) = LocalDateTime.parse(s)
    private fun note(at: String, r: Repeat = Repeat.NONE) = Note(1, "x", start = t(at), at = t(at), repeat = r)

    @Test fun oneShotFiresOnce() {
        val n = note("2026-12-24T14:30")
        assertEquals(t("2026-12-24T14:30"), n.nextTrigger())
        assertNull(n.fired(t("2026-12-24T14:30:01")).nextTrigger())
    }

    @Test fun snoozeRingsAgainOnce() {
        val f = note("2026-12-24T14:30").fired(t("2026-12-24T14:30:01"))
        val s = Notes.snooze(listOf(f), 1, t("2026-12-24T14:40")).first()
        assertEquals(t("2026-12-24T14:40"), s.nextTrigger())
        assertNull(s.fired(t("2026-12-24T14:40:01")).nextTrigger())
    }

    @Test fun unansweredDailyStillRingsTomorrow() {
        val f = note("2026-12-24T21:00", Repeat.DAILY).fired(t("2026-12-24T21:00:01"))
        assertEquals(t("2026-12-25T21:00"), f.nextTrigger())
        assertEquals(t("2026-12-24T21:00"), f.at)
    }

    @Test fun phoneOffForDaysRingsOnceThenContinues() {
        val f = note("2026-12-20T21:00", Repeat.DAILY).fired(t("2026-12-24T09:00"))
        assertEquals(t("2026-12-23T21:00"), f.at)
        assertEquals(t("2026-12-24T21:00"), f.nextTrigger())
    }

    @Test fun snoozeOfYesterdayKeepsTodaysOccurrence() {
        val n = note("2026-12-24T21:00", Repeat.DAILY).copy(snooze = t("2026-12-24T10:00"))
        assertEquals(t("2026-12-24T21:00"), n.fired(t("2026-12-24T10:00:01")).nextTrigger())
    }

    @Test fun monthEndDoesNotDrift() {
        val n = note("2027-01-31T10:00", Repeat.MONTHLY)
        assertEquals(t("2027-02-28T10:00"), n.nextOccurrence(t("2027-01-31T10:00")))
        assertEquals(t("2027-03-31T10:00"), n.nextOccurrence(t("2027-02-28T10:00")))
    }

    @Test fun completeRepeatingAdvancesAndUndoRestores() {
        val now = t("2026-12-24T09:00")
        val l = Notes.complete(listOf(note("2026-12-24T21:00", Repeat.DAILY)), 1, now)
        assertEquals(2, l.size)
        assertEquals(t("2026-12-25T21:00"), l.first { it.id == 1L }.nextTrigger())
        val u = Notes.undo(l, l.first { it.done }.id, now)
        assertEquals(t("2026-12-24T21:00"), u.single().nextTrigger())
    }

    @Test fun undoPastDoesNotRing() {
        val l = Notes.complete(listOf(note("2026-12-24T08:00")), 1, t("2026-12-24T09:00"))
        assertNull(Notes.undo(l, 1, t("2026-12-24T09:05")).single().nextTrigger())
    }

    @Test fun projection() {
        val n = note("2026-12-26T11:00", Repeat.WEEKLY)
        assertEquals(t("2027-01-02T11:00"), n.projectedOn(LocalDate.parse("2027-01-02")))
        assertNull(n.projectedOn(LocalDate.parse("2027-01-03")))
        assertNull(n.projectedOn(LocalDate.parse("2026-12-26")))
    }

    @Test fun roundTrip() {
        val l = Notes.complete(listOf(note("2026-12-24T21:00", Repeat.DAILY).copy(body = "ğüşİ\n\"")), 1, t("2026-12-24T21:05"))
        assertEquals(l, Notes.decode(Notes.encode(l)))
    }
}
