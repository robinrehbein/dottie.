package de.robinrehbein.punkt.share

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Die fertige Score-Karte aus der App herausreichen — mehr ist hier
 * nicht mehr.
 *
 * Bis v2.26 stand in dieser Datei die ganze Karte: 400 Zeilen
 * `android.graphics`, die Himmel, Wolken, Boden, Schrift, Punkt,
 * Medaille und Rahmen aufs Blatt malten. Das war der Grund, warum es die
 * Karte auf dem iPhone nicht gab — und ein zweiter Port hätte dieselbe
 * Karte ein zweites Mal beschrieben. Gezeichnet wird sie jetzt einmal in
 * `:ui` (`renderScoreCard`), auf beiden Plattformen.
 *
 * Was bleibt, kann wirklich nur Android: ein PNG im Cache, ein
 * FileProvider, der es freigibt, und `ACTION_SEND`.
 */
object ScoreCard {

    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "dottie-share-io").apply { isDaemon = true }
    }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val tempSeq = AtomicLong(0L)
    private val shareInFlight = AtomicBoolean(false)

    internal fun tryBeginShare(): Boolean = shareInFlight.compareAndSet(false, true)

    internal fun endShare() {
        shareInFlight.set(false)
    }

    internal enum class ShareLaunchMode { SKIP, ACTIVITY, NEW_TASK }

    internal fun resolveShareLaunchMode(hasActivity: Boolean, activityAlive: Boolean): ShareLaunchMode = when {
        !hasActivity -> ShareLaunchMode.NEW_TASK
        activityAlive -> ShareLaunchMode.ACTIVITY
        else -> ShareLaunchMode.SKIP
    }

    private fun Context.findShareActivity(): Activity? {
        var current: Context? = this
        var steps = 0
        while (current is ContextWrapper && current !is Activity && steps++ < MAX_CONTEXT_UNWRAP_DEPTH) {
            val next = current.baseContext
            if (next == null || next === current) return null
            current = next
        }
        return current as? Activity
    }

    private const val MAX_CONTEXT_UNWRAP_DEPTH = 32

    /**
     * Schreibt die Karte im Hintergrund als PNG in den Cache und öffnet
     * anschließend den Share-Dialog samt Vorschaubild (ab Android 10 via
     * [ClipData]).
     *
     * Der Dateiname ist bewusst konstant: Es soll immer nur eine geteilte
     * Karte im Cache liegen, nicht eine je Lauf.
     */
    internal fun writeAtomically(dir: File, filename: String, write: (File) -> Unit): File {
        dir.mkdirs()
        val tmp = File(dir, "$filename.${tempSeq.incrementAndGet()}.tmp")
        val target = File(dir, filename)
        try {
            write(tmp)
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
        if (!tmp.renameTo(target)) {
            try {
                tmp.copyTo(target, overwrite = true)
            } finally {
                runCatching { tmp.delete() }
            }
        }
        return target
    }

    fun share(context: Context, image: ImageBitmap, text: String, chooserTitle: String) {
        if (!tryBeginShare()) return
        val bitmap = try {
            image.asAndroidBitmap()
        } catch (_: Throwable) {
            endShare()
            return
        }
        val appContext = context.applicationContext
        val contextRef = WeakReference(context)
        try {
            ioExecutor.execute {
                val uri = try {
                    val dir = File(appContext.cacheDir, "share")
                    val file = writeAtomically(dir, "punkt-score.png") { tmp ->
                        tmp.outputStream().use { out ->
                            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                                "Score-Karte konnte nicht als PNG geschrieben werden"
                            }
                        }
                    }
                    FileProvider.getUriForFile(
                        appContext, "${appContext.packageName}.fileprovider", file
                    )
                } catch (_: Throwable) {
                    endShare()
                    return@execute
                }

                val posted = mainHandler.post {
                    try {
                        val ctx = contextRef.get() ?: return@post
                        val activity = ctx.findShareActivity()
                        val launchMode = resolveShareLaunchMode(
                            hasActivity = activity != null,
                            activityAlive = activity != null && !activity.isFinishing && !activity.isDestroyed
                        )
                        if (launchMode == ShareLaunchMode.SKIP) return@post
                        try {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_TEXT, text)
                                // Ab Android 10 zeigt das System-Sharesheet die
                                // Score-Karte als echtes Vorschaubild, wenn ClipData
                                // den URI trägt.
                                clipData = ClipData.newRawUri(null, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            val chooser = Intent.createChooser(send, chooserTitle).apply {
                                if (launchMode == ShareLaunchMode.NEW_TASK) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            (activity ?: ctx).startActivity(chooser)
                        } catch (_: Throwable) {
                            // Kein geeignetes Ziel oder Activity bereits beendet —
                            // still ignorieren statt abzustürzen.
                        }
                    } finally {
                        endShare()
                    }
                }
                if (!posted) endShare()
            }
        } catch (_: Throwable) {
            endShare()
        }
    }
}
