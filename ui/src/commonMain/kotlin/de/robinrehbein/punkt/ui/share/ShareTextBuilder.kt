package de.robinrehbein.punkt.ui.share

private const val STORE_BASE_URL =
    "https://play.google.com/store/apps/details?id=de.robinrehbein.pointless"

/**
 * Liefert die Play-Store-URL mit UTM-Parametern fuer den geteilten Score-Text.
 */
fun shareStoreUrl(daily: Boolean): String {
    val content = if (daily) "daily" else "classic"
    return "$STORE_BASE_URL&referrer=utm_source%3Dshare%26utm_medium%3Dscorecard%26utm_content%3D$content"
}

/**
 * Baut einen kompakten, spoilerfreien Begleittext fuer die geteilte Score-Karte.
 *
 * Im Daily-Modus: [baseLine], optional [dailyStreakLine] (bei Serie > 0), optional
 * [nearMissLine] (wenn vorhanden), sowie [playCtaTemplate] mit Store-URL.
 * Im Klassik-Modus: [baseLine], optional [nearMissLine], sowie [playCtaTemplate]
 * mit Store-URL ([dailyStreakLine] wird ignoriert).
 */
fun buildShareText(
    baseLine: String,
    daily: Boolean,
    dailyStreakLine: String?,
    nearMissLine: String?,
    playCtaTemplate: String
): String {
    val url = shareStoreUrl(daily)
    val ctaLine = when {
        "%1\$s" in playCtaTemplate -> playCtaTemplate.replace("%1\$s", url)
        "%s" in playCtaTemplate -> playCtaTemplate.replace("%s", url)
        playCtaTemplate.isBlank() -> url
        else -> "$playCtaTemplate $url"
    }
    return listOfNotNull(
        baseLine.takeIf { it.isNotBlank() },
        if (daily) dailyStreakLine?.takeIf { it.isNotBlank() } else null,
        nearMissLine?.takeIf { it.isNotBlank() },
        ctaLine
    ).joinToString("\n")
}
