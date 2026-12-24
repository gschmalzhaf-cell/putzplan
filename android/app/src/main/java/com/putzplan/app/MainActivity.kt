package com.putzplan.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putzplan.app.net.BildKonverter
import com.putzplan.app.notifications.ReminderScheduler
import com.putzplan.app.ui.PutzplanApp
import com.putzplan.app.ui.PutzplanViewModel
import com.putzplan.app.ui.theme.PutzplanTheme
import com.putzplan.app.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        @Volatile
        private var crashHandlerRegistriert = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        var letzterCrash by mutableStateOf<String?>(null)
        val appContext = applicationContext

        if (!crashHandlerRegistriert) {
            synchronized(Companion) {
                if (!crashHandlerRegistriert) {
                    val vorheriger = Thread.getDefaultUncaughtExceptionHandler()
                    Thread.setDefaultUncaughtExceptionHandler { t, e ->
                        // Synchrones commit(), damit der Absturzbericht vor Prozessende sicher geschrieben wird
                        appContext.getSharedPreferences("putzplan", MODE_PRIVATE)
                            .edit()
                            .putString("letzter_crash", e.stackTraceToString().take(4000))
                            .commit()
                        vorheriger?.uncaughtException(t, e)
                    }
                    crashHandlerRegistriert = true
                }
            }
        }

        val prefs = appContext.getSharedPreferences("putzplan", MODE_PRIVATE)
        val gespeicherter = prefs.getString("letzter_crash", null)
        if (gespeicherter != null) {
            prefs.edit().remove("letzter_crash").apply()
            letzterCrash = gespeicherter
        }

        ReminderScheduler.ensureChannel(appContext)
        lifecycleScope.launch(Dispatchers.IO) {
            BildKonverter.bereinigeKameraCache(appContext)
        }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: PutzplanViewModel = viewModel()
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val systemDunkel = isSystemInDarkTheme()
            val istDunkel = when (themeMode) {
                ThemeMode.SYSTEM -> systemDunkel
                ThemeMode.HELL -> false
                ThemeMode.DUNKEL -> true
            }

            LaunchedEffect(istDunkel) {
                val barStyle = if (istDunkel) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            PutzplanTheme(themeMode = themeMode, dunkel = istDunkel) {
                PutzplanApp(vm)
                letzterCrash?.let { crash ->
                    AlertDialog(
                        onDismissRequest = { letzterCrash = null },
                        title = { Text("Letzter Absturz") },
                        text = { Text(crash, style = MaterialTheme.typography.bodySmall) },
                        confirmButton = {
                            TextButton(onClick = { letzterCrash = null }) { Text("OK") }
                        }
                    )
                }
            }
        }
    }
}
