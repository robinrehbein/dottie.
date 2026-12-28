package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.ui.components.PIXEL_BUTTON_LINE_HEIGHT_FACTOR
import de.robinrehbein.punkt.ui.components.pixelButtonFontSize
import de.robinrehbein.punkt.ui.components.pixelButtonLineHeight
import de.robinrehbein.punkt.ui.components.pixelSwitchLabelSize
import de.robinrehbein.punkt.ui.world.notYetChordWidth
import de.robinrehbein.punkt.ui.world.readyHintArea
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OverlayTitleSizeTest {

    @Test
    fun standardPhoneKeepsLegacyCappedSize() {
        val normal = overlayTitleSize(maxWidth = 360.dp, text = "EINSTELLUNGEN", fontScale = 1.0f)
        assertEquals(32.sp, normal)

        val largeFont = overlayTitleSize(maxWidth = 360.dp, text = "ESTADÍSTICAS", fontScale = 1.5f)
        assertTrue(abs(largeFont.value - (32f * 1.2f / 1.5f)) < 0.01f, "Expected ~25.6sp, got $largeFont")
    }

    @Test
    fun narrowViewportShrinksLongSingleWordsOnly() {
        val maxCappedSp = 32f * 1.2f / 1.3f
        val de = overlayTitleSize(maxWidth = 270.dp, text = "EINSTELLUNGEN", fontScale = 1.3f)
        val pt = overlayTitleSize(maxWidth = 270.dp, text = "CONFIGURAÇÕES", fontScale = 1.3f)
        assertTrue(de.value < maxCappedSp, "Expected EINSTELLUNGEN to shrink below $maxCappedSp, got $de")
        assertTrue(pt.value < maxCappedSp, "Expected CONFIGURAÇÕES to shrink below $maxCappedSp, got $pt")
        assertTrue(abs(de.value - pt.value) < 0.01f)

        val help = overlayTitleSize(maxWidth = 270.dp, text = "SO GEHT'S", fontScale = 1.3f)
        val stats = overlayTitleSize(maxWidth = 270.dp, text = "STATS", fontScale = 1.3f)
        assertTrue(abs(help.value - maxCappedSp) < 0.01f, "Multi-word title should keep capped size: $help")
        assertTrue(abs(stats.value - maxCappedSp) < 0.01f, "Short title should keep capped size: $stats")
    }

    @Test
    fun invalidFontScaleFallsBackSafely() {
        val zero = overlayTitleSize(maxWidth = 360.dp, text = "STATS", fontScale = 0f)
        val nan = overlayTitleSize(maxWidth = 360.dp, text = "STATS", fontScale = Float.NaN)
        assertEquals(32.sp, zero)
        assertEquals(32.sp, nan)
    }

    @Test
    fun readyTitleFitsCompactNarrowViewport() {
        val tallNormal = readyTitleFontSize(maxWidth = 360.dp, compact = false, fontScale = 1.0f)
        assertEquals(64.sp, tallNormal)

        val tallLarge = readyTitleFontSize(maxWidth = 360.dp, compact = false, fontScale = 1.5f)
        assertTrue(abs(tallLarge.value - (64f * 1.15f / 1.5f)) < 0.01f, "Expected capped tall size, got $tallLarge")

        val compactNormal = readyTitleFontSize(maxWidth = 360.dp, compact = true, fontScale = 1.0f)
        assertEquals(44.sp, compactNormal)

        val maxCompactNarrow = 44f * 1.15f / 1.2f
        val compactNarrow = readyTitleFontSize(maxWidth = 270.dp, compact = true, fontScale = 1.2f)
        assertTrue(
            compactNarrow.value < maxCompactNarrow,
            "Expected narrow compact title to shrink below $maxCompactNarrow, got $compactNarrow"
        )

        val zero = readyTitleFontSize(maxWidth = 360.dp, compact = false, fontScale = 0f)
        val nan = readyTitleFontSize(maxWidth = 360.dp, compact = false, fontScale = Float.NaN)
        assertEquals(64.sp, zero)
        assertEquals(64.sp, nan)
    }

    @Test
    fun collectionHeaderFitsNarrowViewportWithCustomMarginAndScaleCap() {
        val normal = overlayTitleSize(
            maxWidth = 360.dp,
            text = "COLLECTION",
            fontScale = 1.0f,
            baseSp = 28f,
            horizontalMargin = 144.dp,
            maxFontScale = 1.15f
        )
        assertEquals(28.sp, normal)

        val large = overlayTitleSize(
            maxWidth = 360.dp,
            text = "COLLECTION",
            fontScale = 1.5f,
            baseSp = 28f,
            horizontalMargin = 144.dp,
            maxFontScale = 1.15f
        )
        assertTrue(abs(large.value - (28f * 1.15f / 1.5f)) < 0.01f, "Expected capped 28*1.15/1.5, got $large")

        val maxNarrow = 28f * 1.15f / 1.2f
        val narrow = overlayTitleSize(
            maxWidth = 270.dp,
            text = "COLLECTION",
            fontScale = 1.2f,
            baseSp = 28f,
            horizontalMargin = 144.dp,
            maxFontScale = 1.15f
        )
        assertTrue(
            narrow.value < maxNarrow,
            "Expected narrow COLLECTION header to shrink below $maxNarrow, got $narrow"
        )
    }

    @Test
    fun tasterLabelFitsStandardAndNarrowViewports() {
        val standardShort = tasterLabelFontSize(maxWidth = 108.dp, text = "DAILY", fontScale = 1.0f)
        assertEquals(16.sp, standardShort)

        val largeFont = tasterLabelFontSize(maxWidth = 108.dp, text = "STATS", fontScale = 1.5f)
        assertTrue(abs(largeFont.value - (16f * 1.15f / 1.5f)) < 0.01f, "Expected capped size, got $largeFont")

        val maxVisualNormal = 16f
        val maxVisualLarge = 16f * 1.15f / 1.2f
        val sammlung = tasterLabelFontSize(maxWidth = 78.dp, text = "SAMMLUNG", fontScale = 1.2f)
        val estatisticas = tasterLabelFontSize(maxWidth = 78.dp, text = "ESTATÍSTICAS", fontScale = 1.2f)
        val duJour = tasterLabelFontSize(maxWidth = 78.dp, text = "DU JOUR : OUI", fontScale = 1.2f)
        assertTrue(sammlung.value < maxVisualLarge, "Expected SAMMLUNG to shrink below $maxVisualLarge, got $sammlung")
        assertTrue(estatisticas.value < sammlung.value, "Expected ESTATÍSTICAS < SAMMLUNG, got $estatisticas vs $sammlung")
        assertTrue(duJour.value < estatisticas.value, "Expected DU JOUR : OUI < ESTATÍSTICAS, got $duJour vs $estatisticas")
        assertTrue(duJour.value * 1.2f >= 8f, "Expected >= 8sp visual floor, got $duJour")

        val standardDuJour = tasterLabelFontSize(maxWidth = 108.dp, text = "DU JOUR : OUI", fontScale = 1.0f)
        assertTrue(standardDuJour.value < maxVisualNormal, "Expected DU JOUR : OUI to shrink on 108dp, got $standardDuJour")

        val zero = tasterLabelFontSize(maxWidth = 108.dp, text = "DAILY", fontScale = 0f)
        val nan = tasterLabelFontSize(maxWidth = 108.dp, text = "DAILY", fontScale = Float.NaN)
        assertEquals(16.sp, zero)
        assertEquals(16.sp, nan)
    }

    @Test
    fun singleLineFitSizeKeepsStandardAndFitsNarrowViewport() {
        val causeStd = singleLineFitSize(availableWidth = 331.dp, text = "TARDE DEMAIS", fontScale = 1.0f, baseSp = 36f, minSp = 20f)
        val gameOverStd = singleLineFitSize(availableWidth = 328.dp, text = "GAME OVER", fontScale = 1.0f, baseSp = 48f, minSp = 22f)
        val perfectStd = singleLineFitSize(availableWidth = 328.dp, text = "¡PERFECTO! +2", fontScale = 1.0f, baseSp = 28f, minSp = 18f)
        assertEquals(36.sp, causeStd)
        assertEquals(48.sp, gameOverStd)
        assertEquals(28.sp, perfectStd)

        val causeLarge = singleLineFitSize(availableWidth = 331.dp, text = "TARDE DEMAIS", fontScale = 1.5f, baseSp = 36f, minSp = 20f)
        val gameOverLarge = singleLineFitSize(availableWidth = 328.dp, text = "GAME OVER", fontScale = 1.5f, baseSp = 48f, minSp = 22f)
        val perfectLarge = singleLineFitSize(availableWidth = 328.dp, text = "¡PERFECTO! +2", fontScale = 1.5f, baseSp = 28f, minSp = 18f)
        assertTrue(abs(causeLarge.value - (36f * 1.2f / 1.5f)) < 0.01f, "Expected capped 36*1.2/1.5, got $causeLarge")
        assertTrue(abs(gameOverLarge.value - (48f * 1.2f / 1.5f)) < 0.01f, "Expected capped 48*1.2/1.5, got $gameOverLarge")
        assertTrue(abs(perfectLarge.value - (28f * 1.2f / 1.5f)) < 0.01f, "Expected capped 28*1.2/1.5, got $perfectLarge")

        val causeNarrow = singleLineFitSize(availableWidth = 248.dp, text = "TARDE DEMAIS", fontScale = 1.5f, baseSp = 36f, minSp = 20f)
        val gameOverNarrow = singleLineFitSize(availableWidth = 238.dp, text = "GAME OVER", fontScale = 1.5f, baseSp = 48f, minSp = 22f)
        val perfectNarrow = singleLineFitSize(availableWidth = 238.dp, text = "¡PERFECTO! +10", fontScale = 1.5f, baseSp = 28f, minSp = 18f)
        assertTrue(causeNarrow.value < causeLarge.value && causeNarrow.value >= 20f / 1.5f, "Got $causeNarrow")
        assertTrue(gameOverNarrow.value < gameOverLarge.value && gameOverNarrow.value >= 22f / 1.5f, "Got $gameOverNarrow")
        assertTrue(perfectNarrow.value < perfectLarge.value && perfectNarrow.value >= 18f / 1.5f, "Got $perfectNarrow")

        assertEquals(36.sp, singleLineFitSize(availableWidth = 331.dp, text = "TARDE DEMAIS", fontScale = 0f, baseSp = 36f, minSp = 20f))
        assertEquals(48.sp, singleLineFitSize(availableWidth = 328.dp, text = "GAME OVER", fontScale = Float.NaN, baseSp = 48f, minSp = 22f))
    }

    @Test
    fun promptTitleAndBannersFitStandardAndNarrowViewports() {
        val maxPrompt = 26f * 1.2f / 1.5f
        val esPrompt = overlayTitleSize(
            maxWidth = 206.dp,
            text = "¿RECORDATORIO?",
            fontScale = 1.5f,
            baseSp = 26f,
            horizontalMargin = 0.dp
        )
        val dePrompt = overlayTitleSize(
            maxWidth = 206.dp,
            text = "ERINNERUNG?",
            fontScale = 1.5f,
            baseSp = 26f,
            horizontalMargin = 0.dp
        )
        assertTrue(esPrompt.value < maxPrompt, "Expected ¿RECORDATORIO? to shrink below $maxPrompt, got $esPrompt")
        assertTrue(abs(dePrompt.value - maxPrompt) < 0.01f, "Expected ERINNERUNG? to keep capped size $maxPrompt, got $dePrompt")

        val standardBanner = singleLineFitSize(
            availableWidth = 304.dp,
            text = "SAUVER TA SÉRIE DE 12 JOURS ?",
            fontScale = 1.0f,
            baseSp = 13f,
            minSp = 9f,
            maxFontScale = 1.15f
        )
        assertEquals(13.sp, standardBanner)

        val maxNarrowBanner = 13f * 1.15f / 1.2f
        val narrowBanner = singleLineFitSize(
            availableWidth = 214.dp,
            text = "SAUVER TA SÉRIE DE 12 JOURS ?",
            fontScale = 1.2f,
            baseSp = 13f,
            minSp = 9f,
            maxFontScale = 1.15f
        )
        assertTrue(
            narrowBanner.value < maxNarrowBanner && narrowBanner.value >= 9f / 1.2f,
            "Expected narrow FR banner to shrink cleanly, got $narrowBanner"
        )
    }

    @Test
    fun collectionTabLabelFitsStandardAndNarrowViewports() {
        assertEquals(13.sp, collectionTabLabelSize(80.dp, "DOTTIE", hasNew = false, fontScale = 1.0f))
        assertEquals(12.sp, collectionTabLabelSize(80.dp, "PÁSSARO", hasNew = true, fontScale = 1.0f))

        val maxNarrow = 12f * 1.15f / 1.2f
        val passaro = collectionTabLabelSize(57.dp, "PÁSSARO", hasNew = true, fontScale = 1.2f)
        val moldura = collectionTabLabelSize(57.dp, "MOLDURA", hasNew = true, fontScale = 1.2f)
        assertTrue(passaro.value < maxNarrow && passaro.value >= 8f / 1.2f, "Got $passaro")
        assertTrue(moldura.value < maxNarrow && moldura.value >= 8f / 1.2f, "Got $moldura")

        assertEquals(13.sp, collectionTabLabelSize(80.dp, "DOTTIE", hasNew = false, fontScale = 0f))
        assertEquals(12.sp, collectionTabLabelSize(80.dp, "PÁSSARO", hasNew = true, fontScale = Float.NaN))
    }

    @Test
    fun scoreHudBannerAndRecordHintFitStandardAndNarrowViewports() {
        val bannerStd = singleLineFitSize(
            availableWidth = 312.dp,
            text = "REKORD GEKNACKT!",
            fontScale = 1.0f,
            baseSp = 30f,
            minSp = 15f,
            maxFontScale = 1.2f
        )
        val hintStd = singleLineFitSize(
            availableWidth = 312.dp,
            text = "FALTAM 3 PARA O RECORDE",
            fontScale = 1.0f,
            baseSp = 16f,
            minSp = 11f,
            maxFontScale = 1.2f
        )
        assertEquals(30.sp, bannerStd)
        assertEquals(16.sp, hintStd)

        val maxBannerNarrow = 30f * 1.2f / 1.2f
        val bannerNarrow = singleLineFitSize(
            availableWidth = 222.dp,
            text = "REKORD GEKNACKT!",
            fontScale = 1.2f,
            baseSp = 30f,
            minSp = 15f,
            maxFontScale = 1.2f
        )
        assertTrue(
            bannerNarrow.value < maxBannerNarrow && bannerNarrow.value >= 15f / 1.2f,
            "Expected narrow banner to shrink below $maxBannerNarrow, got $bannerNarrow"
        )

        val maxHintNarrow = 16f * 1.2f / 1.5f
        val hintNarrow = singleLineFitSize(
            availableWidth = 222.dp,
            text = "FALTAM 3 PARA O RECORDE",
            fontScale = 1.5f,
            baseSp = 16f,
            minSp = 11f,
            maxFontScale = 1.2f
        )
        assertTrue(
            hintNarrow.value < maxHintNarrow && hintNarrow.value >= 11f / 1.5f,
            "Expected narrow record hint to shrink below $maxHintNarrow, got $hintNarrow"
        )
    }

    @Test
    fun pixelButtonAndSwitchFitStandardAndNarrowViewports() {
        assertEquals(16.sp, pixelButtonFontSize(290.dp, 40.dp, "WELT HEUTE PER SPOT TESTEN", fontScale = 1.0f))
        assertEquals(16.sp, pixelButtonFontSize(276.dp, 48.dp, "HILFE", fontScale = 1.0f))

        val maxNarrow = 16f * 1.2f / 1.2f
        val ptOffer = pixelButtonFontSize(218.dp, 40.dp, "TESTAR MUNDO HOJE (ANÚNCIO)", fontScale = 1.2f)
        assertTrue(
            ptOffer.value < maxNarrow && ptOffer.value >= 10f / 1.2f,
            "Expected narrow PT day-pass button to shrink cleanly, got $ptOffer"
        )

        val tallWordFit = pixelButtonFontSize(140.dp, 48.dp, "EINSTELLUNGEN", fontScale = 1.2f)
        assertTrue(
            tallWordFit.value < maxNarrow && tallWordFit.value >= 11f / 1.2f,
            "Expected narrow multi-line button word fit to shrink cleanly, got $tallWordFit"
        )

        assertEquals(16.sp, pixelSwitchLabelSize(276.dp, hasIcon = true, label = "TON", fontScale = 1.0f))
        assertEquals(16.sp, pixelSwitchLabelSize(276.dp, hasIcon = true, label = "COMPARTILHAR DADOS", fontScale = 1.0f))

        val ptSwitch = pixelSwitchLabelSize(238.dp, hasIcon = true, label = "COMPARTILHAR DADOS", fontScale = 1.2f)
        assertTrue(
            ptSwitch.value < maxNarrow && ptSwitch.value >= 11f / 1.2f,
            "Expected narrow PT switch label to shrink cleanly, got $ptSwitch"
        )

        assertEquals(16.sp, pixelButtonFontSize(290.dp, 40.dp, "HILFE", fontScale = 0f))
        assertEquals(16.sp, pixelSwitchLabelSize(276.dp, hasIcon = false, label = "TON", fontScale = Float.NaN))

        assertEquals(16.sp * PIXEL_BUTTON_LINE_HEIGHT_FACTOR, pixelButtonLineHeight(16.sp))
        val expectedTwoLineCapVisual = (48f - 12f) / (2f * PIXEL_BUTTON_LINE_HEIGHT_FACTOR)
        val wrappedTall = pixelButtonFontSize(140.dp, 48.dp, "NÃO, OBRIGADO", fontScale = 1.5f)
        assertTrue(
            wrappedTall.value * 1.5f <= expectedTwoLineCapVisual + 1e-3f && wrappedTall.value * 1.5f >= 11f,
            "Expected wrapped 48dp button at fontScale 1.5 to respect vertical 2-line cap ($expectedTwoLineCapVisual), got $wrappedTall"
        )
        assertEquals(
            pixelButtonFontSize(160.dp, 52.dp, "BONJOUR\u00A0!", fontScale = 1.5f),
            pixelButtonFontSize(160.dp, 52.dp, "BONJOUR !", fontScale = 1.5f)
        )
    }

    @Test
    fun collectionProgressPreviewAndBlindPopFitStandardAndNarrowViewports() {
        val std = collectionProgressLayout(312.dp, "2/100 PARTIDAS", fontScale = 1.0f)
        assertEquals(112.dp, std.barWidth)
        assertEquals(13.sp, std.fontSize)

        val large = collectionProgressLayout(312.dp, "2/100 PARTIDAS", fontScale = 1.5f)
        assertEquals(84.dp, large.barWidth)

        val narrow = collectionProgressLayout(222.dp, "2/100 PARTIDAS", fontScale = 1.2f)
        assertTrue(narrow.barWidth < 112.dp, "Expected barWidth < 112.dp, got ${narrow.barWidth}")
        assertTrue(abs(narrow.barWidth.value - 222f * 0.36f) < 0.01f, "Expected ~79.92.dp, got ${narrow.barWidth}")

        val maxProgressLarge = 13f * 1.2f / 1.5f
        val narrowLong = collectionProgressLayout(222.dp, "999/1000 PUNTOS TOTAL", fontScale = 1.5f)
        assertTrue(
            narrowLong.fontSize.value < maxProgressLarge && narrowLong.fontSize.value >= 9f / 1.5f,
            "Expected long progress text to shrink cleanly below $maxProgressLarge, got ${narrowLong.fontSize}"
        )

        val zero = collectionProgressLayout(312.dp, "2/100 PARTIDAS", fontScale = 0f)
        val nan = collectionProgressLayout(312.dp, "2/100 PARTIDAS", fontScale = Float.NaN)
        assertEquals(112.dp, zero.barWidth)
        assertEquals(13.sp, zero.fontSize)
        assertEquals(112.dp, nan.barWidth)
        assertEquals(13.sp, nan.fontSize)

        val frPreview = singleLineFitSize(
            availableWidth = 166.dp,
            text = "APERÇU · VERROUILLÉ",
            fontScale = 1.2f,
            baseSp = 14f,
            minSp = 9f,
            maxFontScale = 1.2f
        )
        assertTrue(
            frPreview.value < 14f && frPreview.value >= 9f / 1.2f,
            "Expected FR preview badge to shrink cleanly, got $frPreview"
        )

        val blindStd = singleLineFitSize(
            availableWidth = 301.dp,
            text = "¡A CIEGAS! +1",
            fontScale = 1.0f,
            baseSp = 28f,
            minSp = 16f,
            maxFontScale = 1.2f
        )
        assertEquals(28.sp, blindStd)

        val maxBlindLarge = 28f * 1.2f / 1.5f
        val blindNarrow = singleLineFitSize(
            availableWidth = 222.8.dp,
            text = "¡A CIEGAS! +1",
            fontScale = 1.5f,
            baseSp = 28f,
            minSp = 16f,
            maxFontScale = 1.2f
        )
        assertTrue(
            blindNarrow.value < maxBlindLarge && blindNarrow.value >= 16f / 1.5f,
            "Expected narrow ES BlindPop to shrink below $maxBlindLarge, got $blindNarrow"
        )
    }

    @Test
    fun gameOverDailyCauseAndNudgeFitStandardAndNarrowViewports() {
        val deStd = gameOverDailyLayout(
            availableWidth = 312.dp,
            daily = "DAILY",
            todayScore = "HEUTE: 36",
            streak = "SERIE: 5 TAGE",
            fontScale = 1.0f
        )
        assertTrue('\n' !in deStd.text, "Expected DE standard daily line single-line: ${deStd.text}")
        assertTrue(deStd.fontSize.value >= 13f, "Expected >= 13sp, got ${deStd.fontSize}")

        val enStd = gameOverDailyLayout(
            availableWidth = 312.dp,
            daily = "DAILY",
            todayScore = "TODAY: 36",
            streak = "STREAK: 5 DAYS",
            fontScale = 1.0f
        )
        assertTrue('\n' !in enStd.text, "Expected EN standard daily line single-line: ${enStd.text}")
        assertTrue(enStd.fontSize.value >= 13f, "Expected >= 13sp, got ${enStd.fontSize}")

        val ptStd = gameOverDailyLayout(
            availableWidth = 312.dp,
            daily = "DIÁRIO",
            todayScore = "HOJE: 36",
            streak = "SEQUÊNCIA: 5 DIAS",
            fontScale = 1.0f
        )
        assertTrue('\n' !in ptStd.text, "Expected PT standard daily line single-line: ${ptStd.text}")
        assertTrue(ptStd.fontSize.value >= 13f, "Expected >= 13sp, got ${ptStd.fontSize}")

        val frNarrow = gameOverDailyLayout(
            availableWidth = 222.dp,
            daily = "DU JOUR",
            todayScore = "AUJOURD'HUI : 36",
            streak = "SÉRIE : 5 JOURS",
            fontScale = 1.2f
        )
        assertTrue('\n' in frNarrow.text, "Expected FR narrow daily line split cleanly: ${frNarrow.text}")
        assertTrue(
            !frNarrow.text.substringBefore('\n').trimEnd().endsWith("·"),
            "Unexpected trailing separator in FR line 1: ${frNarrow.text}"
        )

        val ptNarrow = gameOverDailyLayout(
            availableWidth = 222.dp,
            daily = "DIÁRIO",
            todayScore = "HOJE: 36",
            streak = "SEQUÊNCIA: 5 DIAS",
            fontScale = 1.2f
        )
        assertTrue('\n' in ptNarrow.text, "Expected PT narrow daily line split cleanly: ${ptNarrow.text}")
        assertTrue(
            !ptNarrow.text.substringBefore('\n').trimEnd().endsWith("·"),
            "Unexpected trailing separator in PT line 1: ${ptNarrow.text}"
        )

        val noStreak = gameOverDailyLayout(
            availableWidth = 312.dp,
            daily = "DAILY",
            todayScore = "TODAY: 12",
            streak = null,
            fontScale = 1.0f
        )
        assertEquals("DAILY  ·  TODAY: 12", noStreak.text)
        assertEquals(16.sp, noStreak.fontSize)

        val zeroScale = gameOverDailyLayout(
            availableWidth = 312.dp,
            daily = "DAILY",
            todayScore = "TODAY: 12",
            streak = null,
            fontScale = 0f
        )
        val nanScale = gameOverDailyLayout(
            availableWidth = 312.dp,
            daily = "DAILY",
            todayScore = "TODAY: 12",
            streak = null,
            fontScale = Float.NaN
        )
        assertEquals(16.sp, zeroScale.fontSize)
        assertEquals(16.sp, nanScale.fontSize)

        val causeStd = singleLineFitSize(
            availableWidth = 328.dp,
            text = "ZU SPÄT · FAST! 0,03 S",
            fontScale = 1.0f,
            baseSp = 20f,
            minSp = 11f
        )
        assertEquals(20.sp, causeStd)

        val causeNarrow = singleLineFitSize(
            availableWidth = 238.dp,
            text = "TARDE DEMAIS · QUASE! 0,03 S",
            fontScale = 1.2f,
            baseSp = 20f,
            minSp = 11f
        )
        val maxCauseNarrow = 20f * 1.2f / 1.2f
        assertTrue(
            causeNarrow.value < maxCauseNarrow && causeNarrow.value >= 11f / 1.2f,
            "Expected narrow DeathCauseSmall to shrink below $maxCauseNarrow, got $causeNarrow"
        )

        val nudgeStd = singleLineFitSize(
            availableWidth = 260.dp,
            text = "REMOVE ADS — $1.99",
            fontScale = 1.0f,
            baseSp = 13f,
            minSp = 9.5f
        )
        assertEquals(13.sp, nudgeStd)

        val nudgeNarrow = singleLineFitSize(
            availableWidth = 162.dp,
            text = "REMOVER ANÚNCIOS — R$ 4,99",
            fontScale = 1.2f,
            baseSp = 13f,
            minSp = 9.5f
        )
        assertTrue(
            nudgeNarrow.value < 13f && nudgeNarrow.value >= 9.5f / 1.2f,
            "Expected narrow nudge label to shrink cleanly, got $nudgeNarrow"
        )
    }

    @Test
    fun gameOverRetryCelebrationAndRewardLinesFitStandardAndNarrowViewports() {
        val retryStd = singleLineFitSize(
            availableWidth = 328.dp,
            text = "TOQUE = TENTAR DE NOVO",
            fontScale = 1.0f,
            baseSp = 22f,
            minSp = 14f
        )
        assertEquals(22.sp, retryStd)

        val maxRetryLarge = 22f * 1.2f / 1.5f
        val retryNarrow = singleLineFitSize(
            availableWidth = 238.dp,
            text = "TOQUE = TENTAR DE NOVO",
            fontScale = 1.5f,
            baseSp = 22f,
            minSp = 14f
        )
        assertTrue(
            retryNarrow.value < maxRetryLarge && retryNarrow.value >= 14f / 1.5f,
            "Expected narrow PT retry hint to shrink below $maxRetryLarge, got $retryNarrow"
        )

        val skinStd = singleLineFitSize(
            availableWidth = 328.dp,
            text = "NEUER SKIN FREIGESCHALTET!",
            fontScale = 1.0f,
            baseSp = 18f,
            minSp = 11f
        )
        assertEquals(18.sp, skinStd)

        val skinNarrow = singleLineFitSize(
            availableWidth = 238.dp,
            text = "NEUER SKIN FREIGESCHALTET!",
            fontScale = 1.2f,
            baseSp = 18f,
            minSp = 11f
        )
        assertTrue(
            skinNarrow.value < 18f && skinNarrow.value >= 11f / 1.2f,
            "Expected narrow DE new skin label to shrink cleanly, got $skinNarrow"
        )

        val rewardDeStd = singleLineFitSize(
            availableWidth = 328.dp,
            text = "ALLE 3 GESCHAFFT! +1 JOKER",
            fontScale = 1.0f,
            baseSp = 16f,
            minSp = 11f
        )
        assertEquals(16.sp, rewardDeStd)

        val rewardPtNarrow = singleLineFitSize(
            availableWidth = 238.dp,
            text = "TODAS AS 3 FEITAS! +1 SALVA-SEQUÊNCIA",
            fontScale = 1.2f,
            baseSp = 16f,
            minSp = 11f
        )
        assertTrue(
            rewardPtNarrow.value < 16f && rewardPtNarrow.value >= 11f / 1.2f,
            "Expected narrow PT reward line to shrink cleanly, got $rewardPtNarrow"
        )
    }

    @Test
    fun twistLessonAndReadyGoalHeadlineSplitCleanlyWithoutTrailingDash() {
        val twistWide = twistLessonLayout(
            availableWidth = 360.dp,
            text = "NEW THIS RUN: PULSE — THE ZONE BREATHES",
            fontScale = 1.0f
        )
        assertTrue('\n' !in twistWide.text, "Expected wide twist lesson single-line: ${twistWide.text}")
        assertTrue(twistWide.fontSize.value >= 12f, "Got ${twistWide.fontSize}")

        val twistPtNarrow = twistLessonLayout(
            availableWidth = 182.dp,
            text = "NOVO AQUI: RITMO — LARANJA RÁPIDO, AZUL LENTO",
            fontScale = 1.5f
        )
        assertTrue('\n' in twistPtNarrow.text, "Expected PT narrow twist lesson split: ${twistPtNarrow.text}")
        assertTrue(
            !twistPtNarrow.text.substringBefore('\n').trimEnd().endsWith("—"),
            "Unexpected trailing dash in PT twist line 1: ${twistPtNarrow.text}"
        )
        assertTrue(
            twistPtNarrow.fontSize.value * 1.5f >= 10.49f,
            "Expected >= 10.5sp visual floor, got ${twistPtNarrow.fontSize}"
        )

        val twistDeNarrow = twistLessonLayout(
            availableWidth = 182.dp,
            text = "NEU IN DIESEM LAUF: TEMPO — ORANGE SCHNELLER, BLAU LANGSAMER",
            fontScale = 1.5f
        )
        assertTrue('\n' in twistDeNarrow.text, "Expected DE narrow twist lesson split: ${twistDeNarrow.text}")
        assertTrue(
            !twistDeNarrow.text.substringBefore('\n').trimEnd().endsWith("—"),
            "Unexpected trailing dash in DE twist line 1: ${twistDeNarrow.text}"
        )

        val twistNoSep = twistLessonLayout(availableWidth = 220.dp, text = "NO SEPARATOR", fontScale = 0f)
        assertEquals("NO SEPARATOR", twistNoSep.text)
        assertEquals(14.sp, twistNoSep.fontSize)

        val twistNan = twistLessonLayout(availableWidth = 220.dp, text = "NO SEPARATOR", fontScale = Float.NaN)
        assertEquals(14.sp, twistNan.fontSize)

        val goalWide = readyGoalHeadlineLayout(
            availableWidth = 360.dp,
            text = "NEXT SKIN: GOLD — 10/20 PTS",
            fontScale = 1.0f
        )
        assertTrue('\n' !in goalWide.text, "Expected wide goal single-line: ${goalWide.text}")
        assertTrue(goalWide.fontSize.value >= 12.5f, "Got ${goalWide.fontSize}")

        val goalFrNarrow = readyGoalHeadlineLayout(
            availableWidth = 210.dp,
            text = "PROCHAIN SKIN : ARC-EN-CIEL — 42/100 PARTIES",
            fontScale = 1.2f
        )
        assertTrue('\n' in goalFrNarrow.text, "Expected FR narrow goal split: ${goalFrNarrow.text}")
        assertTrue(
            !goalFrNarrow.text.substringBefore('\n').trimEnd().endsWith("—"),
            "Unexpected trailing dash in FR goal line 1: ${goalFrNarrow.text}"
        )
        assertTrue(
            goalFrNarrow.fontSize.value * 1.2f >= 10.49f,
            "Expected >= 10.5sp visual floor, got ${goalFrNarrow.fontSize}"
        )

        val goalPtNarrow = readyGoalHeadlineLayout(
            availableWidth = 210.dp,
            text = "PRÓXIMA SKIN: ESTRELINHA — 42/100 PARTIDAS",
            fontScale = 1.2f
        )
        assertTrue('\n' in goalPtNarrow.text, "Expected PT narrow goal split: ${goalPtNarrow.text}")
        assertTrue(
            !goalPtNarrow.text.substringBefore('\n').trimEnd().endsWith("—"),
            "Unexpected trailing dash in PT goal line 1: ${goalPtNarrow.text}"
        )

        val goalNoSep = readyGoalHeadlineLayout(availableWidth = 220.dp, text = "NO DASH GOAL", fontScale = 0f)
        assertEquals("NO DASH GOAL", goalNoSep.text)
        assertEquals(15.sp, goalNoSep.fontSize)

        val goalNan = readyGoalHeadlineLayout(availableWidth = 220.dp, text = "NO DASH GOAL", fontScale = Float.NaN)
        assertEquals(15.sp, goalNan.fontSize)
    }

    @Test
    fun collectionStatusPatronAndSettingsLinksFitStandardAndNarrowViewports() {
        val stdLocked = collectionLockedStatusLayout(
            availableWidth = 312.dp,
            locked = "LOCKED",
            hint = "BEST 50",
            fontScale = 1.0f
        )
        assertEquals("LOCKED · BEST 50", stdLocked.text)
        assertEquals(14.sp, stdLocked.fontSize)

        val ptLockedNarrow = collectionLockedStatusLayout(
            availableWidth = 222.dp,
            locked = "BLOQUEADO",
            hint = "COLECIONE TODAS AS OUTRAS SKINS",
            fontScale = 1.2f
        )
        assertEquals("BLOQUEADO\nCOLECIONE TODAS AS OUTRAS SKINS", ptLockedNarrow.text)
        assertTrue(
            !ptLockedNarrow.text.substringBefore('\n').trimEnd().endsWith("·"),
            "Unexpected trailing middle dot in PT locked status: ${ptLockedNarrow.text}"
        )
        assertTrue(
            ptLockedNarrow.fontSize.value * 1.2f >= 9.49f,
            "Expected >= 9.5sp visual floor, got ${ptLockedNarrow.fontSize}"
        )

        val deLockedNarrow = collectionLockedStatusLayout(
            availableWidth = 222.dp,
            locked = "GESPERRT",
            hint = "PERLENKRANZ UND ALLE SKINS",
            fontScale = 1.2f
        )
        assertEquals("GESPERRT\nPERLENKRANZ UND ALLE SKINS", deLockedNarrow.text)
        assertTrue(
            !deLockedNarrow.text.substringBefore('\n').trimEnd().endsWith("·"),
            "Unexpected trailing middle dot in DE locked status: ${deLockedNarrow.text}"
        )

        val nullHint = collectionLockedStatusLayout(
            availableWidth = 222.dp,
            locked = "GESPERRT",
            hint = null,
            fontScale = 0f
        )
        assertEquals("GESPERRT", nullHint.text)
        assertEquals(14.sp, nullHint.fontSize)

        val blankHint = collectionLockedStatusLayout(
            availableWidth = 222.dp,
            locked = "GESPERRT",
            hint = "   ",
            fontScale = Float.NaN
        )
        assertEquals("GESPERRT", blankHint.text)
        assertEquals(14.sp, blankHint.fontSize)

        val stdPatron = emDashSplitLayout(
            availableWidth = 312.dp,
            text = "GÖNNER-PAKET — 2,99 €",
            fontScale = 1.0f,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        assertEquals("GÖNNER-PAKET — 2,99 €", stdPatron.text)
        assertEquals(15.sp, stdPatron.fontSize)

        val ptPatronNarrow = emDashSplitLayout(
            availableWidth = 214.dp,
            text = "PACOTE APOIADOR: TRÊS SKINS — R$ 14,90",
            fontScale = 1.2f,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        assertEquals("PACOTE APOIADOR: TRÊS SKINS\nR$ 14,90", ptPatronNarrow.text)
        assertTrue(
            !ptPatronNarrow.text.substringBefore('\n').trimEnd().endsWith("—"),
            "Unexpected trailing em-dash in PT patron offer: ${ptPatronNarrow.text}"
        )

        val deRemoveAdsFit = emDashSplitLayout(
            availableWidth = 190.dp,
            text = "WERBUNG ENTFERNEN — 1,99 €",
            fontScale = 1.2f,
            baseSp = 14f,
            minSingleSp = 9.5f,
            minSplitSp = 9f
        )
        assertEquals("WERBUNG ENTFERNEN — 1,99 €", deRemoveAdsFit.text)
        assertTrue(
            deRemoveAdsFit.fontSize.value * 1.2f >= 9.5f,
            "Expected DE remove_ads single-line fit >= 9.5sp, got ${deRemoveAdsFit.fontSize}"
        )

        val deRemoveAdsNarrow = emDashSplitLayout(
            availableWidth = 130.dp,
            text = "WERBUNG ENTFERNEN — 1,99 €",
            fontScale = 1.2f,
            baseSp = 14f,
            minSingleSp = 9.5f,
            minSplitSp = 9f
        )
        assertEquals("WERBUNG ENTFERNEN\n1,99 €", deRemoveAdsNarrow.text)
        assertTrue(
            !deRemoveAdsNarrow.text.substringBefore('\n').trimEnd().endsWith("—"),
            "Unexpected trailing em-dash in DE remove_ads: ${deRemoveAdsNarrow.text}"
        )

        val dePrivacyNarrow = emDashSplitLayout(
            availableWidth = 190.dp,
            text = "DATENSCHUTZ-EINSTELLUNGEN",
            fontScale = 1.2f,
            baseSp = 12f,
            minSingleSp = 9.5f,
            minSplitSp = 9f
        )
        assertEquals("DATENSCHUTZ-EINSTELLUNGEN", dePrivacyNarrow.text)
        assertTrue('\n' !in dePrivacyNarrow.text, "Expected hyphenated privacy link to stay single-line")
        assertTrue(
            dePrivacyNarrow.fontSize.value * 1.2f >= 8.99f && dePrivacyNarrow.fontSize.value < 12f,
            "Expected DE privacy link to shrink cleanly, got ${dePrivacyNarrow.fontSize}"
        )

        val zeroDash = emDashSplitLayout(
            availableWidth = 312.dp,
            text = "GÖNNER-PAKET — 2,99 €",
            fontScale = 0f,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        val nanDash = emDashSplitLayout(
            availableWidth = 312.dp,
            text = "GÖNNER-PAKET — 2,99 €",
            fontScale = Float.NaN,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        assertEquals(15.sp, zeroDash.fontSize)
        assertEquals(15.sp, nanDash.fontSize)
    }

    @Test
    fun gameOverHeadlineAndRewardLineFitFrenchAndLongStrings() {
        val stdRecord = gameOverHeadlineLayout(
            availableWidth = 360.dp,
            text = "NOUVEAU RECORD !",
            isNewRecord = true,
            fontScale = 1.0f
        )
        assertEquals("NOUVEAU RECORD\u00A0!", stdRecord.text)
        assertEquals(24.sp, stdRecord.fontSize)

        val narrowRecord = gameOverHeadlineLayout(
            availableWidth = 222.dp,
            text = "NOUVEAU RECORD !",
            isNewRecord = true,
            fontScale = 1.2f
        )
        assertEquals("NOUVEAU RECORD\u00A0!", narrowRecord.text)
        assertTrue(narrowRecord.fontSize.value < 24f && narrowRecord.fontSize.value * 1.2f >= 14f, "Got ${narrowRecord.fontSize}")

        val narrowWarmup = gameOverHeadlineLayout(
            availableWidth = 222.dp,
            text = "L'ÉCHAUFFEMENT NE COMPTE PAS.",
            isNewRecord = false,
            fontScale = 1.2f
        )
        assertEquals("L'ÉCHAUFFEMENT NE COMPTE PAS.", narrowWarmup.text)
        assertTrue(
            narrowWarmup.fontSize.value < 24f && narrowWarmup.fontSize.value * 1.2f >= 14f,
            "Got ${narrowWarmup.fontSize}"
        )

        val nextRunFr = gameOverHeadlineLayout(
            availableWidth = 222.dp,
            text = "LA PROCHAINE EST LA BONNE !",
            isNewRecord = false,
            fontScale = 1.2f
        )
        assertTrue(nextRunFr.text.endsWith("\u00A0!"), "Expected non-breaking space before '!': '${nextRunFr.text}'")

        val zeroHeadline = gameOverHeadlineLayout(360.dp, "NOUVEAU RECORD !", isNewRecord = true, fontScale = 0f)
        val nanHeadline = gameOverHeadlineLayout(360.dp, "NOUVEAU RECORD !", isNewRecord = true, fontScale = Float.NaN)
        assertEquals(24.sp, zeroHeadline.fontSize)
        assertEquals(24.sp, nanHeadline.fontSize)

        val stdRewardDe = rewardLineLayout(
            availableWidth = 328.dp,
            text = "AUFGABE ERLEDIGT: 5 LÄUFE SPIELEN",
            fontScale = 1.0f
        )
        assertEquals("AUFGABE ERLEDIGT: 5 LÄUFE SPIELEN", stdRewardDe.text)

        val ptNarrowSingle = rewardLineLayout(
            availableWidth = 238.dp,
            text = "MISSÃO CONCLUÍDA: FAÇA 30 PONTOS",
            fontScale = 1.2f
        )
        assertEquals("MISSÃO CONCLUÍDA: FAÇA 30 PONTOS", ptNarrowSingle.text)
        assertTrue('\n' !in ptNarrowSingle.text)

        val frNarrowSplit = rewardLineLayout(
            availableWidth = 238.dp,
            text = "MISSION RÉUSSIE : TOUCHER À L'AVEUGLE 3 FOIS",
            fontScale = 1.2f
        )
        assertEquals("MISSION RÉUSSIE\nTOUCHER À L'AVEUGLE 3 FOIS", frNarrowSplit.text)
        assertTrue(!frNarrowSplit.text.substringBefore('\n').trimEnd().endsWith(":"))

        val deNarrowSplit = rewardLineLayout(
            availableWidth = 238.dp,
            text = "AUFGABE ERLEDIGT: 25 PUNKTE IN EINEM LAUF",
            fontScale = 1.2f
        )
        assertEquals("AUFGABE ERLEDIGT\n25 PUNKTE IN EINEM LAUF", deNarrowSplit.text)
        assertTrue(!deNarrowSplit.text.substringBefore('\n').trimEnd().endsWith(":"))

        val zeroReward = rewardLineLayout(328.dp, "MISSION DONE: 5 RUNS", fontScale = 0f)
        val nanReward = rewardLineLayout(328.dp, "MISSION DONE: 5 RUNS", fontScale = Float.NaN)
        assertEquals(16.sp, zeroReward.fontSize)
        assertEquals(16.sp, nanReward.fontSize)
    }

    @Test
    fun bindSpacedPunctuationBindsFrenchMarksWithoutAffectingOtherLocales() {
        assertEquals(
            "AIDER DOTTIE\u00A0? PARFAIT\u00A0: +2\u00A0! OUI\u00A0; NON",
            bindSpacedPunctuation("AIDER DOTTIE ? PARFAIT : +2 ! OUI ; NON")
        )
        assertEquals(
            "HELP DOTTIE? PERFECT: +2! YES; NO",
            bindSpacedPunctuation("HELP DOTTIE? PERFECT: +2! YES; NO")
        )
        assertEquals(
            "HILFST DU DOTTIE? PERFEKT: +2!",
            bindSpacedPunctuation("HILFST DU DOTTIE? PERFEKT: +2!")
        )

        val boundTitle = bindSpacedPunctuation("AIDER DOTTIE ?")
        val narrowUnbound = overlayTitleSize(
            maxWidth = 120.dp,
            text = "AIDER DOTTIE ?",
            fontScale = 1.2f,
            baseSp = 26f,
            horizontalMargin = 0.dp
        )
        val narrowBound = overlayTitleSize(
            maxWidth = 120.dp,
            text = boundTitle,
            fontScale = 1.2f,
            baseSp = 26f,
            horizontalMargin = 0.dp
        )
        assertTrue(
            narrowBound.value < narrowUnbound.value,
            "Expected bound 'DOTTIE\\u00A0?' token (8 chars) to shrink below unbound 'DOTTIE' (6 chars): $narrowBound vs $narrowUnbound"
        )

        val frRewardAllDone = rewardLineLayout(
            availableWidth = 328.dp,
            text = "LES 3 RÉUSSIES ! +1 JOKER",
            fontScale = 1.0f
        )
        assertEquals("LES 3 RÉUSSIES\u00A0! +1 JOKER", frRewardAllDone.text)

        val frRewardSplit = rewardLineLayout(
            availableWidth = 238.dp,
            text = "MISSION RÉUSSIE : TOUCHER À L'AVEUGLE 3 FOIS",
            fontScale = 1.2f
        )
        assertEquals("MISSION RÉUSSIE\nTOUCHER À L'AVEUGLE 3 FOIS", frRewardSplit.text)
    }

    @Test
    fun deathCauseLabelAndRemoveAdsNudgeFitStandardAndNarrowViewports() {
        val bombStd = singleLineFitSize(
            availableWidth = 331.dp,
            text = "BOMBE = NE JAMAIS TOUCHER",
            fontScale = 1.0f,
            baseSp = 16f,
            minSp = 11f
        )
        assertEquals(16.sp, bombStd)

        val bombNarrow = singleLineFitSize(
            availableWidth = 248.dp,
            text = "BOMBE = NE JAMAIS TOUCHER",
            fontScale = 1.2f,
            baseSp = 16f,
            minSp = 11f
        )
        assertTrue(
            bombNarrow.value < 16f && bombNarrow.value * 1.2f >= 11f,
            "Expected narrow FR bomb lesson to shrink cleanly >= 11sp visual floor, got $bombNarrow"
        )

        val marginStd = singleLineFitSize(
            availableWidth = 331.dp,
            text = "POR POUCO! 0,03 S",
            fontScale = 1.0f,
            baseSp = 20f,
            minSp = 12f
        )
        assertEquals(20.sp, marginStd)

        val marginFitsNarrow = singleLineFitSize(
            availableWidth = 248.dp,
            text = "POR POUCO! 0,03 S",
            fontScale = 1.2f,
            baseSp = 20f,
            minSp = 12f
        )
        assertEquals(20.sp, marginFitsNarrow)

        val marginVeryNarrow = singleLineFitSize(
            availableWidth = 180.dp,
            text = "POR POUCO! 0,03 S",
            fontScale = 1.5f,
            baseSp = 20f,
            minSp = 12f
        )
        assertTrue(
            marginVeryNarrow.value < 20f / 1.5f * 1.2f && marginVeryNarrow.value * 1.5f >= 12f,
            "Expected very narrow PT margin to shrink cleanly >= 12sp visual floor, got $marginVeryNarrow"
        )

        val nudgeStd = emDashSplitLayout(
            availableWidth = 248.dp,
            text = "WERBUNG ENTFERNEN — CHF 2.50",
            fontScale = 1.0f,
            baseSp = 13f,
            minSingleSp = 9.5f,
            minSplitSp = 9f
        )
        assertEquals("WERBUNG ENTFERNEN — CHF 2.50", nudgeStd.text)
        assertEquals(13.sp, nudgeStd.fontSize)

        val nudgeNarrow = emDashSplitLayout(
            availableWidth = 158.dp,
            text = "WERBUNG ENTFERNEN — CHF 2.50",
            fontScale = 1.5f,
            baseSp = 13f,
            minSingleSp = 9.5f,
            minSplitSp = 9f
        )
        assertEquals("WERBUNG ENTFERNEN\nCHF 2.50", nudgeNarrow.text)
        assertTrue(
            !nudgeNarrow.text.substringBefore('\n').trimEnd().endsWith("—"),
            "Unexpected trailing em-dash in narrow nudge: ${nudgeNarrow.text}"
        )
    }

    @Test
    fun remainingLayoutsBindFrenchSpacedPunctuation() {
        val frLocked = collectionLockedStatusLayout(
            availableWidth = 222.dp,
            locked = "VERROUILLÉ",
            hint = "SÉRIE DE DÉFIS : 14 JOURS",
            fontScale = 1.2f
        )
        assertEquals("VERROUILLÉ\nSÉRIE DE DÉFIS\u00A0: 14 JOURS", frLocked.text)

        val frPatronFit = emDashSplitLayout(
            availableWidth = 214.dp,
            text = "PACK MÉCÈNE : TROIS SKINS — 2,99 €",
            fontScale = 1.2f,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        assertEquals("PACK MÉCÈNE\u00A0: TROIS SKINS — 2,99 €", frPatronFit.text)

        val frPatronNarrow = emDashSplitLayout(
            availableWidth = 180.dp,
            text = "PACK MÉCÈNE : TROIS SKINS — 2,99 €",
            fontScale = 1.2f,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        assertEquals("PACK MÉCÈNE\u00A0: TROIS SKINS\n2,99 €", frPatronNarrow.text)

        val frThanks = emDashSplitLayout(
            availableWidth = 214.dp,
            text = "MERCI !",
            fontScale = 1.0f,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        assertEquals("MERCI\u00A0!", frThanks.text)

        val frTwist = twistLessonLayout(
            availableWidth = 182.dp,
            text = "NOUVEAU : TEMPO — ORANGE VITE, BLEU LENT",
            fontScale = 1.5f
        )
        assertEquals("NOUVEAU\u00A0: TEMPO\nORANGE VITE, BLEU LENT", frTwist.text)

        val frGoal = readyGoalHeadlineLayout(
            availableWidth = 210.dp,
            text = "PROCHAIN SKIN : ARC-EN-CIEL — 42/100 PARTIES",
            fontScale = 1.2f
        )
        assertEquals("PROCHAIN SKIN\u00A0: ARC-EN-CIEL\n42/100 PARTIES", frGoal.text)

        val frDaily = gameOverDailyLayout(
            availableWidth = 222.dp,
            daily = "DÉFI",
            todayScore = "AUJOURD'HUI : 36",
            streak = "SÉRIE : 14 JOURS",
            fontScale = 1.2f
        )
        assertEquals("DÉFI  ·  AUJOURD'HUI\u00A0: 36\nSÉRIE\u00A0: 14 JOURS", frDaily.text)
    }

    @Test
    fun readyBestScoreClearsSettingsButtonOnCompactNarrowScreens() {
        val tallStd = readyBestScoreFontSize(maxWidth = 360.dp, compact = false, text = "RECORDE: 124", fontScale = 1.0f)
        assertEquals(22.sp, tallStd)

        val compactStd = readyBestScoreFontSize(maxWidth = 360.dp, compact = true, text = "RECORDE: 124", fontScale = 1.0f)
        assertEquals(18.sp, compactStd)

        val ptNarrow = readyBestScoreFontSize(maxWidth = 270.dp, compact = true, text = "RECORDE: 124", fontScale = 1.2f)
        val frNarrow = readyBestScoreFontSize(maxWidth = 270.dp, compact = true, text = "RECORD\u00A0: 124", fontScale = 1.2f)
        assertTrue(ptNarrow.value < 18f && ptNarrow.value * 1.2f >= 11f, "Unexpected PT narrow best size: $ptNarrow")
        assertTrue(frNarrow.value < 18f && frNarrow.value * 1.2f >= 11f, "Unexpected FR narrow best size: $frNarrow")

        assertEquals(22.sp, readyBestScoreFontSize(360.dp, compact = false, text = "BEST: 124", fontScale = 0f))
        assertEquals(18.sp, readyBestScoreFontSize(360.dp, compact = true, text = "BEST: 124", fontScale = Float.NaN))
    }

    @Test
    fun inRunHudAndCalloutSizesRespectPopScaleAndNarrowWidths() {
        assertEquals(30.sp, scoreHudBannerSize(360.dp, compact = false, text = "NOUVEAU PALIER\u00A0!", fontScale = 1.0f))
        assertEquals(16.sp, scoreHudRecordHintSize(360.dp, text = "PLUS QUE 3 AVANT RECORD", fontScale = 1.0f))
        assertEquals(28.sp, perfectCalloutSize(360.dp, text = "PARFAIT\u00A0! +5", fontScale = 1.0f))

        val narrowBanner = scoreHudBannerSize(220.dp, compact = false, text = "NOUVEAU PALIER\u00A0!", fontScale = 1.2f)
        val narrowHint = scoreHudRecordHintSize(220.dp, text = "PLUS QUE 3 AVANT RECORD", fontScale = 1.2f)
        val narrowPerfect = perfectCalloutSize(220.dp, text = "PARFAIT\u00A0! +5", fontScale = 1.2f)

        assertTrue(
            narrowBanner.value * 1.2f < 30f * 1.2f && narrowBanner.value * 1.2f >= 12f,
            "Unexpected narrow banner size: $narrowBanner"
        )
        assertTrue(
            narrowHint.value * 1.2f < 16f * 1.2f && narrowHint.value * 1.2f >= 9.5f,
            "Unexpected narrow record hint size: $narrowHint"
        )
        assertTrue(
            narrowPerfect.value * 1.2f < 28f * 1.2f && narrowPerfect.value * 1.2f >= 14f,
            "Unexpected narrow perfect callout size: $narrowPerfect"
        )

        assertEquals(30.sp, scoreHudBannerSize(360.dp, compact = false, text = "ENCORE\u00A0!", fontScale = 0f))
        assertEquals(16.sp, scoreHudRecordHintSize(360.dp, text = "PLUS QUE 3 AVANT RECORD", fontScale = Float.NaN))
        assertEquals(28.sp, perfectCalloutSize(360.dp, text = "PARFAIT\u00A0! +5", fontScale = -1f))

        val frBlind = blindPopFontSize(360.dp, 640.dp, text = "À L'AVEUGLE\u00A0! +1", fontScale = 1.0f)
        assertTrue(frBlind.value in 26f..28f, "Unexpected FR blind pop size: $frBlind")
        val narrowBlind = blindPopFontSize(270.dp, 600.dp, text = "À L'AVEUGLE\u00A0! +1", fontScale = 1.2f)
        assertTrue(
            narrowBlind.value * 1.2f < 28f * 1.2f && narrowBlind.value * 1.2f >= 14f,
            "Unexpected narrow blind pop size: $narrowBlind"
        )
        assertEquals(28.sp, blindPopFontSize(360.dp, 640.dp, text = "BLIND! +1", fontScale = Float.NaN))

        val overhang = kotlin.math.ceil(404 * (1.14f - 1f) / 2f).toInt()
        val origin = clampPopOrigin(anchor = 400f, size = 404, container = 540, pad = 16, peakScale = 1.14f)
        assertEquals(91, origin)
        assertTrue(origin - overhang >= 16 && origin + 404 + overhang <= 540 - 16)

        val oversizedOrigin = clampPopOrigin(anchor = 400f, size = 500, container = 540, pad = 16, peakScale = 1.14f)
        assertEquals(20, oversizedOrigin)
    }

    @Test
    fun notYetChordWidthAndFontSizeStayInsideRingAcrossViewports() {
        assertTrue(notYetChordWidth(Size(412f, 915f), wobbleMargin = 9f) > 0f)
        assertTrue(notYetChordWidth(Size(240f, 440f), wobbleMargin = 9f) > 0f)
        assertTrue(notYetChordWidth(Size(360f, 300f), wobbleMargin = 9f) > 0f)
        assertEquals(0f, notYetChordWidth(Size.Zero, wobbleMargin = 9f))
        assertEquals(0f, notYetChordWidth(Size(-100f, 400f), wobbleMargin = 9f))
        assertEquals(0f, notYetChordWidth(Size(Float.NaN, 400f), wobbleMargin = 9f))
        assertEquals(0f, notYetChordWidth(Size(360f, Float.POSITIVE_INFINITY), wobbleMargin = 9f))

        assertEquals(22f, notYetFontSizeSp(412.dp, 915.dp, "NOCH NICHT", fontScale = 1.0f), 1e-4f)
        assertEquals(22f, notYetFontSizeSp(360.dp, 640.dp, "NOCH NICHT", fontScale = 1.0f), 1e-4f)
        assertEquals(
            22f * 1.2f / 1.5f,
            notYetFontSizeSp(360.dp, 640.dp, "NOCH NICHT", fontScale = 1.5f),
            1e-4f
        )

        val maxLargeSp = 22f * 1.2f / 1.5f
        val narrowFr = notYetFontSizeSp(240.dp, 440.dp, "PAS ENCORE", fontScale = 1.5f)
        val narrowDe = notYetFontSizeSp(240.dp, 440.dp, "NOCH NICHT", fontScale = 1.5f)
        val shortFr = notYetFontSizeSp(360.dp, 300.dp, "PAS ENCORE", fontScale = 1.5f)
        assertTrue(narrowFr < maxLargeSp && narrowFr >= 10f / 1.5f, "Unexpected narrow FR size: $narrowFr")
        assertTrue(narrowDe < maxLargeSp && narrowDe >= 10f / 1.5f, "Unexpected narrow DE size: $narrowDe")
        assertTrue(shortFr < maxLargeSp && shortFr >= 10f / 1.5f, "Unexpected short FR size: $shortFr")

        assertEquals(10f, notYetFontSizeSp(0.dp, 0.dp, "NOCH NICHT", fontScale = 1.0f), 1e-4f)
        assertEquals(22f, notYetFontSizeSp(360.dp, 640.dp, "NOCH NICHT", fontScale = Float.NaN), 1e-4f)
    }

    @Test
    fun proportionalLineHeightAndReadyHintFitRingToBarBand() {
        assertEquals(
            (16f * PROPORTIONAL_LINE_HEIGHT_FACTOR).sp,
            proportionalLineHeight(16.sp)
        )
        assertEquals(
            18.sp,
            readyHintFontSize(
                availableWidth = 362.dp,
                availableHeight = 240.dp,
                text = "TAP WHEN THE DOT IS IN THE GREEN",
                compact = false,
                goalVisible = false,
                fontScale = 1.0f
            )
        )
        assertEquals(
            16.sp,
            readyHintFontSize(
                availableWidth = 316.dp,
                availableHeight = 58.dp,
                text = "TAP WHEN THE DOT IS IN THE GREEN",
                compact = true,
                goalVisible = true,
                fontScale = 1.0f
            )
        )

        val frHint = "TOUCHE QUAND LE POINT EST DANS LE VERT"
        val narrowFr = readyHintFontSize(
            availableWidth = 211.dp,
            availableHeight = 62.dp,
            text = frHint,
            compact = true,
            goalVisible = false,
            fontScale = 1.5f
        )
        val narrowVisual = narrowFr.value * 1.5f
        assertTrue(narrowVisual >= 9.5f, "Narrow FR hint below floor: $narrowVisual")
        assertTrue(
            2f * narrowVisual * PROPORTIONAL_LINE_HEIGHT_FACTOR <= 62f + 0.05f,
            "Narrow FR hint exceeds height budget: $narrowVisual"
        )

        val shortGoalFr = readyHintFontSize(
            availableWidth = 211.dp,
            availableHeight = 36.dp,
            text = frHint,
            compact = true,
            goalVisible = true,
            fontScale = 1.5f
        )
        val shortVisual = shortGoalFr.value * 1.5f
        assertTrue(shortVisual >= 9.5f, "Short goal hint below floor: $shortVisual")
        assertTrue(
            2f * shortVisual * PROPORTIONAL_LINE_HEIGHT_FACTOR <= 36f + 0.05f,
            "Short goal hint exceeds height budget: $shortVisual"
        )

        val zeroScale = readyHintFontSize(362.dp, 240.dp, frHint, compact = false, goalVisible = false, fontScale = 0f)
        val nanScale = readyHintFontSize(362.dp, 240.dp, frHint, compact = false, goalVisible = false, fontScale = Float.NaN)
        assertEquals(18.sp, zeroScale)
        assertEquals(18.sp, nanScale)
    }

    @Test
    fun newBadgeFontSizeKeepsStandardAndFitsNarrowFrenchTile() {
        assertEquals(
            10.sp,
            newBadgeFontSize(Dp.Unspecified, "NOUVEAU", fontScale = 1.0f)
        )
        assertEquals(
            (10f * 1.15f / 2f).sp,
            newBadgeFontSize(Dp.Unspecified, "NOUVEAU", fontScale = 2.0f)
        )
        assertEquals(
            10.sp,
            newBadgeFontSize(76.dp, "NOUVEAU", fontScale = 1.0f)
        )
        assertEquals(
            (10f * 1.15f / 2f).sp,
            newBadgeFontSize(76.dp, "NOUVEAU", fontScale = 2.0f)
        )

        val fullAt15 = 10f * 1.15f / 1.5f
        val fullAt20 = 10f * 1.15f / 2.0f
        val narrow15 = newBadgeFontSize(51.5.dp, "NOUVEAU", fontScale = 1.5f)
        val narrow20 = newBadgeFontSize(51.5.dp, "NOUVEAU", fontScale = 2.0f)
        assertTrue(
            narrow15.value < fullAt15 && narrow15.value * 1.5f >= 6.5f,
            "Unexpected narrow15 badge size: $narrow15"
        )
        assertTrue(
            narrow20.value < fullAt20 && narrow20.value * 2.0f >= 6.5f,
            "Unexpected narrow20 badge size: $narrow20"
        )

        assertEquals(
            10.sp,
            newBadgeFontSize(51.5.dp, "NEU", fontScale = 1.0f)
        )
        assertEquals(
            (10f * 1.15f / 2f).sp,
            newBadgeFontSize(51.5.dp, "NEU", fontScale = 2.0f)
        )
        assertEquals(10.sp, newBadgeFontSize(51.5.dp, "NOUVEAU", fontScale = 0f))
        assertEquals(10.sp, newBadgeFontSize(51.5.dp, "NOUVEAU", fontScale = Float.NaN))
    }

    @Test
    fun compactReadyTitleAndBestStayInsideUltraNarrowClearance() {
        val title270 = readyTitleFontSize(maxWidth = 270.dp, compact = true, fontScale = 1.0f)
        val title240 = readyTitleFontSize(maxWidth = 240.dp, compact = true, fontScale = 1.0f)
        assertTrue(
            title240.value < title270.value && title240.value >= 16f,
            "Expected 240dp title to shrink below 270dp ($title270), got $title240"
        )
        val title240Large = readyTitleFontSize(maxWidth = 240.dp, compact = true, fontScale = 1.2f)
        assertTrue(
            title240Large.value * 1.2f >= 16f && title240Large.value * 1.2f <= title240.value + 0.05f,
            "Unexpected 240dp title @ 1.2x: $title240Large"
        )

        val best270 = readyBestScoreFontSize(maxWidth = 270.dp, compact = true, text = "RECORD\u00A0: 124", fontScale = 1.0f)
        val best240 = readyBestScoreFontSize(maxWidth = 240.dp, compact = true, text = "RECORD\u00A0: 124", fontScale = 1.0f)
        assertTrue(
            best240.value < best270.value && best240.value >= 11f,
            "Expected 240dp best to shrink below 270dp ($best270), got $best240"
        )
        val best240Large = readyBestScoreFontSize(maxWidth = 240.dp, compact = true, text = "RECORD\u00A0: 124", fontScale = 1.2f)
        assertTrue(
            best240Large.value * 1.2f >= 11f && best240Large.value * 1.2f <= best240.value + 0.05f,
            "Unexpected 240dp best @ 1.2x: $best240Large"
        )
    }

    @Test
    fun readyBottomBandLayoutVerhindertUeberlappungBeiSystemLeistenUndFaltGeraeten() {
        val frHint = "TOUCHE QUAND LE POINT EST DANS LE VERT"
        val frGoal = "PROCHAIN SKIN : ARC-EN-CIEL — 12/20 PARTIES"

        fun assertHintClearsGoal(
            label: String,
            viewportWidth: Dp,
            viewportHeight: Dp,
            bottomInset: Dp,
            fontScale: Float,
            layout: ReadyBottomBandLayout
        ) {
            val goal = layout.goalLayout ?: error("$label: expected goalLayout")
            val safeScale = safeFontScale(fontScale)
            val goalLines = if ('\n' in goal.text) 2 else 1
            val goalHeightDp = goalLines * goal.fontSize.value * safeScale * PROPORTIONAL_LINE_HEIGHT_FACTOR + 23f
            val goalTopDp = viewportHeight.value - bottomInset.value - layout.goalBottomPadding.value - goalHeightDp
            val hintTopDp = readyHintArea(Size(viewportWidth.value, viewportHeight.value)).top
            val hintBottomDp = hintTopDp +
                layout.hintMaxLines * layout.hintFontSize.value * safeScale * PROPORTIONAL_LINE_HEIGHT_FACTOR
            assertTrue(
                hintBottomDp <= goalTopDp - 4f + 0.05f,
                "$label: hintBottom=$hintBottomDp overlaps goalTop=$goalTopDp (layout=$layout)"
            )
        }

        for (scale in listOf(1.0f, 1.2f)) {
            val layout = resolveReadyBottomBandLayout(
                viewportWidth = 360.dp,
                viewportHeight = 640.dp,
                topInset = 24.dp,
                bottomInset = 48.dp,
                hint = frHint,
                goalHeadlineText = frGoal,
                fontScale = scale
            )
            assertTrue(layout.compact, "360x640 nav48 @ $scale should be compact")
            assertTrue(layout.showHint, "360x640 nav48 @ $scale should show hint")
            assertEquals(68.dp, layout.goalBottomPadding)
            assertTrue('\n' !in layout.goalLayout!!.text, "360x640 nav48 @ $scale should prefer single-line goal")
            assertHintClearsGoal("360x640 nav48 @ $scale", 360.dp, 640.dp, 48.dp, scale, layout)
        }

        val gesture360 = resolveReadyBottomBandLayout(
            viewportWidth = 360.dp,
            viewportHeight = 640.dp,
            topInset = 24.dp,
            bottomInset = 24.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = 1.2f
        )
        assertTrue(gesture360.showHint)
        assertHintClearsGoal("360x640 gesture24 @ 1.2", 360.dp, 640.dp, 24.dp, 1.2f, gesture360)

        val nav384 = resolveReadyBottomBandLayout(
            viewportWidth = 384.dp,
            viewportHeight = 640.dp,
            topInset = 24.dp,
            bottomInset = 48.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = 1.2f
        )
        assertTrue(nav384.showHint)
        assertHintClearsGoal("384x640 nav48 @ 1.2", 384.dp, 640.dp, 48.dp, 1.2f, nav384)

        val mismatch412 = resolveReadyBottomBandLayout(
            viewportWidth = 412.dp,
            viewportHeight = 732.dp,
            topInset = 24.dp,
            bottomInset = 48.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = 1.2f
        )
        assertTrue(mismatch412.compact, "412x732 with 24+48 insets (inner 660dp) must be compact")

        val fold0 = resolveReadyBottomBandLayout(
            viewportWidth = 600.dp,
            viewportHeight = 600.dp,
            topInset = 0.dp,
            bottomInset = 0.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = 1.0f
        )
        assertTrue(fold0.showHint, "600x600 without insets should show hint")
        assertHintClearsGoal("600x600 0dp @ 1.0", 600.dp, 600.dp, 0.dp, 1.0f, fold0)

        val fold24 = resolveReadyBottomBandLayout(
            viewportWidth = 600.dp,
            viewportHeight = 600.dp,
            topInset = 24.dp,
            bottomInset = 24.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = 1.0f
        )
        assertTrue(!fold24.showHint, "600x600 with 24dp insets should yield hint cleanly instead of overlapping")

        val tall412 = resolveReadyBottomBandLayout(
            viewportWidth = 412.dp,
            viewportHeight = 915.dp,
            topInset = 36.dp,
            bottomInset = 24.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = 1.0f
        )
        assertTrue(!tall412.compact, "412x915 should stay non-compact")
        assertEquals(84.dp, tall412.goalBottomPadding)
        assertTrue(tall412.showHint)
        assertEquals(18.sp, tall412.hintFontSize)

        val zeroScale = resolveReadyBottomBandLayout(
            viewportWidth = 360.dp,
            viewportHeight = 640.dp,
            topInset = 24.dp,
            bottomInset = 48.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = 0f
        )
        val nanScale = resolveReadyBottomBandLayout(
            viewportWidth = 360.dp,
            viewportHeight = 640.dp,
            topInset = 24.dp,
            bottomInset = 48.dp,
            hint = frHint,
            goalHeadlineText = frGoal,
            fontScale = Float.NaN
        )
        assertEquals(zeroScale, nanScale)
    }

    @Test
    fun gameOverPanelMetricsFitsOrnateFramesAcrossNarrowAndStandardWidths() {
        for (width in listOf(270.dp, 320.dp, 360.dp, 412.dp)) {
            for (frame in listOf(CardFrame.SCHLICHT, CardFrame.KRONE)) {
                for (scale in listOf(1.0f, 1.5f, 2.0f)) {
                    val m = gameOverPanelMetrics(
                        availableWidth = width,
                        compact = width < 320.dp,
                        cardFrame = frame,
                        medalLabel = "PLATINA",
                        pointsLabel = "PONTOS",
                        recordLabel = "RECORDE",
                        scoreText = "125",
                        bestText = "1234",
                        fontScale = scale
                    )
                    val total = m.outerMargin * 2 + m.effectiveHorizontalPadding * 2 +
                        m.leftMaxWidth + m.columnGap + m.rightMaxWidth
                    assertTrue(
                        total <= width + 0.1.dp,
                        "$width $frame @ $scale exceeds width: total=$total"
                    )
                    assertTrue(m.medalLabelSize.value * scale >= 8.5f - 0.01f)
                    assertTrue(m.metricLabelSize.value * scale >= 9.5f - 0.01f)
                    assertTrue(m.metricScoreSize.value * scale >= 16f - 0.01f)
                }
            }
        }

        val standard = gameOverPanelMetrics(
            availableWidth = 360.dp,
            compact = false,
            cardFrame = CardFrame.SCHLICHT,
            medalLabel = "GOLD",
            pointsLabel = "POINTS",
            recordLabel = "RECORD",
            scoreText = "24",
            bestText = "42",
            fontScale = 1.0f
        )
        assertEquals(72.dp, standard.badgeSize)
        assertEquals(20.dp, standard.columnGap)
        assertEquals(16.sp, standard.metricLabelSize)
        assertEquals(40.sp, standard.metricScoreSize)

        val zeroScale = gameOverPanelMetrics(
            availableWidth = 320.dp,
            compact = true,
            cardFrame = CardFrame.KRONE,
            medalLabel = "PLATINA",
            pointsLabel = "PONTOS",
            recordLabel = "RECORDE",
            scoreText = "125",
            bestText = "1234",
            fontScale = 0f
        )
        val nanScale = gameOverPanelMetrics(
            availableWidth = 320.dp,
            compact = true,
            cardFrame = CardFrame.KRONE,
            medalLabel = "PLATINA",
            pointsLabel = "PONTOS",
            recordLabel = "RECORDE",
            scoreText = "125",
            bestText = "1234",
            fontScale = Float.NaN
        )
        assertEquals(zeroScale, nanScale)
    }

    @Test
    fun collectionDayPassStatusLayoutShowsSelectedAndPassLabelCleanly() {
        val wideSelected = collectionDayPassStatusLayout(
            availableWidth = 312.dp,
            selectedLabel = "AUSGEWÄHLT",
            passLabel = "HEUTE FREI",
            isSelected = true,
            fontScale = 1.0f
        )
        assertEquals("AUSGEWÄHLT · HEUTE FREI", wideSelected.text)
        assertTrue('\n' !in wideSelected.text)
        assertEquals(14.sp, wideSelected.fontSize)

        val pt320Selected = collectionDayPassStatusLayout(
            availableWidth = 272.dp,
            selectedLabel = "SELECIONADO",
            passLabel = "PASSE DE MUNDO ATIVO HOJE",
            isSelected = true,
            fontScale = 1.35f
        )
        assertEquals("SELECIONADO · PASSE DE MUNDO ATIVO HOJE", pt320Selected.text)
        assertTrue(
            pt320Selected.fontSize.value * 1.35f >= 10.99f,
            "Expected >= 11sp visual floor on single line, got ${pt320Selected.fontSize}"
        )

        val narrowPtSelected = collectionDayPassStatusLayout(
            availableWidth = 222.dp,
            selectedLabel = "SELECIONADO",
            passLabel = "PASSE DE MUNDO ATIVO HOJE",
            isSelected = true,
            fontScale = 1.35f
        )
        assertEquals("SELECIONADO\nPASSE DE MUNDO ATIVO HOJE", narrowPtSelected.text)
        assertTrue(
            narrowPtSelected.fontSize.value * 1.35f >= 9.49f,
            "Expected >= 9.5sp visual floor, got ${narrowPtSelected.fontSize}"
        )

        val narrowFrSelected = collectionDayPassStatusLayout(
            availableWidth = 222.dp,
            selectedLabel = "CHOISI",
            passLabel = "PASS MONDE ACTIF AUJOURD'HUI",
            isSelected = true,
            fontScale = 1.35f
        )
        assertEquals("CHOISI\nPASS MONDE ACTIF AUJOURD'HUI", narrowFrSelected.text)
        assertTrue(
            narrowFrSelected.fontSize.value * 1.35f >= 9.49f,
            "Expected >= 9.5sp visual floor, got ${narrowFrSelected.fontSize}"
        )

        val unselected = collectionDayPassStatusLayout(
            availableWidth = 312.dp,
            selectedLabel = "AUSGEWÄHLT",
            passLabel = "HEUTE FREI",
            isSelected = false,
            fontScale = 1.0f
        )
        assertEquals("HEUTE FREI", unselected.text)
        assertTrue("·" !in unselected.text)
        assertEquals(14.sp, unselected.fontSize)
    }

    @Test
    fun modalCardMetricsWaechstMonotonUndPasstAufSchmaleDisplays() {
        val minPanelH = panelFrameBorderWidth(CardFrame.SCHLICHT) + 6.dp
        var prevContent = 0.dp
        for (wInt in 240..600) {
            val w = wInt.dp
            val m = modalCardMetrics(w)
            assertTrue(
                m.contentMaxWidth >= prevContent - 0.001.dp,
                "Non-monotonic contentMaxWidth at $w: ${m.contentMaxWidth} < $prevContent"
            )
            prevContent = m.contentMaxWidth
            val total = (m.outerHorizontal + m.panelHorizontal + m.columnHorizontal) * 2 + m.contentMaxWidth
            assertTrue(
                total <= w + 0.01.dp,
                "Modal card exceeds width $w: total=$total"
            )
            assertTrue(
                m.panelHorizontal >= minPanelH,
                "Panel padding too tight at $w: ${m.panelHorizontal} < $minPanelH"
            )
        }

        assertTrue(
            modalCardMetrics(320.dp).contentMaxWidth >= 224.dp,
            "320dp card should fit 220dp button + 4dp shadow, got ${modalCardMetrics(320.dp).contentMaxWidth}"
        )
        assertTrue(
            modalCardMetrics(360.dp).contentMaxWidth >= 224.dp,
            "360dp card should fit 220dp button + 4dp shadow, got ${modalCardMetrics(360.dp).contentMaxWidth}"
        )
        assertEquals(modalCardMetrics(360.dp), modalCardMetrics(Dp.Unspecified))
    }

    @Test
    fun rewardLineLayoutSplitsEmDashAndBonusCelebrationsCleanly() {
        val ptJokerNarrow = rewardLineLayout(
            availableWidth = 238.dp,
            text = "SALVA-SEQUÊNCIA USADO — SEQUÊNCIA MANTIDA!",
            fontScale = 1.2f
        )
        assertEquals("SALVA-SEQUÊNCIA USADO\nSEQUÊNCIA MANTIDA!", ptJokerNarrow.text)
        assertTrue(!ptJokerNarrow.text.substringBefore('\n').trimEnd().endsWith("—"))
        assertTrue(
            ptJokerNarrow.fontSize.value * 1.2f >= 12f,
            "Expected PT joker split visual font >= 12sp, got ${ptJokerNarrow.fontSize.value * 1.2f}"
        )

        val deJokerNarrow = rewardLineLayout(190.dp, "JOKER EINGESETZT — SERIE GERETTET!", fontScale = 1.2f)
        assertEquals("JOKER EINGESETZT\nSERIE GERETTET!", deJokerNarrow.text)
        val esJokerNarrow = rewardLineLayout(190.dp, "¡SALVARRACHA USADO — RACHA A SALVO!", fontScale = 1.2f)
        assertEquals("¡SALVARRACHA USADO\nRACHA A SALVO!", esJokerNarrow.text)
        val frJokerNarrow = rewardLineLayout(170.dp, "JOKER UTILISÉ — SÉRIE SAUVÉE !", fontScale = 1.2f)
        assertEquals("JOKER UTILISÉ\nSÉRIE SAUVÉE\u00A0!", frJokerNarrow.text)
        val enJokerNarrow = rewardLineLayout(190.dp, "STREAK SAVER USED — STREAK KEPT!", fontScale = 1.2f)
        assertEquals("STREAK SAVER USED\nSTREAK KEPT!", enJokerNarrow.text)

        val ptBonusNarrow = rewardLineLayout(
            availableWidth = 220.dp,
            text = "TODAS AS 3 FEITAS! +1 SALVA-SEQUÊNCIA",
            fontScale = 1.2f
        )
        assertEquals("TODAS AS 3 FEITAS!\n+1 SALVA-SEQUÊNCIA", ptBonusNarrow.text)

        val frBonusNarrow = rewardLineLayout(
            availableWidth = 150.dp,
            text = "LES 3 RÉUSSIES ! +1 JOKER",
            fontScale = 1.2f
        )
        assertEquals("LES 3 RÉUSSIES\u00A0!\n+1 JOKER", frBonusNarrow.text)

        val ptJokerWide = rewardLineLayout(
            availableWidth = 328.dp,
            text = "SALVA-SEQUÊNCIA USADO — SEQUÊNCIA MANTIDA!",
            fontScale = 1.0f
        )
        assertEquals("SALVA-SEQUÊNCIA USADO — SEQUÊNCIA MANTIDA!", ptJokerWide.text)
        assertTrue('\n' !in ptJokerWide.text)

        val ptBonusWide = rewardLineLayout(
            availableWidth = 328.dp,
            text = "TODAS AS 3 FEITAS! +1 SALVA-SEQUÊNCIA",
            fontScale = 1.0f
        )
        assertEquals("TODAS AS 3 FEITAS! +1 SALVA-SEQUÊNCIA", ptBonusWide.text)
        assertTrue('\n' !in ptBonusWide.text)
    }
}
