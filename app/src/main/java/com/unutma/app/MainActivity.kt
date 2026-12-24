package com.unutma.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.turkish())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        setContent {
            UnutmaTheme {
                // null: liste, 0: yeni not, diğer: düzenlenen not
                var editing by rememberSaveable { mutableStateOf<Long?>(null) }
                var day by rememberSaveable { mutableStateOf<String?>(null) }
                var settings by rememberSaveable { mutableStateOf(false) }
                BackHandler(editing == null && settings) { settings = false }
                BackHandler(editing == null && !settings && day != null) { day = null }
                val id = editing
                when {
                    id != null -> EditorScreen(id, day) { editing = null }
                    settings -> SettingsScreen { settings = false }
                    else -> DayScreen(day, { day = it }, { editing = it }, { settings = true })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Store.schedule()
    }
}
