package com.unutma.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private const val WEEKS = 2000
private fun LocalDate.monday() = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Ekrandaki bir satır. [projected]: tekrarlı notun ilerideki, henüz işaretlenemeyen günü. */
data class Entry(val note: Note, val at: LocalDateTime?, val projected: Boolean = false)

fun entriesOn(notes: List<Note>, day: LocalDate): List<Entry> = notes.mapNotNull { n ->
    val shown = n.shownAt
    when {
        n.done -> if (shown?.toLocalDate() == day || (shown == null && n.doneAt?.toLocalDate() == day)) Entry(n, shown) else null
        shown?.toLocalDate() == day -> Entry(n, shown)
        else -> n.projectedOn(day)?.let { Entry(n, it, true) }
    }
}.sortedWith(compareBy({ it.at == null }, { it.at }, { it.note.id }))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(dayText: String?, onDay: (String?) -> Unit, onEdit: (Long) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val notes by Store.notes.collectAsState()
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var missing by remember { mutableStateOf(missingSetup(context)) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); now = LocalDateTime.now() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = LocalDateTime.now(); missing = missingSetup(context) }

    val today = now.toLocalDate()
    val day = dayText?.let(LocalDate::parse) ?: today
    val pick = { d: LocalDate -> onDay(if (d == today) null else d.toString()) }

    Box(Modifier.fillMaxSize().background(Ground)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Unutma", fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = Blue)
                    Text(day.long(), fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                }
                if (day != today) TextButton({ onDay(null) }) { Text("Bugün", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                IconButton(onSettings) { Icon(Icons.Default.Settings, "Ayarlar", tint = Muted) }
            }
            WeekStrip(notes, today, day, pick)
            LazyColumn(
                Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(Color.White),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 130.dp),
            ) {
                if (missing.isNotEmpty()) item("setup") { SetupCard(missing.size, onSettings) }
                val list = entriesOn(notes, day)
                val timed = list.filter { it.at != null }
                if (day == today) {
                    val late = notes.filter { !it.done && it.shownAt?.toLocalDate()?.isBefore(today) == true }.sortedBy { it.shownAt }
                    items(late, { "l${it.id}" }) { Row(Entry(it, it.shownAt), now, true, onEdit) }
                    rows(timed.filter { it.at!! <= now }, now, onEdit)
                    if (timed.isNotEmpty() || late.isNotEmpty()) item("now") { NowLine(now) }
                    rows(timed.filter { it.at!! > now }, now, onEdit)
                    val undated = notes.filter { !it.done && it.at == null } + list.filter { it.at == null }.map { it.note }
                    if (undated.isNotEmpty()) item("hu") { Heading("Hatırlatmasız") }
                    items(undated, { "u${it.id}" }) { Row(Entry(it, null), now, false, onEdit) }
                    val soon = notes.filter { !it.done && it.shownAt?.toLocalDate()?.isAfter(today) == true }.sortedBy { it.shownAt }
                    if (soon.isNotEmpty()) item("hs") { Heading("Yaklaşan") }
                    items(soon, { "s${it.id}" }) { Row(Entry(it, it.shownAt), now, true, onEdit) }
                    if (late.isEmpty() && list.isEmpty() && undated.isEmpty() && soon.isEmpty())
                        item("empty") { Empty("Henüz not yok", "Aklında tutmak istemediğin ilk şeyi ekle, vakti gelince haber vereyim.") }
                } else {
                    rows(list, now, onEdit)
                    if (list.isEmpty()) item("empty") { Empty("Bu gün boş", "Yeni not eklersen bu güne kurulur.") }
                }
            }
        }
        Button(
            { onEdit(0) }, shape = CircleShape, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 17.dp),
            elevation = ButtonDefaults.buttonElevation(4.dp),
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
        ) { Text("Yeni not", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

private fun LazyListScope.rows(list: List<Entry>, now: LocalDateTime, onEdit: (Long) -> Unit) =
    items(list, { "${if (it.projected) "p" else "d"}${it.note.id}" }) { Row(it, now, false, onEdit) }

@Composable
private fun WeekStrip(notes: List<Note>, today: LocalDate, day: LocalDate, pick: (LocalDate) -> Unit) {
    val base = remember { today.monday() }
    fun page(d: LocalDate) = WEEKS / 2 + ChronoUnit.WEEKS.between(base, d.monday()).toInt()
    val state = rememberPagerState(page(day)) { WEEKS }
    LaunchedEffect(day) { if (state.currentPage != page(day)) state.animateScrollToPage(page(day)) }
    HorizontalPager(state, contentPadding = PaddingValues(horizontal = 12.dp), pageSpacing = 12.dp) { p ->
        val monday = base.plusWeeks((p - WEEKS / 2).toLong())
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0L..6L) {
                val d = monday.plusDays(i)
                val on = d == day
                val has = remember(notes, d) { entriesOn(notes, d).any { !it.note.done } }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Blue else Color.Transparent)
                        .clickable(role = Role.Tab) { pick(d) }
                        .semantics(mergeDescendants = true) { selected = on; contentDescription = d.long() + if (has) ", not var" else "" }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.dow(), fontSize = 13.sp, maxLines = 1, color = if (on) Color.White else Muted)
                    Text(
                        "${d.dayOfMonth}", fontSize = 19.sp, maxLines = 1,
                        fontWeight = if (d == today) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (on) Color.White else if (d == today) Blue else Ink,
                    )
                    Box(Modifier.padding(top = 3.dp).size(5.dp).background(if (!has) Color.Transparent else if (on) Color.White else Blue, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun NowLine(now: LocalDateTime) =
    Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Şimdi ${now.toLocalTime().hm()}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Blue)
        Box(Modifier.padding(start = 8.dp).weight(1f).height(2.dp).background(Blue))
    }

@Composable
private fun Heading(text: String) =
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Muted, modifier = Modifier.padding(top = 14.dp, bottom = 10.dp))

@Composable
private fun Empty(title: String, text: String) = Column(Modifier.padding(horizontal = 6.dp, vertical = 30.dp)) {
    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
    Text(text, fontSize = 16.sp, lineHeight = 23.sp, color = Muted, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun SetupCard(count: Int, onClick: () -> Unit) = Surface(
    onClick, shape = RoundedCornerShape(16.dp), color = Blue, modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
) {
    Column(Modifier.padding(16.dp)) {
        Text("Uyarılar için $count ayar eksik", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text("Tamamlanmazsa ekranı kaplayan uyarı çıkmayabilir. Dokunup aç.", fontSize = 14.sp, lineHeight = 20.sp, color = Color.White)
    }
}

@Composable
private fun Row(e: Entry, now: LocalDateTime, showDate: Boolean, onEdit: (Long) -> Unit) {
    val n = e.note
    val today = now.toLocalDate()
    val late = !n.done && e.at != null && e.at < now
    val gutter = when {
        e.at == null -> ""
        !showDate -> e.at.toLocalTime().hm()
        e.at.toLocalDate() == today.minusDays(1) -> "Dün"
        e.at.toLocalDate() == today.plusDays(1) -> "Yarın"
        else -> e.at.toLocalDate().short()
    }
    val meta = listOfNotNull(
        if (n.done) "Tamamlandı" else if (late) "Gecikti" else null,
        if (showDate) e.at?.toLocalTime()?.hm() else null,
        if (n.snooze != null && !e.projected) "Ertelendi" else null,
        if (n.repeat != Repeat.NONE) n.repeat.label else null,
    ).joinToString(", ")
    Row(Modifier.padding(bottom = 12.dp)) {
        if (e.at != null) Text(
            gutter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink, lineHeight = 19.sp,
            modifier = Modifier.width(58.dp).padding(top = 14.dp, end = 6.dp),
        )
        Surface(
            { onEdit(n.id) }, Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
            color = if (n.done) Color.White else if (late) LateBg else Ground,
            border = if (n.done) BorderStroke(1.5.dp, Line) else null,
        ) {
            Row(Modifier.heightIn(min = 68.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    Text(
                        n.title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        color = if (n.done) Muted else Ink, textDecoration = if (n.done) TextDecoration.LineThrough else null,
                    )
                    if (n.body.isNotBlank() && !n.done)
                        Text(n.body, fontSize = 14.sp, lineHeight = 19.sp, color = Muted, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                    if (meta.isNotEmpty())
                        Text(meta, fontSize = 14.sp, color = if (late) Late else Muted, modifier = Modifier.padding(top = 3.dp))
                }
                if (!e.projected) CheckCircle(n)
            }
        }
    }
}

@Composable
private fun CheckCircle(n: Note) {
    val context = LocalContext.current
    Box(
        Modifier.size(52.dp).clip(CircleShape).toggleable(n.done, role = Role.Checkbox) {
            if (it) Ringer.done(context, n.id) else Store.update { l -> Notes.undo(l, n.id, LocalDateTime.now()) }
        }.semantics { contentDescription = "${n.title} tamamlandı" },
        contentAlignment = Alignment.Center,
    ) {
        Surface(Modifier.size(25.dp), CircleShape, if (n.done) Blue else Color.Transparent, border = BorderStroke(2.dp, if (n.done) Blue else Ink)) {
            if (n.done) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.padding(3.dp))
        }
    }
}
