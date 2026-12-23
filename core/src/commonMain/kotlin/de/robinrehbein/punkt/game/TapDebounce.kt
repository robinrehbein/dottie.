package de.robinrehbein.punkt.game

/**
 * So lange nach einem gewerteten Tap gilt ein zweiter Finger noch als Teil
 * desselben Taps. Kürzer als der Abstand zweier gewollter Taps, länger als
 * der Versatz, mit dem ein flach aufgesetzter Daumen als zwei Kontakte
 * ankommt.
 */
const val TAP_DEBOUNCE_MILLIS = 120L

/**
 * Zählt ein neues Aufsetzen als eigener Tap?
 *
 * Verworfen wird es nur, wenn der Finger des letzten gewerteten Taps noch
 * liegt UND das kürzer als [TAP_DEBOUNCE_MILLIS] her ist: Dann ist es fast
 * immer EIN dicker Tap mit zwei Kontakten, und der zweite würde den Lauf
 * beenden. Ist der erste Finger schon wieder oben, zählt jedes Aufsetzen
 * sofort — auch das schnellste Trommeln mit einem Finger.
 *
 * Das erste Aufsetzen wartet auf nichts: Entschieden wird nur rückwärts,
 * nie auf einen möglichen zweiten Kontakt hin.
 *
 * [lastTapMillis] ist die Zeit des letzten GEWERTETEN Taps, in derselben
 * Uhr wie [downMillis].
 */
fun countsAsOwnTap(downMillis: Long, lastTapMillis: Long, lastFingerStillDown: Boolean): Boolean =
    !lastFingerStillDown || downMillis - lastTapMillis >= TAP_DEBOUNCE_MILLIS
