package com.unutma.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val Blue = Color(0xFF1F55D6)
val DeepBlue = Color(0xFF1743AD)
val Ink = Color(0xFF10233F)
val Muted = Color(0xFF4B607F)
val Ground = Color(0xFFEAF0F7)
val Line = Color(0xFFCFDAE8)
val LateBg = Color(0xFFFDE7E1)
val Late = Color(0xFFA13217)

@OptIn(ExperimentalTextApi::class)
val Bricolage = FontFamily(
    listOf(400, 500, 600, 700).map {
        Font(R.font.bricolage, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

@Composable
fun UnutmaTheme(content: @Composable () -> Unit) {
    val t = Typography()
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue, onPrimary = Color.White, primaryContainer = Blue, onPrimaryContainer = Color.White,
            secondaryContainer = Blue, onSecondaryContainer = Color.White,
            tertiaryContainer = Ground, onTertiaryContainer = Blue,
            background = Ground, onBackground = Ink, surface = Color.White, onSurface = Ink,
            onSurfaceVariant = Muted, outline = Color(0xFF7488A5), outlineVariant = Line, error = Late,
            surfaceVariant = Ground, surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
            surfaceContainerHighest = Ground, surfaceContainerLow = Color.White,
        ),
        typography = Typography(
            t.displayLarge.copy(fontFamily = Bricolage), t.displayMedium.copy(fontFamily = Bricolage),
            t.displaySmall.copy(fontFamily = Bricolage), t.headlineLarge.copy(fontFamily = Bricolage),
            t.headlineMedium.copy(fontFamily = Bricolage), t.headlineSmall.copy(fontFamily = Bricolage),
            t.titleLarge.copy(fontFamily = Bricolage), t.titleMedium.copy(fontFamily = Bricolage),
            t.titleSmall.copy(fontFamily = Bricolage), t.bodyLarge.copy(fontFamily = Bricolage),
            t.bodyMedium.copy(fontFamily = Bricolage), t.bodySmall.copy(fontFamily = Bricolage),
            t.labelLarge.copy(fontFamily = Bricolage), t.labelMedium.copy(fontFamily = Bricolage),
            t.labelSmall.copy(fontFamily = Bricolage),
        ),
        content = content,
    )
}

val Tr: Locale = Locale.forLanguageTag("tr-TR")
private fun fmt(p: String) = DateTimeFormatter.ofPattern(p, Tr)
private val HM = fmt("HH:mm")
private val LONG = fmt("d MMMM EEEE")
private val SHORT = fmt("d MMM")
private val DOW = fmt("EEE")

fun LocalTime.hm(): String = format(HM)
fun LocalDate.long(): String = format(LONG)
fun LocalDate.short(): String = format(SHORT)
fun LocalDate.dow(): String = format(DOW)

/** "Bugün", "Yarın", "Dün" ya da "28 Aralık Pazartesi". */
fun LocalDate.friendly(today: LocalDate): String = when (this) {
    today -> "Bugün"
    today.plusDays(1) -> "Yarın"
    today.minusDays(1) -> "Dün"
    else -> long()
}

fun LocalDateTime.friendly(now: LocalDateTime) = "${toLocalDate().friendly(now.toLocalDate())} ${toLocalTime().hm()}"

/** Telefon başka dilde olsa da tarih seçiciler Türkçe gelsin. */
fun Context.turkish(): Context {
    Locale.setDefault(Tr)
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Tr) })
}
