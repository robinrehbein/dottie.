package de.robinrehbein.punkt.game

/**
 * Wird ein Lauf, den das System unterbricht (Anruf, Home-Taste), noch
 * verbucht? Abgebrochen wird er in jedem Fall — eine Pause gibt es bewusst
 * nicht —, aber was erspielt ist, bleibt erspielt.
 *
 * Nur in RUNNING: In DYING hat der Tod den Lauf schon verbucht, ein zweites
 * Mal wäre doppelt gezählt. Und nur mit Punkten: Ein Sofort-Neustart, den
 * niemand mehr angetippt hat, ist kein Versuch.
 */
fun countsWhenPaused(phase: GamePhase, score: Int): Boolean =
    phase == GamePhase.RUNNING && score > 0
