package com.unutma.app

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.LocalDate
import java.time.LocalDateTime

enum class Setup(val title: String, val why: String) {
    NOTIFY("Bildirimler", "Uyarının çıkabilmesi için şart."),
    FULLSCREEN("Tam ekran bildirim", "Kilitli ekranda uyarının ekranı kaplaması için."),
    OVERLAY("Diğer uygulamaların üzerinde göster", "Telefonu kullanırken de uyarının ekranı kaplaması için."),
    BATTERY("Pil kısıtlaması olmasın", "Telefon uygulamayı uyutup uyarıyı geciktirmesin."),
    VOLUME("Alarm sesi açık olsun", "Alarm sesi sıfırda; uyarı şu an yalnızca titrer."),
}

fun Setup.ok(c: Context): Boolean = when (this) {
    Setup.NOTIFY -> c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    Setup.FULLSCREEN -> Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    Setup.OVERLAY -> Settings.canDrawOverlays(c)
    Setup.BATTERY -> c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    Setup.VOLUME -> c.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) > 0
}

fun missingSetup(c: Context) = Setup.entries.filterNot { it.ok(c) }

private fun Context.open(vararg intents: Intent) {
    for (i in intents) try {
        startActivity(i)
        return
    } catch (_: ActivityNotFoundException) {
    }
}

@Composable
fun SettingsScreen(close: () -> Unit) {
    val context = LocalContext.current
    val pkg = Uri.parse("package:${context.packageName}")
    val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
    var missing by remember { mutableStateOf(missingSetup(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { missing = missingSetup(context) }
    var restore by remember { mutableStateOf<List<Note>?>(null) }
    val toast = { s: String -> Toast.makeText(context, s, Toast.LENGTH_LONG).show() }

    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        missing = missingSetup(context)
        if (!granted) context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName), appInfo)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) toast(
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Notes.encode(Store.notes.value).encodeToByteArray()) }
            }.fold({ "Yedek kaydedildi" }, { "Yedek kaydedilemedi, başka bir klasör dene" }),
        )
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            Notes.decode(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
        }.fold({ restore = it }, { toast("Bu dosya bir Unutma yedeği değil") })
    }

    fun fix(s: Setup) = when (s) {
        Setup.NOTIFY ->
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            else context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName), appInfo)
        Setup.FULLSCREEN -> context.open(Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", pkg), appInfo)
        Setup.OVERLAY -> context.open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg), appInfo)
        Setup.BATTERY -> @Suppress("BatteryLife") context.open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg), appInfo)
        Setup.VOLUME -> context.open(Intent(Settings.ACTION_SOUND_SETTINGS))
    }

    Column(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Ink) }
            Text("Ayarlar", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Title("Uyarı izinleri")
            for (s in Setup.entries) {
                val ok = s !in missing
                if (ok && s == Setup.VOLUME) continue
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(s.title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text(s.why, fontSize = 14.sp, lineHeight = 19.sp, color = Muted)
                    }
                    if (ok) Icon(Icons.Default.Check, "Tamam", tint = Blue, modifier = Modifier.padding(end = 14.dp))
                    else Button({ fix(s) }, shape = RoundedCornerShape(12.dp)) { Text("Aç") }
                }
            }
            Text(
                "Bir izin gri görünüyorsa: telefon ayarlarında Unutma'nın uygulama bilgisi sayfasını aç, sağ üstteki üç noktadan \"Kısıtlanmış ayarlara izin ver\"i seç.",
                fontSize = 14.sp, lineHeight = 20.sp, color = Muted, modifier = Modifier.padding(top = 6.dp),
            )
            Title("Dene")
            Text("10 saniye sonra bir uyarı çalar. Dokunduktan sonra ekranı kilitleyip bekle.", fontSize = 15.sp, lineHeight = 21.sp, color = Muted)
            Wide("10 saniye sonra uyar") {
                val t = LocalDateTime.now().plusSeconds(10)
                Store.update { it + Note(Notes.newId(it), "Deneme uyarısı", "Bunu gördüysen her şey yolunda.", start = t, at = t) }
                toast("Kuruldu, ekranı kilitleyebilirsin")
            }
            Title("Yedek")
            Text("Notların yalnızca bu telefonda durur. Uygulamayı silmeden veya telefon değiştirmeden önce yedek al.", fontSize = 15.sp, lineHeight = 21.sp, color = Muted)
            Wide("Yedek al") { export.launch("unutma-yedek-${LocalDate.now()}.json") }
            Wide("Yedekten geri yükle") { import.launch(arrayOf("*/*")) }
        }
    }

    restore?.let { list ->
        Ask(
            "Yedek yüklensin mi?", "Bu telefondaki ${Store.notes.value.size} notun yerine yedekteki ${list.size} not gelecek.", "Yükle", { restore = null },
        ) {
            val now = LocalDateTime.now()
            // Yedekten sonra vakti geçmiş notlar topluca çalmasın, listede gecikmiş görünsün.
            Store.update { _ -> list.map { n -> if (n.nextTrigger()?.let { it <= now } == true) n.fired(now) else n } }
            restore = null
            toast("${list.size} not yüklendi")
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))

@Composable
private fun Wide(text: String, onClick: () -> Unit) = OutlinedButton(
    onClick, Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(15.dp),
) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
