package de.robinrehbein.punkt.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Die Rechtecke einer Spur in Zeichenreihenfolge, zum Wiederverwenden:
 * [TrailFx.draw] leert und füllt sie, die Oberfläche malt sie nur noch aus.
 */
class TrailRects {
    var count: Int = 0
        private set
    var x: FloatArray = FloatArray(INITIAL)
        private set
    var y: FloatArray = FloatArray(INITIAL)
        private set
    var w: FloatArray = FloatArray(INITIAL)
        private set
    var h: FloatArray = FloatArray(INITIAL)
        private set
    var argb: LongArray = LongArray(INITIAL)
        private set
    var alpha: FloatArray = FloatArray(INITIAL)
        private set

    fun clear() {
        count = 0
    }

    fun add(x: Float, y: Float, w: Float, h: Float, argb: Long, alpha: Float) {
        if (count == this.x.size) grow()
        this.x[count] = x
        this.y[count] = y
        this.w[count] = w
        this.h[count] = h
        this.argb[count] = argb
        this.alpha[count] = alpha
        count++
    }

    private fun grow() {
        val size = x.size * 2
        x = x.copyOf(size)
        y = y.copyOf(size)
        w = w.copyOf(size)
        h = h.copyOf(size)
        argb = argb.copyOf(size)
        alpha = alpha.copyOf(size)
    }

    private companion object {
        const val INITIAL = 256
    }
}

/**
 * Die Spuren in Bewegung — eine Quelle für Telefon, iPhone, Uhr,
 * Schaufenster und Kachel.
 *
 * Eine Spur hängt nicht wie ein Schwanz am Vogel. Dottie HINTERLÄSST
 * etwas auf der Bahn, und das lebt dort für sich weiter, so wie der Name
 * es verspricht:
 *
 * - FUNKEN sprühen zur Seite, fallen und verglühen
 * - SCHATTEN bleiben stehen, blinzeln und lösen sich auf
 * - STERNE gehen neben der Bahn auf, funkeln und erlöschen
 * - FEUER steckt die Bahn in Brand, bis nur Rauch bleibt
 * - EIS lässt Kristalle wachsen, die zersplittern
 * - BLITZ schlägt von oben hinter Dottie ein
 * - HERZEN steigen auf, schaukeln und zerplatzen
 * - REGENBOGEN spannt ein Band, dessen Farben nacheinander verblassen
 * - KOSMOS lässt Planet und Mond um Dottie kreisen, im Sternenstaub
 *
 * Faire Bahn: Nach einem Treffer dreht Dottie um, und was er eben
 * hinterlassen hat, liegt plötzlich VOR ihm. Alles außerhalb des Fensters
 * [AHEAD]..[BEHIND] löst sich deshalb in [CLEAR_SECONDS] auf, lange bevor
 * er die nächste Zone oder eine Bombe erreicht.
 *
 * Längen zählen in Vogel-Radien, damit dieselbe Spur auf jede Fläche
 * passt. Der Zufall ist eine feste Streuung, kein Generator der Engine.
 */
class TrailFx {
    private val kind = IntArray(CAPACITY)
    private val seed = IntArray(CAPACITY)
    private val angles = FloatArray(CAPACITY)
    private val off = FloatArray(CAPACITY)
    private val dx = FloatArray(CAPACITY)
    private val dy = FloatArray(CAPACITY)
    private val vx = FloatArray(CAPACITY)
    private val vy = FloatArray(CAPACITY)
    private val age = FloatArray(CAPACITY)
    private val life = FloatArray(CAPACITY)
    private val fade = FloatArray(CAPACITY)

    /** Ältestes Teilchen zuerst; der Ring überschreibt es bei Bedarf. */
    private var first = 0
    private var size = 0

    private var trail = TrailId.KEINE
    private var lastAngle = Float.NaN
    private var lastElapsed = 0f
    private var clock = 0f
    private var travelled = 0f
    private var nextTime = 0f
    private var serial = 0
    private var visible = true
    private var still = false
    private var playing = false

    /** Tempo des Vogels in rad/s, aus dem letzten Bild mit Bewegung. */
    private var pace = TimingGame.BASE_SPEED

    /** Wie viele Teilchen gerade leben (für Tests). */
    val particles: Int get() = size

    fun reset() {
        first = 0
        size = 0
        lastAngle = Float.NaN
        lastElapsed = 0f
        clock = 0f
        travelled = 0f
        nextTime = 0f
        serial = 0
    }

    /**
     * Ein Bild weiter. [arc] ist der Vogel-Radius im Bogenmaß der Bahn.
     * [visible] = false (Dottie im NEBEL): Es entsteht nichts Neues, das
     * den Vogel verriete; was schon liegt, klingt aus. [still] nimmt bei
     * weniger Bewegung Flug und Flackern heraus. [playing] = ein Lauf
     * läuft: Die Spur vergeht früher, und zwar umso früher, je schneller
     * Dottie fliegt. So bleibt sie kurz und wächst nicht mit dem Score;
     * im Startbild und im Schaufenster darf sie sich ausbreiten.
     *
     * Mehrfach je Bild ist harmlos, weil [elapsed] dann nicht weiterläuft.
     */
    fun step(
        id: TrailId,
        angle: Float,
        direction: Int,
        elapsed: Float,
        arc: Float,
        visible: Boolean = true,
        still: Boolean = false,
        playing: Boolean = false
    ) {
        if (id != trail) {
            reset()
            trail = id
        }
        this.visible = visible
        this.still = still
        this.playing = playing
        if (id == TrailId.KEINE || !angle.isFinite() || !elapsed.isFinite() || !(arc > 0f)) return
        // Beim Start eines Laufs springt die Uhr auf null: nur dieses Bild steht.
        val raw = elapsed - lastElapsed
        val dt = if (lastAngle.isNaN()) 0f else raw.coerceIn(0f, MAX_STEP)
        lastElapsed = elapsed
        clock += dt
        age(dt, angle, direction)

        val previous = lastAngle
        lastAngle = angle
        if (previous.isNaN()) return
        val moved = TimingGame.wrapToPi(angle - previous)
        if (abs(moved) > MAX_MOVE) {
            // Neuer Lauf: Der Vogel ist gesprungen, nicht geflogen.
            first = 0
            size = 0
            return
        }
        if (dt > 0f && moved != 0f) pace = abs(moved) / dt
        if (!visible) return
        emitAlong(previous, moved, arc, dt)
        if (id == TrailId.BLITZ) emitBolts(angle, direction, arc)
    }

    private fun age(dt: Float, angle: Float, direction: Int) {
        if (dt <= 0f) return
        val behind = if (playing) BEHIND_PLAYING else BEHIND
        // Auch das Auflösen zählt im Spiel als Strecke, sonst zöge es sich.
        val clear = if (playing) minOf(CLEAR_SECONDS, CLEAR_PLAYING / pace) else CLEAR_SECONDS
        for (n in 0 until size) {
            val i = slot(n)
            if (age[i] >= life[i]) continue
            age[i] += dt
            val ahead = TimingGame.wrapToPi(direction * (angles[i] - angle))
            if (ahead > AHEAD || ahead < -behind) {
                fade[i] -= dt / clear
                if (fade[i] <= 0f) {
                    age[i] = life[i]
                    continue
                }
            }
            if (!still) {
                dx[i] += vx[i] * dt
                dy[i] += vy[i] * dt
                if (kind[i] == KIND_BIT) vy[i] += GRAVITY * dt
            }
            // Zerfall: Eis splittert, Herzen platzen — einmal, am Ende.
            if (age[i] >= life[i] && !still && kind[i] == KIND_MAIN) shatter(i)
        }
        while (size > 0 && age[first] >= life[first]) {
            first = (first + 1) % CAPACITY
            size--
        }
    }

    /** Setzt entlang des geflogenen Stücks in festen Abständen etwas ab. */
    private fun emitAlong(from: Float, moved: Float, arc: Float, dt: Float) {
        val gap = when (trail) {
            TrailId.FUNKEN -> 0.24f
            TrailId.SCHATTEN -> 2.1f
            TrailId.STERNE -> 0.95f
            TrailId.FEUER -> 0.72f
            TrailId.EIS -> 1.05f
            TrailId.HERZEN -> 1.35f
            TrailId.REGENBOGEN -> RAINBOW_GAP
            TrailId.KOSMOS -> 0.5f
            TrailId.BLITZ, TrailId.KEINE -> return
        } * arc * density(abs(moved), arc, dt)
        val length = abs(moved)
        var at = (gap - travelled).coerceAtLeast(0f)
        if (length == 0f) return
        while (at <= length) {
            emit(from + moved * (at / length), if (moved > 0f) 1f else -1f)
            at += gap
        }
        travelled = length - (at - gap)
    }

    /**
     * Im Startbild und im Schaufenster fliegt Dottie langsam. In festen
     * Abständen läge dann kaum etwas auf der Bahn — also enger setzen.
     */
    private fun density(length: Float, arc: Float, dt: Float): Float {
        val least = when (trail) {
            TrailId.REGENBOGEN -> return 1f // schon lückenlos
            TrailId.SCHATTEN -> 0.8f // sonst verschmelzen die Figuren
            else -> 0.55f
        }
        return if (dt <= 0f) 1f else (length / dt / arc / FULL_SPEED).coerceIn(least, 1f)
    }

    private fun emit(a: Float, heading: Float) {
        val s = serial++
        val n1 = noise(s)
        val n2 = noise(s + 1000)
        // Rückwärts entlang der Bahn und nach außen, in Bildschirmachsen
        val backX = sin(a) * heading
        val backY = -cos(a) * heading
        val outX = cos(a)
        val outY = sin(a)
        val side = if (s % 2 == 0) 1f else -1f
        when (trail) {
            TrailId.FUNKEN -> {
                val spray = side * (1.2f + 3.4f * n1)
                val back = 1.0f + 2.6f * n2
                add(
                    KIND_BIT, s, a, side * 0.35f, 0.38f + 0.34f * n1,
                    outX * spray + backX * back, outY * spray + backY * back - 1.6f
                )
            }
            TrailId.SCHATTEN -> add(KIND_MAIN, s, a, 0f, 0.75f, 0f, -0.25f)
            TrailId.STERNE -> add(KIND_MAIN, s, a, side * (0.45f + 0.95f * n1), 0.75f + 0.35f * n2)
            TrailId.FEUER -> add(KIND_MAIN, s, a, side * 0.12f, 0.55f + 0.25f * n1)
            TrailId.EIS -> add(KIND_MAIN, s, a, side * (0.35f + 0.35f * n1), 0.7f + 0.2f * n2)
            TrailId.HERZEN ->
                add(KIND_MAIN, s, a, side * 0.3f, 0.8f + 0.25f * n1, 0f, -(1.9f + 1.1f * n2))
            TrailId.REGENBOGEN -> add(KIND_MAIN, s, a, 0f, 0.55f)
            TrailId.KOSMOS ->
                add(
                    KIND_MAIN, s, a, (n1 - 0.5f) * 1.7f, 0.6f + 0.5f * n2,
                    outX * (n2 - 0.5f), outY * (n2 - 0.5f)
                )
            TrailId.BLITZ, TrailId.KEINE -> Unit
        }
    }

    /** Einschläge nach der Uhr statt nach dem Weg: Tempo darf nicht stroben. */
    private fun emitBolts(angle: Float, direction: Int, arc: Float) {
        if (clock < nextTime) return
        val s = serial++
        nextTime = clock + BOLT_PAUSE + 0.12f * noise(s)
        val a = angle - direction * arc * (1.7f + 0.5f * noise(s + 7))
        add(KIND_MAIN, s, a, 0f, BOLT_LIFE)
        if (still) return
        for (k in 0 until 4) {
            val fling = (noise(s * 5 + k) - 0.5f) * 7f
            add(KIND_BIT, s + k, a, 0f, 0.35f + 0.1f * k, cos(a) * 1.5f + sin(a) * fling, sin(a) * 1.5f - cos(a) * fling - 2f)
        }
    }

    private fun shatter(i: Int) {
        val pieces = when (trail) {
            TrailId.EIS -> 4
            TrailId.HERZEN -> 3
            else -> return
        }
        for (k in 0 until pieces) {
            val n = noise(seed[i] * 7 + k)
            add(
                KIND_BIT, seed[i] + k, angles[i], off[i], 0.3f + 0.12f * n,
                (k - (pieces - 1) / 2f) * 1.7f, -1.4f - 1.6f * n, dx[i], dy[i], fade[i]
            )
        }
    }

    private fun add(
        kind: Int, seed: Int, angle: Float, off: Float, life: Float,
        vx: Float = 0f, vy: Float = 0f, dx: Float = 0f, dy: Float = 0f, fade: Float = 1f
    ) {
        if (size == CAPACITY) {
            first = (first + 1) % CAPACITY
            size--
        }
        val i = slot(size)
        size++
        this.kind[i] = kind
        this.seed[i] = seed
        angles[i] = angle
        this.off[i] = off
        // Ein Blitz ist ohnehin nur ein Zucken; kürzer sähe man ihn nicht.
        this.life[i] = if (playing && trail != TrailId.BLITZ) {
            minOf(life * LIFE_PLAYING * minOf(1f, TimingGame.BASE_SPEED / pace), LENGTH_PLAYING / pace)
        } else {
            life
        }
        this.vx[i] = vx
        this.vy[i] = vy
        this.dx[i] = dx
        this.dy[i] = dy
        this.fade[i] = fade
        age[i] = 0f
    }

    private fun slot(n: Int): Int = (first + n) % CAPACITY

    // ---- Zeichnen ------------------------------------------------------

    /** Die Zeichenfläche des laufenden [draw]; Felder statt Allokation. */
    private lateinit var out: TrailRects
    private var u = 1f
    private var px = 0f
    private var py = 0f

    /**
     * Füllt [out] mit dem jetzigen Bild, für eine Bahn um ([cx], [cy]) und
     * einen Vogel mit Radius [r]. Ein Spur-Pixel ist so groß wie ein Pixel
     * von Dottie (Durchmesser / 13) und liegt auf ganzen Bildschirmpixeln:
     * Beide sind sichtbar aus einem Raster, und Nachbarn haben keine Naht.
     */
    fun draw(out: TrailRects, cx: Float, cy: Float, radius: Float, r: Float) {
        out.clear()
        if (trail == TrailId.KEINE || !(radius > 0f) || !(r > 0f)) return
        this.out = out
        u = (r * 2f / BIRD_GRID).roundToInt().coerceAtLeast(1).toFloat()
        val style = TrailPaint.of(trail)
        if (trail == TrailId.REGENBOGEN) {
            drawRainbow(cx, cy, radius, r)
            return
        }
        for (n in 0 until size) {
            val i = slot(n)
            if (age[i] >= life[i]) continue
            locate(i, cx, cy, radius, r)
            val t = age[i] / life[i]
            when (trail) {
                TrailId.FUNKEN -> drawSpark(i, t, style)
                TrailId.SCHATTEN -> drawShadow(i, t, style)
                TrailId.STERNE -> drawStar(i, t, style)
                TrailId.FEUER -> drawFire(i, t, r, style)
                TrailId.EIS -> drawIce(i, t, style)
                TrailId.BLITZ -> drawBolt(i, t, r, style)
                TrailId.HERZEN -> drawHeart(i, t, r, style)
                TrailId.KOSMOS -> drawDust(i, t, style)
                TrailId.REGENBOGEN, TrailId.KEINE -> Unit
            }
        }
        if (!visible || lastAngle.isNaN()) return
        val bx = cx + cos(lastAngle) * radius
        val by = cy + sin(lastAngle) * radius
        if (trail == TrailId.KOSMOS) drawOrbits(bx, by, r, style)
        if (trail == TrailId.BLITZ) drawCrackle(bx, by, r, style)
    }

    private fun locate(i: Int, cx: Float, cy: Float, radius: Float, r: Float) {
        val rr = radius + off[i] * r
        px = cx + cos(angles[i]) * rr + dx[i] * r
        py = cy + sin(angles[i]) * rr + dy[i] * r
    }

    private fun dot(x: Float, y: Float, cells: Float, argb: Long, alpha: Float = 1f) {
        val s = (cells * u).roundToInt().coerceAtLeast(1).toFloat()
        out.add((x - s / 2f).roundToInt().toFloat(), (y - s / 2f).roundToInt().toFloat(), s, s, argb, alpha)
    }

    /** Ein Pixel mit Kontur: hebt kleine Teile vor hellem Himmel ab. */
    private fun grain(cells: Float, argb: Long, alpha: Float) {
        dot(px, py, cells + 1.2f, OUTLINE, alpha * 0.8f)
        dot(px, py, cells, argb, alpha)
    }

    /**
     * Eine Figur um (px, py). Mit [foot] steht sie auf dem Punkt statt um
     * ihn. [dissolve] (0..1) lässt so viele ihrer Felder verstreut fehlen.
     */
    private fun sprite(
        s: TrailSprite, body: Long, shade: Long, light: Long,
        alpha: Float = 1f, foot: Boolean = false, dissolve: Float = 0f
    ) {
        val left = (px - s.cols * u / 2f).roundToInt()
        val top = (py - s.rows * u * (if (foot) 1f else 0.5f)).roundToInt()
        val runs = s.runs
        var k = 0
        while (k < runs.size) {
            val argb = when (runs[k + 3]) {
                INK_OUTLINE -> OUTLINE
                INK_BODY -> body
                INK_SHADE -> shade
                else -> light
            }
            val col = runs[k]
            val row = runs[k + 1]
            val length = runs[k + 2]
            if (dissolve <= 0f) {
                out.add(left + col * u, top + row * u, length * u, u, argb, alpha)
            } else {
                for (c in col until col + length) {
                    if (noise(row * 31 + c * 7) < dissolve) continue
                    out.add(left + c * u, top + row * u, u, u, argb, alpha)
                }
            }
            k += 4
        }
    }

    /** Weißglühend, gelb, orange, rot — und mit jedem Schritt kleiner. */
    private fun drawSpark(i: Int, t: Float, style: TrailStyle) {
        val argb = when {
            t < 0.18f -> WHITE
            t < 0.45f -> style.primary
            t < 0.75f -> style.secondary
            else -> SPARK_EMBER
        }
        if (t < 0.4f && seed[i] % 3 == 0) {
            sprite(TrailSprites.STAR[1], argb, argb, WHITE, fade[i])
        } else {
            grain(if (t < 0.5f) 2f else 1f, argb, fade[i])
        }
    }

    private fun drawShadow(i: Int, t: Float, style: TrailStyle) {
        // Kurz blinzeln, dann Feld für Feld zerfallen.
        val blink = !still && t in 0.24f..0.34f
        val light = if (blink) style.primary else style.accent
        val gone = if (t < 0.4f) 0f else (t - 0.4f) / 0.6f
        sprite(TrailSprites.SHADOW, style.primary, style.secondary, light, 0.86f * fade[i], dissolve = gone)
    }

    private fun drawStar(i: Int, t: Float, style: TrailStyle) {
        val gold = seed[i] % 3 != 1
        val body = if (gold) style.primary else style.secondary
        val shade = if (gold) STAR_GOLD_SHADE else STAR_BLUE_SHADE
        val largest = if (seed[i] % 2 == 0) 3 else 2
        // Aufgehen, funkeln (Größe wippt), erlöschen
        val stage = when {
            t < 0.08f || t > 0.92f -> 0
            t < 0.16f || t > 0.82f -> 1
            t < 0.24f || t > 0.72f -> 2
            !still && floor(age[i] * 9f).toInt() % 3 == 1 -> largest - 1
            else -> largest
        }.coerceAtMost(largest)
        sprite(TrailSprites.STAR[stage], body, shade, WHITE, fade[i])
    }

    private fun drawFire(i: Int, t: Float, r: Float, style: TrailStyle) {
        py += r * 0.45f
        if (t > 0.78f) {
            // Rauch: steigt und zerfällt
            val rise = (t - 0.78f) / 0.22f
            py -= r * (0.5f + 0.9f * rise)
            dot(px, py, 3f - 1.5f * rise, SMOKE, 0.55f * fade[i])
            dot(px + 2f * u, py - 2f * u, 2f, SMOKE, 0.4f * fade[i])
            return
        }
        val stage = when {
            t < 0.10f || t > 0.62f -> 0
            t < 0.20f || t > 0.44f -> 1
            else -> 2
        }
        val flicker = if (still) 0 else (floor(age[i] * 11f).toInt() + seed[i]) % 2
        sprite(
            TrailSprites.FLAME[stage * 2 + flicker],
            style.primary, FIRE_SHADE, if (stage == 2) style.accent else style.secondary,
            fade[i], foot = true
        )
    }

    private fun drawIce(i: Int, t: Float, style: TrailStyle) {
        if (kind[i] == KIND_BIT) {
            grain(if (t < 0.5f) 2f else 1f, if (seed[i] % 2 == 0) WHITE else style.primary, fade[i])
            return
        }
        val stage = if (t < 0.12f) 0 else if (t < 0.28f || seed[i] % 3 == 2) 1 else 2
        // Kurz vor dem Splittern läuft ein Glanz über den Kristall.
        val glint = t > 0.84f
        val body = if (glint) WHITE else style.primary
        sprite(TrailSprites.ICE[stage], body, if (glint) style.primary else style.secondary, WHITE, fade[i])
    }

    private fun drawHeart(i: Int, t: Float, r: Float, style: TrailStyle) {
        if (kind[i] == KIND_BIT) {
            grain(if (t < 0.5f) 2f else 1f, style.secondary, fade[i])
            return
        }
        if (!still) px += sin(age[i] * 7f + seed[i]) * r * 0.3f
        val strong = seed[i] % 2 == 0
        val stage = if (t < 0.12f) 0 else if (t < 0.3f || seed[i] % 3 == 1) 1 else 2
        sprite(
            TrailSprites.HEART[stage],
            if (strong) style.primary else style.secondary,
            if (strong) style.accent else style.primary,
            WHITE, fade[i]
        )
    }

    private fun drawDust(i: Int, t: Float, style: TrailStyle) {
        val argb = when (seed[i] % 4) {
            0 -> style.primary
            1 -> style.secondary
            2 -> COSMOS_VIOLET
            else -> style.accent
        }
        if (seed[i] % 5 == 0 && t < 0.7f) {
            val twinkle = !still && floor(age[i] * 8f).toInt() % 2 == 0
            sprite(TrailSprites.STAR[if (twinkle) 1 else 0], argb, argb, WHITE, fade[i])
        } else {
            dot(px, py, if (t < 0.55f) 2f else 1f, argb, fade[i] * (1f - 0.5f * t))
        }
    }

    /**
     * Planet und Mond auf schrägen Bahnen. Die Ellipsen stehen quer zur
     * Flugrichtung und laufen HINTER Dottie durch: Voraus bleibt der Blick
     * auf die Zone frei.
     */
    private fun drawOrbits(bx: Float, by: Float, r: Float, style: TrailStyle) {
        val outX = cos(lastAngle)
        val outY = sin(lastAngle)
        val time = if (still) 0.3f else clock
        for (k in 0..1) {
            val phase = time * (if (k == 0) 2.6f else -4.1f) + k * 3.1f
            val far = cos(phase) * (if (k == 0) 2.15f else 1.6f)
            val along = sin(phase) * 0.45f
            px = bx + (outX * far - outY * along) * r
            py = by + (outY * far + outX * along) * r
            if (k == 0) {
                sprite(TrailSprites.PLANET, style.secondary, COSMOS_VIOLET, style.accent)
            } else {
                sprite(TrailSprites.MOON, style.primary, COSMOS_BLUE, WHITE)
            }
        }
    }

    /** Einschlag: ein Zickzack von oben auf die Bahn. */
    private fun drawBolt(i: Int, t: Float, r: Float, style: TrailStyle) {
        if (kind[i] == KIND_BIT) {
            grain(if (t < 0.5f) 2f else 1f, if (t < 0.4f) WHITE else style.secondary, fade[i])
            return
        }
        // Zweimal zucken: hell, kurz weg, noch einmal
        if (!still && t in 0.42f..0.55f) return
        // Immer von oben, aber nie entlang der Bahn: oben und an den Seiten
        // von außen, in der unteren Hälfte durch das Innere des Rings.
        val inner = sin(angles[i]) > 0.35f
        val rawX = if (inner) -cos(angles[i]) else cos(angles[i])
        val rawY = if (inner) -1f else minOf(sin(angles[i]), -0.5f)
        val norm = hypot(rawX, rawY)
        val outX = rawX / norm
        val outY = rawY / norm
        val shape = seed[i] * 11 + if (t > 0.5f && !still) 5 else 0
        val footX = px
        val footY = py
        for (layer in 0..2) {
            val cells = if (layer == 0) 4f else if (layer == 1) 2.4f else 1f
            val argb = if (layer == 0) BOLT_EDGE else if (layer == 1) style.secondary else WHITE
            zigzag(footX, footY, outX, outY, r, shape, cells, argb, fade[i])
        }
        px = footX
        py = footY
        sprite(TrailSprites.STAR[if (t < 0.4f) 2 else 1], style.primary, style.secondary, WHITE, fade[i])
    }

    private fun zigzag(
        x: Float, y: Float, outX: Float, outY: Float, r: Float,
        shape: Int, cells: Float, argb: Long, alpha: Float
    ) {
        val steps = 30
        for (k in 0..steps) {
            val node = k / steps.toFloat() * BOLT_NODES
            val n = node.toInt().coerceAtMost(BOLT_NODES - 1)
            val f = node - n
            val side = boltSide(n, shape) * (1f - f) + boltSide(n + 1, shape) * f
            val reach = node / BOLT_NODES * BOLT_REACH
            dot(
                x + (outX * reach - outY * side) * r,
                y + (outY * reach + outX * side) * r,
                cells, argb, alpha
            )
        }
    }

    private fun boltSide(node: Int, shape: Int): Float =
        if (node == 0) 0f else (if (node % 2 == 0) 1f else -1f) * (0.18f + 0.4f * noise(shape + node))

    /** Zwischen den Einschlägen knistert es an Dotties Rand. */
    private fun drawCrackle(bx: Float, by: Float, r: Float, style: TrailStyle) {
        if (still) return
        val beat = floor(clock * 10f).toInt()
        for (k in 0..1) {
            if ((beat + k) % 3 == 0) continue
            val a = noise(beat * 3 + k) * TWO_PI
            for (j in 0..2) {
                val d = r * (1.05f + 0.2f * j)
                val bend = if (j == 1) 0.22f else -0.08f
                val x = bx + cos(a + bend) * d
                val y = by + sin(a + bend) * d
                dot(x, y, 2.6f, BOLT_EDGE)
                dot(x, y, 1.4f, if (j == 0) WHITE else style.primary)
            }
        }
    }

    /** Das Band steht, wo Dottie war; die Farben gehen von außen nach innen. */
    private fun drawRainbow(cx: Float, cy: Float, radius: Float, r: Float) {
        val bands = TrailPaint.RAINBOW
        for (pass in 0..bands.size) {
            for (n in 0 until size) {
                val i = slot(n)
                val t = age[i] / life[i]
                if (t >= 1f) continue
                val gone = if (t < 0.4f) 0 else ((t - 0.4f) / 0.6f * bands.size).toInt()
                val left = bands.size - gone
                // Flattert in ganzen Pixeln, je Streifen gleich.
                val wave = if (still) 0f else sin(clock * 9f + seed[i] * 0.35f).roundToInt() * 0.8f
                if (pass == 0) {
                    val inner = (gone - (bands.size - 1) / 2f) * RAINBOW_BAND
                    val outer = (bands.size - 1) / 2f * RAINBOW_BAND
                    bandDot(i, cx, cy, radius, inner - 1f + wave, r, 2.4f, OUTLINE)
                    bandDot(i, cx, cy, radius, outer + 1f + wave, r, 2.4f, OUTLINE)
                } else {
                    val b = pass - 1
                    // Rot liegt außen und verblasst zuletzt.
                    if (b >= left) continue
                    val cells = ((bands.size - 1) / 2f - b) * RAINBOW_BAND
                    bandDot(i, cx, cy, radius, cells + wave, r, RAINBOW_BAND + 0.3f, bands[b])
                }
            }
        }
        // Glitzer, wo das Band gerade verblasst
        if (still) return
        for (n in 0 until size) {
            val i = slot(n)
            val t = age[i] / life[i]
            if (seed[i] % 9 != 0 || t < 0.55f || t >= 1f) continue
            locate(i, cx, cy, radius + (noise(seed[i]) - 0.5f) * 1.6f * r, r)
            sprite(TrailSprites.STAR[if (t < 0.8f) 1 else 0], WHITE, WHITE, WHITE, fade[i])
        }
    }

    private fun bandDot(
        i: Int, cx: Float, cy: Float, radius: Float,
        cells: Float, r: Float, thick: Float, argb: Long
    ) {
        val rr = radius + cells * 2f / BIRD_GRID * r
        dot(cx + cos(angles[i]) * rr, cy + sin(angles[i]) * rr, thick, argb, fade[i])
    }

    /** 0..1, fest je [n]: Streuung ohne Zufallsgenerator. */
    private fun noise(n: Int): Float {
        val v = sin(n * 12.9898f + 4.1414f) * 437.585f
        return v - floor(v)
    }

    companion object {
        /** Weiter voraus (Bogenmaß) darf nichts liegen bleiben. */
        const val AHEAD: Float = 0.35f

        /** Weiter zurück auch nicht — die Bahn ist ein Kreis. */
        const val BEHIND: Float = 1.7f

        /** Dasselbe im laufenden Spiel, bei jedem Tempo. */
        const val BEHIND_PLAYING: Float = 1.0f
        private const val CLEAR_PLAYING = 0.2f
        private const val LIFE_PLAYING = 0.58f

        /** Länger als dieses Stück Bahn (rad) bleibt im Spiel nichts liegen. */
        private const val LENGTH_PLAYING = 0.9f

        /** So schnell räumt sich die Bahn außerhalb des Fensters. */
        const val CLEAR_SECONDS: Float = 0.12f

        private const val CAPACITY = 128
        private const val KIND_MAIN = 0
        private const val KIND_BIT = 1

        /** Vogel-Radien je Sekunde², abwärts. */
        private const val GRAVITY = 9f

        /** Vogel-Radien je Sekunde, ab denen die Abstände voll gelten. */
        private const val FULL_SPEED = 14f
        private const val MAX_STEP = 0.1f
        private const val MAX_MOVE = 0.7f

        private const val BIRD_GRID = 13f
        private const val TWO_PI = 6.2831855f

        private const val BOLT_PAUSE = 0.34f
        private const val BOLT_LIFE = 0.24f
        private const val BOLT_NODES = 5
        private const val BOLT_REACH = 2.5f

        private const val RAINBOW_GAP = 0.22f
        private const val RAINBOW_BAND = 1.8f

        private val INK_OUTLINE = TrailInk.OUTLINE.ordinal
        private val INK_BODY = TrailInk.BODY.ordinal
        private val INK_SHADE = TrailInk.SHADE.ordinal

        private const val OUTLINE = BevelPaint.OUTLINE
        private const val WHITE = 0xFFFFFFFFL
        private const val SPARK_EMBER = 0xFFC8401EL
        private const val STAR_GOLD_SHADE = 0xFFFFB02EL
        private const val STAR_BLUE_SHADE = 0xFF3F9AE0L
        private const val FIRE_SHADE = 0xFFC8301AL
        private const val SMOKE = 0xFF6E6470L
        private const val BOLT_EDGE = 0xFF2F4FA8L
        private const val COSMOS_VIOLET = 0xFF8A5CE0L
        private const val COSMOS_BLUE = 0xFF3F88C8L
    }
}

/**
 * Eine Spur als Standbild für Kachel und Wähler: Dottie ist auf einem
 * flachen Bogen nach rechts durch das Quadrat geflogen, zu sehen ist nur,
 * was er hinterlassen hat. Einmal berechnet, dann aus dem Bestand.
 */
class TrailTile private constructor(id: TrailId) {
    private val fx = TrailFx()
    private val rects = TrailRects()
    private var drawnSize = -1f

    init {
        val arc = BIRD / RADIUS
        for (n in FRAMES downTo 0) {
            fx.step(id, END - n * SPEED * arc / FPS, 1, (FRAMES - n) / FPS, arc)
        }
    }

    /** Die Rechtecke in einem Quadrat der Kante [size]; am Rand abschneiden. */
    fun rects(size: Float): TrailRects {
        if (size != drawnSize) {
            val radius = size * RADIUS
            fx.draw(rects, size / 2f, size * TOP + radius, radius, size * BIRD)
            drawnSize = size
        }
        return rects
    }

    companion object {
        private const val RADIUS = 1.1f
        private const val BIRD = 0.2f
        private const val TOP = 0.56f
        private const val END = -1.3f
        private const val SPEED = 5.5f
        private const val FRAMES = 50
        private const val FPS = 60f

        private val tiles = arrayOfNulls<TrailTile>(TrailId.entries.size)

        fun of(id: TrailId): TrailTile =
            tiles[id.ordinal] ?: TrailTile(id).also { tiles[id.ordinal] = it }
    }
}
