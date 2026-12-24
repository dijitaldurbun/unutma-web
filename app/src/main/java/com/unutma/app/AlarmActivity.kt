package com.unutma.app

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime

class AlarmActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.turkish())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 27) window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val queue by Ringer.queue.collectAsState()
            val notes by Store.notes.collectAsState()
            val note = notes.find { it.id == queue.firstOrNull() }
            BackHandler { } // Yanlışlıkla geri tuşuyla kapanmasın.
            LaunchedEffect(note == null) { if (note == null) finishAndRemoveTask() }
            UnutmaTheme {
                if (note != null) AlarmScreen(
                    note, queue.size - 1,
                    onSnooze = { Ringer.snooze(this, note.id, it) },
                    onDone = { Ringer.done(this, note.id) },
                )
            }
        }
    }

    /** Ses tuşları yalnızca susturur, uyarı ekranda kalır. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            RingService.running?.silence()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
fun AlarmScreen(note: Note, more: Int, onSnooze: (LocalDateTime) -> Unit, onDone: () -> Unit) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = LocalDateTime.now() } }
    Column(
        Modifier.fillMaxSize().background(Blue).safeDrawingPadding().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Unutma", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(24.dp))
            Column(
                Modifier.size(250.dp).background(Color.White, CircleShape),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(now.toLocalTime().hm(), fontSize = 74.sp, lineHeight = 78.sp, letterSpacing = (-3).sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(now.toLocalDate().long(), fontSize = 16.sp, color = Muted)
            }
            Spacer(Modifier.height(40.dp))
            Text(note.title, fontSize = 36.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
            if (note.body.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(note.body, fontSize = 18.sp, lineHeight = 26.sp, color = Color.White, textAlign = TextAlign.Center)
            }
            if (more > 0) {
                Spacer(Modifier.height(20.dp))
                Text("Sırada $more not daha var", fontSize = 15.sp, color = Color.White)
            }
        }
        Text("Ertele", fontSize = 15.sp, color = Color.White, modifier = Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(DeepBlue)
            Choice("10 dk", m) { onSnooze(LocalDateTime.now().plusMinutes(10)) }
            Choice("1 saat", m) { onSnooze(LocalDateTime.now().plusHours(1)) }
            Choice("Yarın", m) { onSnooze(LocalDateTime.now().plusDays(1)) }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
                .clickable(role = Role.Button, onClick = onDone).padding(20.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Tamamlandı", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Blue) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Choice(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 17.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}
