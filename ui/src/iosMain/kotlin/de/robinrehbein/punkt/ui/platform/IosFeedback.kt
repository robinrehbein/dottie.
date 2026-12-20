package de.robinrehbein.punkt.ui.platform

import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UISelectionFeedbackGenerator

/**
 * [GameFeedback] ueber die Taptic Engine.
 *
 * Android baut seine Muster aus Zeiten und Staerken selbst
 * (`VibrationEffect.createWaveform`); iOS gibt stattdessen fertige
 * Staerken vor. Deshalb ist das hier keine Uebersetzung derselben Zahlen,
 * sondern dieselbe Absicht in der Sprache der Plattform: Ein Treffer ist
 * leicht, ein Perfekt-Treffer mittel, ein Tod schwer.
 */
class IosFeedback : GameFeedback {

    private val light = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
    private val medium = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
    private val heavy = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy)
    private val notice = UINotificationFeedbackGenerator()
    private val selection = UISelectionFeedbackGenerator()

    init {
        // Taptic Engine vorwaermen, damit der erste Treffer ohne
        // Aufwach-Verzoegerung ankommt.
        light.prepare()
        medium.prepare()
        heavy.prepare()
        notice.prepare()
        selection.prepare()
    }

    override fun score() {
        light.impactOccurred()
        light.prepare()
    }

    override fun perfect() {
        medium.impactOccurred()
        medium.prepare()
    }

    override fun unlock() {
        notice.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        notice.prepare()
    }

    override fun death() {
        heavy.impactOccurred()
        heavy.prepare()
    }

    override fun thud() {
        medium.impactOccurred()
        medium.prepare()
    }

    override fun newRecord() {
        notice.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        notice.prepare()
    }

    /**
     * Der Knopf-Tick: der leichteste Ausschlag, den iOS kennt, derselbe
     * wie beim Drehen einer Auswahlrolle. Mit „Systemhaptik“ aus bleibt
     * er stumm.
     */
    override fun tap() {
        selection.selectionChanged()
        selection.prepare()
    }
}
