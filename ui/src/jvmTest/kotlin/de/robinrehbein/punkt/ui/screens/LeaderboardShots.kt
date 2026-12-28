package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.PublicLeaderboardClient
import de.robinrehbein.punkt.ui.platform.HttpResponse
import java.io.File
import java.util.Locale
import kotlin.test.Test
import org.jetbrains.skia.EncodedImageFormat

/** Die Rangliste vor und nach dem Mitmachen; ein Werkzeug, nur mit SHOTS_DIR. */
class LeaderboardShots {

    @Test
    fun render() {
        val dir = File(System.getenv("SHOTS_DIR") ?: return, "rangliste").apply { mkdirs() }
        val locale = Locale.getDefault()
        try {
            for (language in listOf("de", "fr", "en")) for (joined in listOf(false, true)) {
                Locale.setDefault(Locale.forLanguageTag(language))
                val store = GameStore(FakeKeyValueStore())
                store.leaderboardUid = "u1"
                store.leaderboardConsent = joined
                val client = PublicLeaderboardClient(store, "android", http = { _, _, _, _ -> HttpResponse(200, "[]") })
                val scene = ImageComposeScene(720, 1280, Density(2f)) {
                    LeaderboardOverlay(
                        client = client, epochDay = 0L, stats = store.stats(), selectedSkin = SkinId.KLASSIK,
                        selectedEpithet = null, playerName = if (joined) "PIXELFOX10" else "", joined = joined,
                        onJoin = {}, onLeave = {}, onSaveName = {}, playGamesConfigured = true,
                        onShowPlayGames = {}, onClose = {}
                    )
                }
                try {
                    var image = scene.render(0L)
                    for (i in 1..40) {
                        Thread.sleep(10)
                        image = scene.render(i * 16_000_000L)
                    }
                    File(dir, "$language-${if (joined) "dabei" else "frage"}.png")
                        .writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                } finally {
                    scene.close()
                }
            }
        } finally {
            Locale.setDefault(locale)
        }
    }
}
