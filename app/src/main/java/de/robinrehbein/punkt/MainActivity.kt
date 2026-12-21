package de.robinrehbein.punkt

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.robinrehbein.punkt.notify.DailyReminder
import de.robinrehbein.punkt.ui.screens.TimingGameScreen
import de.robinrehbein.punkt.ui.theme.PunktTheme

internal fun extractReminderKind(raw: String?, restored: Boolean): String? =
    if (restored) null else raw?.trim()?.takeIf { it.isNotEmpty() }

class MainActivity : ComponentActivity() {
    private var openedFromReminder by mutableStateOf<String?>(null)
    private var reminderLaunchSeq by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Über eine Erinnerung geöffnet? Nur für die Messung, ob die
        // Erinnerung jemanden zurückholt. Nach einer Drehung o. Ä. nicht
        // noch einmal zählen.
        extractReminderKind(
            raw = intent?.getStringExtra(DailyReminder.EXTRA_FROM_REMINDER),
            restored = savedInstanceState != null
        )?.let { kind ->
            openedFromReminder = kind
            reminderLaunchSeq++
        }
        setContent {
            PunktTheme {
                // Hyper-Casual: kein Menü, die App startet direkt im Spiel.
                TimingGameScreen(
                    modifier = Modifier.fillMaxSize(),
                    openedFromReminder = openedFromReminder,
                    reminderLaunchSeq = reminderLaunchSeq
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractReminderKind(
            raw = intent.getStringExtra(DailyReminder.EXTRA_FROM_REMINDER),
            restored = false
        )?.let { kind ->
            openedFromReminder = kind
            reminderLaunchSeq++
        }
    }
}
