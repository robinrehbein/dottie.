@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package de.robinrehbein.punkt.ui.platform

import de.robinrehbein.punkt.game.ChipSynth
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundEvent
import de.robinrehbein.punkt.game.SoundSetId
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.setActive
import platform.Foundation.NSData
import platform.Foundation.create

/**
 * [GameSounds] ueber AVAudioPlayer.
 *
 * Die Samples kommen aus `:core` — [SoundBank] beschreibt jeden Ton,
 * [ChipSynth] rechnet ihn aus und verpackt ihn als WAV. Hier wird nur
 * abgespielt.
 *
 * Die Ton-Sets werden bei Bedarf je Set erzeugt: So bleibt der Start
 * schlank, und nach dem ersten Aufruf kommt die Hoerprobe in der Auswahl
 * sofort. Die Tonhoehen-Varianten (Treffer-Pentatonik,
 * Perfekt-Serie) stehen als eigene Puffer da — Android pitcht beim
 * Abspielen (SoundPool-Rate), AVAudioPlayer kann das nicht.
 */
class IosSounds(
    initialMuted: Boolean = false,
    initialSet: SoundSetId = SoundSetId.KLASSIK
) : GameSounds {

    override var muted: Boolean = initialMuted
        set(value) {
            if (field == value) return
            field = value
            if (value) {
                pause()
            } else if (!released) {
                activateAudioSession()
                playersFor(soundSet)
            }
        }
    override var soundSet: SoundSetId = initialSet
        set(value) {
            if (field == value) return
            field = value
            if (!muted && !released) playersFor(value)
        }

    /** Ton-Set -> Name -> Spieler; je Set erst beim ersten Bedarf synthetisiert. */
    private val players = mutableMapOf<SoundSetId, Map<String, AVAudioPlayer>>()

    /** Einzelne Fanfare je Set fuer die Hoerprobe, ohne alle 16 Sounds zu bauen. */
    private val previewPlayers = mutableMapOf<SoundSetId, AVAudioPlayer>()
    private var activePreview: AVAudioPlayer? = null

    private var released = false

    init {
        // Ambient: Das Spiel unterbricht keine laufende Musik.
        if (!muted) {
            activateAudioSession()
        } else {
            AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, null)
        }
    }

    override fun start() = play("start")

    override fun hit(score: Int) = play("hit${((score % 5) + 5) % 5}")

    override fun perfect(streak: Int) = play("perfect${streak.coerceIn(1, 5)}")

    override fun chain() = play("chain")
    override fun unlock() = play("unlock")
    override fun death() = play("death")
    override fun thud() = play("thud")
    override fun newRecord() = play("record")

    override fun preview(set: SoundSetId) {
        if (muted || released) return
        val spieler = previewPlayerFor(set) ?: return
        activePreview?.let { prev ->
            if (prev !== spieler) prev.stop()
        }
        activePreview = spieler
        spieler.currentTime = 0.0
        spieler.play()
    }

    override fun pause() {
        activePreview = null
        players.values.forEach { entries -> entries.values.forEach { it.stop() } }
        previewPlayers.values.forEach { it.stop() }
    }

    override fun resume() {
        if (released || muted) return
        activateAudioSession()
        players[soundSet]?.values?.forEach { it.prepareToPlay() }
    }

    private fun activateAudioSession() {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryAmbient, null)
        session.setActive(true, null)
    }

    override fun release() {
        released = true
        activePreview = null
        players.values.forEach { entries -> entries.values.forEach { it.stop() } }
        players.clear()
        previewPlayers.values.forEach { it.stop() }
        previewPlayers.clear()
    }

    private fun previewPlayerFor(set: SoundSetId): AVAudioPlayer? {
        players[set]?.get("unlock")?.let { return it }
        previewPlayers[set]?.let { return it }
        val built = createPlayer(ChipSynth.render(SoundBank.voice(set, SoundEvent.UNLOCK))) ?: return null
        built.prepareToPlay()
        previewPlayers[set] = built
        return built
    }

    private fun playersFor(set: SoundSetId): Map<String, AVAudioPlayer> =
        players.getOrPut(set) {
            buildMap {
                SoundBank.EVENTS.forEach { event ->
                    if (event != SoundEvent.HIT && event != SoundEvent.PERFECT) {
                        val name = event.name.lowercase()
                        val player = if (event == SoundEvent.UNLOCK) {
                            previewPlayers.remove(set)
                                ?: createPlayer(ChipSynth.render(SoundBank.voice(set, event)))
                        } else {
                            createPlayer(ChipSynth.render(SoundBank.voice(set, event)))
                        }
                        player?.let { put(name, it) }
                    }
                }
                // Treffer-Blip: fuenf Pentatonik-Stufen (score % 5).
                for (step in 0 until 5) {
                    val samples = ChipSynth.render(
                        SoundBank.voice(set, SoundEvent.HIT), ChipSynth.hitRate(step)
                    )
                    createPlayer(samples)?.let { put("hit$step", it) }
                }
                // Muenz-Sound: fuenf Serien-Stufen (Deckel bei 5).
                for (streak in 1..5) {
                    val samples = ChipSynth.render(
                        SoundBank.voice(set, SoundEvent.PERFECT), ChipSynth.perfectRate(streak)
                    )
                    createPlayer(samples)?.let { put("perfect$streak", it) }
                }
            }.also { built ->
                built.values.forEach { it.prepareToPlay() }
            }
        }

    private fun play(name: String) {
        if (muted || released) return
        val spieler = playersFor(soundSet)[name] ?: return
        // Zuruecksetzen statt neu bauen: Ein zweiter Treffer waehrend des
        // ersten soll den Klang neu ansetzen, nicht verschlucken.
        spieler.currentTime = 0.0
        spieler.play()
    }

    private fun createPlayer(samples: FloatArray): AVAudioPlayer? {
        val wav = ChipSynth.toWav(samples)
        if (wav.isEmpty()) return null
        val daten = wav.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = wav.size.toULong())
        }
        return AVAudioPlayer(data = daten, error = null)
    }
}
