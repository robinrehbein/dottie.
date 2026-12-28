package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.Epithet
import de.robinrehbein.punkt.game.LeaderboardBoard
import de.robinrehbein.punkt.game.LeaderboardEntry
import de.robinrehbein.punkt.game.PublicLeaderboardProtocol
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.ui.components.CORNER_BUTTON_PADDING
import de.robinrehbein.punkt.ui.components.OverlayCloseButton
import de.robinrehbein.punkt.ui.components.PixelButton
import de.robinrehbein.punkt.ui.components.pixelPressable
import de.robinrehbein.punkt.ui.data.LeaderboardFetchResult
import de.robinrehbein.punkt.ui.data.PublicLeaderboardClient
import de.robinrehbein.punkt.ui.data.epochMillis
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.ctl_close
import de.robinrehbein.punkt.ui.resources.lb_alltime
import de.robinrehbein.punkt.ui.resources.lb_daily
import de.robinrehbein.punkt.ui.resources.lb_edit_name
import de.robinrehbein.punkt.ui.resources.lb_empty
import de.robinrehbein.punkt.ui.resources.lb_error
import de.robinrehbein.punkt.ui.resources.lb_loading
import de.robinrehbein.punkt.ui.resources.lb_join_text
import de.robinrehbein.punkt.ui.resources.lb_join
import de.robinrehbein.punkt.ui.resources.lb_leave
import de.robinrehbein.punkt.ui.resources.lb_leave_confirm
import de.robinrehbein.punkt.ui.resources.lb_delete
import de.robinrehbein.punkt.ui.resources.lb_cancel
import de.robinrehbein.punkt.ui.resources.lb_delete_pending
import de.robinrehbein.punkt.ui.resources.lb_name_auto_hint
import de.robinrehbein.punkt.ui.resources.lb_name_hint
import de.robinrehbein.punkt.ui.resources.lb_name_placeholder
import de.robinrehbein.punkt.ui.resources.lb_play_games
import de.robinrehbein.punkt.ui.resources.lb_random
import de.robinrehbein.punkt.ui.resources.lb_refresh
import de.robinrehbein.punkt.ui.resources.lb_save
import de.robinrehbein.punkt.ui.resources.lb_set_name
import de.robinrehbein.punkt.ui.resources.leaderboard
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.theme.ScoreDigits
import de.robinrehbein.punkt.ui.world.DotBody
import de.robinrehbein.punkt.ui.world.GrassLight
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.RecordRed
import de.robinrehbein.punkt.ui.world.TextDark
import de.robinrehbein.punkt.ui.world.drawPixelCircle
import de.robinrehbein.punkt.ui.world.fillKugelBirdCells
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Plattformübergreifende öffentliche Rangliste (Android, iOS, Wear OS)
 * über Firestore REST API v1.
 */
@Composable
fun LeaderboardOverlay(
    client: PublicLeaderboardClient?,
    epochDay: Long,
    stats: SkinStats,
    selectedSkin: SkinId,
    selectedEpithet: Epithet?,
    playerName: String,
    joined: Boolean,
    onJoin: () -> Unit,
    onLeave: () -> Unit,
    onSaveName: (String) -> Unit,
    playGamesConfigured: Boolean,
    onShowPlayGames: () -> Unit,
    onClose: () -> Unit
) {
    val currentOnClose by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()
    val language = Locale.current.language

    var board by remember { mutableStateOf(LeaderboardBoard.ALL_TIME) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<LeaderboardEntry>>(emptyList()) }

    var editingName by remember { mutableStateOf(false) }
    var draftName by remember(playerName) { mutableStateOf(playerName) }
    var nameInvalid by remember { mutableStateOf(false) }
    var rollCounter by remember { mutableIntStateOf(0) }

    var confirmLeave by remember { mutableStateOf(false) }
    val deletePending = remember(refreshKey, joined, loading) { client?.deletePending == true }

    // Erst die Zustimmung, dann ein witziger Arcade-Name, damit man sofort
    // in der Liste steht. Ändern lässt er sich jederzeit.
    fun join() {
        onJoin()
        if (!PublicLeaderboardProtocol.isValidNickname(playerName)) {
            val autoName = PublicLeaderboardProtocol.generateFunNickname(
                seed = epochMillis() xor (stats.runCount.toLong() shl 16) xor stats.bestScore.toLong(),
                language = language
            )
            onSaveName(autoName)
            draftName = autoName
        }
        if (client != null) {
            scope.launch {
                client.syncProfile(epochDay, stats)
                refreshKey++
            }
        }
    }

    fun leave() {
        confirmLeave = false
        editingName = false
        onLeave()
        if (client != null) {
            scope.launch {
                client.leave(epochDay)
                refreshKey++
            }
        }
    }

    LaunchedEffect(client, board, epochDay, refreshKey) {
        if (client == null) {
            loading = false
            errorMessage = "offline"
            entries = emptyList()
            return@LaunchedEffect
        }
        loading = true
        errorMessage = null
        when (val res = client.fetchTop(board, epochDay)) {
            is LeaderboardFetchResult.Success -> {
                entries = res.entries
                loading = false
            }
            is LeaderboardFetchResult.Error -> {
                errorMessage = res.message
                loading = false
            }
        }
    }

    val activeEpithet = remember(selectedEpithet, stats) {
        CardStyle.epithet(selectedEpithet, stats)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OutlineColor.copy(alpha = 0.95f))
            .pointerInput(Unit) { detectTapGestures(onTap = { currentOnClose() }) }
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        val availableWidth = maxWidth
        val fontScale = LocalDensity.current.fontScale
        val title = stringResource(Res.string.leaderboard)
        val titleSize = overlayTitleSize(availableWidth, title, fontScale, baseSp = 28f, horizontalMargin = 144.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                .padding(horizontal = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    style = ScoreShadowStyle,
                    fontSize = titleSize,
                    lineHeight = proportionalLineHeight(titleSize, 1.08f),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 56.dp)
                )
            }

            // Board-Reiter: GESAMT / DAILY
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(Color(0xFF1A1016))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                BoardTab(
                    label = stringResource(Res.string.lb_alltime),
                    active = board == LeaderboardBoard.ALL_TIME,
                    modifier = Modifier.weight(1f),
                    onClick = { board = LeaderboardBoard.ALL_TIME }
                )
                BoardTab(
                    label = stringResource(Res.string.lb_daily),
                    active = board == LeaderboardBoard.DAILY,
                    modifier = Modifier.weight(1f),
                    onClick = { board = LeaderboardBoard.DAILY }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Spieler-Banner + Name bearbeiten
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PanelSand)
                    .border(3.dp, TextDark)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (!joined || confirmLeave) {
                    ConsentPanel(
                        text = stringResource(if (confirmLeave) Res.string.lb_leave_confirm else Res.string.lb_join_text),
                        note = if (deletePending && !joined) stringResource(Res.string.lb_delete_pending) else null
                    ) {
                        if (confirmLeave) {
                            PanelButton(stringResource(Res.string.lb_delete), RecordRed, Color.White, ::leave)
                            PanelButton(stringResource(Res.string.lb_cancel), PanelSand, TextDark) { confirmLeave = false }
                        } else {
                            PanelButton(stringResource(Res.string.lb_join), GrassLight, TextDark, ::join)
                        }
                    }
                } else if (!editingName) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiniBirdIcon(skin = selectedSkin, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val displayName = playerName.ifBlank { stringResource(Res.string.lb_set_name) }
                            Text(
                                text = displayName,
                                fontFamily = Bytesized,
                                fontSize = 15.sp,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            activeEpithet?.let { ep ->
                                Text(
                                    text = CardStyle.label(ep, language),
                                    fontFamily = Bytesized,
                                    fontSize = 11.sp,
                                    color = Color(0xFF7D5A18),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = stringResource(Res.string.lb_name_auto_hint),
                                fontFamily = Bytesized,
                                fontSize = 9.sp,
                                color = TextDark.copy(alpha = 0.62f),
                                maxLines = 2,
                                lineHeight = 11.sp,
                                modifier = Modifier.padding(top = 2.dp, end = 6.dp)
                            )
                        }
                        PixelButton(
                            text = stringResource(Res.string.lb_edit_name),
                            onClick = {
                                draftName = playerName
                                nameInvalid = false
                                editingName = true
                            },
                            backgroundColor = DotBody,
                            borderColor = TextDark,
                            textColor = TextDark,
                            width = 96.dp,
                            height = 36.dp,
                            borderWidth = 2.dp,
                            steppedBorder = false
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        PanelButton(stringResource(Res.string.lb_leave), PanelSand, TextDark) { confirmLeave = true }
                    }
                } else {
                    Text(
                        text = stringResource(Res.string.lb_name_hint),
                        fontFamily = Bytesized,
                        fontSize = 11.sp,
                        color = if (nameInvalid) RecordRed else TextDark.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .background(Color.White)
                                .border(2.dp, if (nameInvalid) RecordRed else TextDark)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (draftName.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.lb_name_placeholder),
                                    fontFamily = Bytesized,
                                    fontSize = 14.sp,
                                    color = TextDark.copy(alpha = 0.35f),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = draftName,
                                onValueChange = { raw ->
                                    draftName = PublicLeaderboardProtocol.sanitizeNickname(raw)
                                    nameInvalid = false
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = Bytesized,
                                    fontSize = 15.sp,
                                    color = TextDark
                                ),
                                cursorBrush = SolidColor(TextDark),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        PixelButton(
                            text = stringResource(Res.string.lb_random),
                            onClick = {
                                rollCounter++
                                draftName = PublicLeaderboardProtocol.generateFunNickname(
                                    seed = epochMillis() + rollCounter * 997L,
                                    language = language
                                )
                                nameInvalid = false
                            },
                            backgroundColor = PanelSand,
                            borderColor = TextDark,
                            textColor = TextDark,
                            width = 76.dp,
                            height = 38.dp,
                            borderWidth = 2.dp,
                            steppedBorder = false
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        PixelButton(
                            text = stringResource(Res.string.lb_save),
                            onClick = {
                                val sanitized = PublicLeaderboardProtocol.sanitizeNickname(draftName)
                                if (!PublicLeaderboardProtocol.isValidNickname(sanitized)) {
                                    nameInvalid = true
                                } else {
                                    onSaveName(sanitized)
                                    editingName = false
                                    nameInvalid = false
                                    if (client != null) {
                                        scope.launch {
                                            client.syncProfile(epochDay, stats)
                                            refreshKey++
                                        }
                                    }
                                }
                            },
                            backgroundColor = GrassLight,
                            borderColor = TextDark,
                            textColor = TextDark,
                            width = 92.dp,
                            height = 38.dp,
                            borderWidth = 2.dp,
                            steppedBorder = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Top-50 Liste
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF3A2B36))
                    .border(3.dp, Color(0xFF1A1016))
            ) {
                when {
                    loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(Res.string.lb_loading),
                            fontFamily = Bytesized,
                            fontSize = 16.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    errorMessage != null -> Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(Res.string.lb_error),
                            fontFamily = Bytesized,
                            fontSize = 15.sp,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        PixelButton(
                            text = stringResource(Res.string.lb_refresh),
                            onClick = { refreshKey++ },
                            backgroundColor = PanelSand,
                            borderColor = TextDark,
                            textColor = TextDark,
                            width = 180.dp,
                            height = 42.dp,
                            borderWidth = 3.dp,
                            steppedBorder = false
                        )
                    }
                    entries.isEmpty() -> Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(Res.string.lb_empty),
                            fontFamily = Bytesized,
                            fontSize = 15.sp,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 6.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(entries, key = { _, e -> e.uid }) { index, entry ->
                            val isMe = client != null && client.myUid.isNotBlank() && entry.uid == client.myUid
                            LeaderboardRow(
                                rank = index + 1,
                                entry = entry,
                                isMe = isMe,
                                language = language
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Footer: Refresh + optional Google Play Games
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val btnW = if (playGamesConfigured) {
                    minOf(152.dp, ((availableWidth - 52.dp) / 2f).coerceAtLeast(110.dp))
                } else {
                    minOf(220.dp, (availableWidth - 40.dp).coerceAtLeast(150.dp))
                }
                PixelButton(
                    text = stringResource(Res.string.lb_refresh),
                    onClick = { refreshKey++ },
                    backgroundColor = PanelSand,
                    borderColor = TextDark,
                    textColor = TextDark,
                    width = btnW,
                    height = 44.dp,
                    borderWidth = 3.dp,
                    steppedBorder = false
                )
                if (playGamesConfigured) {
                    PixelButton(
                        text = stringResource(Res.string.lb_play_games),
                        onClick = onShowPlayGames,
                        backgroundColor = DotBody,
                        borderColor = TextDark,
                        textColor = TextDark,
                        width = btnW,
                        height = 44.dp,
                        borderWidth = 3.dp,
                        steppedBorder = false
                    )
                }
            }
        }

        OverlayCloseButton(
            onClose = onClose,
            contentDescription = stringResource(Res.string.ctl_close),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(CORNER_BUTTON_PADDING)
        )
    }
}

/** Mitmachen oder austragen: ein Satz, was passiert, und die Knöpfe dazu. */
@Composable
private fun ConsentPanel(text: String, note: String?, buttons: @Composable () -> Unit) {
    Text(text = text, fontFamily = Bytesized, fontSize = 13.sp, lineHeight = 16.sp, color = TextDark)
    if (note != null) {
        Text(
            text = note,
            fontFamily = Bytesized,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = RecordRed,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
}

@Composable
private fun PanelButton(text: String, background: Color, textColor: Color, onClick: () -> Unit) {
    PixelButton(
        text = text,
        onClick = onClick,
        backgroundColor = background,
        borderColor = TextDark,
        textColor = textColor,
        width = 128.dp,
        height = 38.dp,
        borderWidth = 2.dp,
        steppedBorder = false
    )
}

@Composable
private fun BoardTab(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (active) PanelSand else Color(0xFF4A3642))
            .pixelPressable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = Bytesized,
            fontSize = 14.sp,
            color = if (active) TextDark else PanelSand,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LeaderboardRow(
    rank: Int,
    entry: LeaderboardEntry,
    isMe: Boolean,
    language: String
) {
    val rankColor = when (rank) {
        1 -> Color(0xFFFFD700)
        2 -> Color(0xFFC0C0C0)
        3 -> Color(0xFFCD7F32)
        else -> Color.White.copy(alpha = 0.7f)
    }
    val rowBg = if (isMe) Color(0xFF5E4730) else Color(0xFF4A3642)
    val platformTag = when (entry.platform) {
        "ios" -> "IOS"
        "wear" -> "WEAR"
        else -> "AND"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .border(2.dp, if (isMe) DotBody else Color(0xFF1A1016))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "#$rank",
            fontFamily = Bytesized,
            fontSize = 13.sp,
            color = rankColor,
            modifier = Modifier.width(34.dp),
            maxLines = 1
        )
        MiniBirdIcon(skin = entry.skin, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.name,
                    fontFamily = Bytesized,
                    fontSize = 14.sp,
                    color = if (isMe) DotBody else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = platformTag,
                    fontFamily = Bytesized,
                    fontSize = 9.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1
                )
            }
            entry.epithet?.let { ep ->
                Text(
                    text = CardStyle.label(ep, language),
                    fontFamily = Bytesized,
                    fontSize = 10.sp,
                    color = DotBody.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = entry.score.toString(),
            fontFamily = ScoreDigits,
            fontSize = 20.sp,
            color = if (rank <= 3) rankColor else Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniBirdIcon(skin: SkinId, modifier: Modifier = Modifier) {
    val cells = remember(skin) {
        val state = SkinState()
        LongArray(169).also {
            fillKugelBirdCells(it, skin, state, de.robinrehbein.punkt.game.SkinPaint.shine(skin, state))
        }
    }
    Canvas(modifier = modifier) {
        drawPixelCircle(
            outline = OutlineColor,
            centerX = size.width / 2f,
            centerY = size.height / 2f,
            radius = size.minDimension / 2f
        ) { col, row -> Color(cells[row * 13 + col]) }
    }
}
