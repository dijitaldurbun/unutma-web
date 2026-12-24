package com.unutma.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

private fun defaultTime(day: String?): LocalDateTime {
    val hour = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(1)
    val d = day?.let(LocalDate::parse) ?: return hour
    return if (d > LocalDate.now()) d.atTime(9, 0) else hour
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(id: Long, day: String?, close: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val old = remember { Store.notes.value.find { it.id == id } }
    var title by rememberSaveable { mutableStateOf(old?.title ?: "") }
    var body by rememberSaveable { mutableStateOf(old?.body ?: "") }
    var remind by rememberSaveable { mutableStateOf(old == null || old.at != null) }
    var atText by rememberSaveable { mutableStateOf((old?.shownAt ?: defaultTime(day)).toString()) }
    var repeat by rememberSaveable { mutableStateOf(old?.repeat ?: Repeat.NONE) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val at = LocalDateTime.parse(atText)
    val now = LocalDateTime.now()

    val timeChanged = old == null || (old.at != null) != remind || (remind && (at != old.shownAt || repeat != old.repeat))
    val past = remind && timeChanged && old?.done != true && at <= now
    val dirty = title != (old?.title ?: "") || body != (old?.body ?: "") || (old != null && timeChanged)
    val leave = { if (dirty) dialog = "leave" else close() }
    BackHandler { leave() }

    fun save() {
        Store.update { l ->
            val base = l.find { it.id == id } ?: Note(Notes.newId(l), "")
            var n = base.copy(title = title.trim(), body = body.trim())
            if (timeChanged) n = n.copy(
                start = at.takeIf { remind }, at = at.takeIf { remind }, repeat = if (remind) repeat else Repeat.NONE,
                snooze = null, lastFired = null,
            )
            if (old == null) l + n else l.map { if (it.id == id) n else it }
        }
        if (timeChanged) Ringer.remove(context, id)
        close()
    }

    Column(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Ink) }
            Text(if (old == null) "Yeni not" else "Notu düzenle", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (old != null) IconButton({ dialog = "delete" }) { Icon(Icons.Default.Delete, "Sil", tint = Late) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            val requester = remember { FocusRequester() }
            LaunchedEffect(Unit) { if (old == null && title.isEmpty()) requester.requestFocus() }
            val shape = RoundedCornerShape(14.dp)
            val caps = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(
                title, { title = it.replace("\n", " ") }, Modifier.fillMaxWidth().focusRequester(requester), label = { Text("Neyi unutma?") },
                shape = shape, keyboardOptions = caps, maxLines = 3,
                textStyle = LocalTextStyle.current.copy(fontFamily = Bricolage, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                body, { body = it }, Modifier.fillMaxWidth(), label = { Text("Ayrıntı (isteğe bağlı)") }, shape = shape, keyboardOptions = caps, minLines = 2,
                textStyle = LocalTextStyle.current.copy(fontFamily = Bricolage, fontSize = 16.sp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Hatırlat", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Switch(remind, { remind = it; focus.clearFocus() })
            }
            if (remind) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Picker("Tarih", at.toLocalDate().friendly(now.toLocalDate()), Modifier.weight(1.5f)) { focus.clearFocus(); dialog = "date" }
                    Picker("Saat", at.toLocalTime().hm(), Modifier.weight(1f)) { focus.clearFocus(); dialog = "time" }
                }
                if (past) Text("Bu saat geçti, ileri bir saat seç.", fontSize = 14.sp, color = Late, modifier = Modifier.padding(top = 8.dp))
                val minute = now.truncatedTo(ChronoUnit.MINUTES)
                val evening = now.toLocalDate().atTime(20, 0)
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Quick("1 saat sonra") { atText = minute.plusHours(1).toString() }
                    if (evening > now) Quick("Bu akşam 20:00") { atText = evening.toString() }
                    Quick("Yarın 09:00") { atText = now.toLocalDate().plusDays(1).atTime(LocalTime.of(9, 0)).toString() }
                }
                Text("Tekrar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in Repeat.entries) FilterChip(
                        repeat == r, { repeat = r }, { Text(r.label, fontSize = 14.sp) }, shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Blue, selectedLabelColor = Color.White),
                    )
                }
            }
        }
        Button(
            { save() }, Modifier.fillMaxWidth().padding(20.dp), enabled = title.isNotBlank() && !past,
            shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(18.dp),
        ) { Text("Kaydet", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }

    when (dialog) {
        "date" -> {
            val s = rememberDatePickerState(at.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
            DatePickerDialog(
                { dialog = "" },
                {
                    TextButton({
                        s.selectedDateMillis?.let { atText = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().atTime(at.toLocalTime()).toString() }
                        dialog = ""
                    }) { Text("Tamam") }
                },
                dismissButton = { TextButton({ dialog = "" }) { Text("Vazgeç") } },
            ) { DatePicker(s, showModeToggle = false) }
        }
        "time" -> {
            val s = rememberTimePickerState(at.hour, at.minute, true)
            AlertDialog(
                { dialog = "" },
                { TextButton({ atText = at.toLocalDate().atTime(s.hour, s.minute).toString(); dialog = "" }) { Text("Tamam") } },
                dismissButton = { TextButton({ dialog = "" }) { Text("Vazgeç") } },
                text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(s) } },
            )
        }
        "leave" -> Ask("Değişiklikler kaydedilmedi", "Çıkarsan yazdıkların kaybolur.", "Kaydetmeden çık", { dialog = "" }, close)
        "delete" -> Ask(
            "Not silinsin mi?", if (old?.repeat != Repeat.NONE) "Tekrarlarıyla birlikte silinir." else "Bu işlem geri alınamaz.", "Sil", { dialog = "" },
        ) {
            Store.update { l -> l.filter { it.id != id } }
            Ringer.remove(context, id)
            close()
        }
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, dismiss: () -> Unit, onYes: () -> Unit) = AlertDialog(
    dismiss, { TextButton(onYes) { Text(yes, color = Late, fontWeight = FontWeight.SemiBold) } },
    dismissButton = { TextButton(dismiss) { Text("Vazgeç") } },
    title = { Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold) }, text = { Text(text, fontSize = 16.sp) },
)

@Composable
private fun Picker(label: String, value: String, modifier: Modifier, onClick: () -> Unit) =
    Surface(onClick, modifier, shape = RoundedCornerShape(14.dp), color = Ground) {
        Column(Modifier.padding(14.dp)) {
            Text(label, fontSize = 13.sp, color = Muted)
            Text(value, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        }
    }

@Composable
private fun Quick(label: String, onClick: () -> Unit) =
    AssistChip(onClick, { Text(label, fontSize = 14.sp, color = Blue) }, shape = RoundedCornerShape(12.dp))
