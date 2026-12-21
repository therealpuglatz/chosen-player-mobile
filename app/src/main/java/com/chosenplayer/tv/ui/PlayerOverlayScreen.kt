package com.chosenplayer.tv.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.chosenplayer.tv.AppUiState
import com.chosenplayer.tv.AppViewModel
import com.chosenplayer.tv.R
import com.chosenplayer.tv.i18n.Loc
import com.chosenplayer.tv.model.ChannelItem
import com.chosenplayer.tv.player.ActiveRecordingState
import com.chosenplayer.tv.player.ChosenExoPlayer
import com.chosenplayer.tv.ui.components.TvActionButton
import com.chosenplayer.tv.ui.components.TvFocusCardStateful
import com.chosenplayer.tv.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun ExoPlayerSurface(
    chosenPlayer: ChosenExoPlayer,
    resizeMode: Int,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            val inflated = LayoutInflater.from(ctx).inflate(R.layout.chosen_player_view, null) as PlayerView
            inflated.apply {
                player = chosenPlayer.exoPlayer
                useController = false
                keepScreenOn = true
                subtitleView?.setStyle(
                    CaptionStyleCompat(
                        AndroidColor.WHITE,
                        AndroidColor.argb(185, 0, 0, 0),
                        AndroidColor.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        AndroidColor.BLACK,
                        null
                    )
                )
            }
        },
        update = { view ->
            if (view.player !== chosenPlayer.exoPlayer) view.player = chosenPlayer.exoPlayer
            if (view.resizeMode != resizeMode) view.resizeMode = resizeMode
        },
        modifier = modifier
    )
}

@OptIn(UnstableApi::class)
@Composable
fun FullscreenControlsOverlay(
    vm: AppViewModel,
    appState: AppUiState,
    chosenPlayer: ChosenExoPlayer,
    recordingState: ActiveRecordingState,
    lang: String,
    onExitFullscreen: () -> Unit,
    onZapChannel: (Int) -> Unit,
    onOpenSubtitles: () -> Unit,
    onToggleOrientation: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val appLayoutDir = LocalLayoutDirection.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    val pState by chosenPlayer.state.collectAsState()
    val progress by chosenPlayer.progress.collectAsState()

    var showControls by remember { mutableStateOf(true) }
    var showRightChannels by remember { mutableStateOf(true) }
    var controlsNonce by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var showUnlockButton by remember { mutableStateOf(false) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showSleepPicker by remember { mutableStateOf(false) }

    val rightListState = rememberLazyListState()

    var gestureLabel by remember { mutableStateOf("") }
    var gestureFraction by remember { mutableFloatStateOf(-1f) }
    var gestureIsBrightness by remember { mutableStateOf(true) }
    var gestureNonce by remember { mutableIntStateOf(0) }

    var seekIndicatorText by remember { mutableStateOf("") }
    var seekIndicatorNonce by remember { mutableIntStateOf(0) }

    var brightnessState by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0.01f..1f } ?: 0.55f
        )
    }
    var volumeFloat by remember {
        mutableFloatStateOf(
            run {
                val maxV = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                val curV = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxV / 2)
                curV.toFloat() / maxV.toFloat()
            }
        )
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosMs by remember { mutableLongStateOf(0L) }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var clockText by remember { mutableStateOf(timeFmt.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = timeFmt.format(Date())
            delay(15_000L)
        }
    }

    // Auto-hide HUD & Right Quick-Zap Panel after inactivity (never hides while user is scrolling channels or scrubbing!)
    val isChannelListScrolling = rightListState.isScrollInProgress
    LaunchedEffect(
        showControls,
        controlsNonce,
        pState.isPlaying,
        isScrubbing,
        isChannelListScrolling,
        showTracksDialog,
        showSleepPicker
    ) {
        if (showControls && pState.isPlaying && !isScrubbing && !isChannelListScrolling && !showTracksDialog && !showSleepPicker) {
            delay(if (pState.isLive && showRightChannels) 6000L else 4500L)
            showControls = false
        }
    }

    LaunchedEffect(showUnlockButton, controlsNonce) {
        if (showUnlockButton) {
            delay(3000L)
            showUnlockButton = false
        }
    }

    LaunchedEffect(gestureNonce) {
        if (gestureNonce > 0) {
            delay(1100L)
            gestureLabel = ""
            gestureFraction = -1f
        }
    }

    LaunchedEffect(seekIndicatorNonce) {
        if (seekIndicatorNonce > 0) {
            delay(850L)
            seekIndicatorText = ""
        }
    }

    LaunchedEffect(appState.zapNonce) {
        if (appState.zapNonce > 0) {
            showControls = true
            controlsNonce++
        }
    }

    val activeServer = appState.servers.firstOrNull { it.profile.id == appState.activeServerId && it.connected }
        ?: appState.servers.firstOrNull { it.connected }
    val currentChannel: ChannelItem? = appState.selectedChannel
    val srvOffset = activeServer?.profile?.epgOffsetMinutes ?: 0
    val liveEpg = remember(currentChannel?.uniqueKey, appState.epgRevision) {
        if (pState.isLive && currentChannel != null) vm.epgEngine.resolve(srvOffset, currentChannel) else null
    }
    val checkMs = System.currentTimeMillis() - (liveEpg?.effectiveOffset(srvOffset) ?: 0) * 60_000L
    val curProg = liveEpg?.programs?.firstOrNull { it.isLiveAt(checkMs) }
    val nextProg = liveEpg?.programs?.firstOrNull { it.startUtcMs > checkMs }

    val quickZapChannels = remember(
        appState.activeServerId,
        appState.selectedCategoryId,
        appState.liveSearchQuery,
        activeServer?.liveChannels
    ) {
        if (pState.isLive && activeServer != null) vm.getDisplayedLiveChannels() else emptyList()
    }

    // Auto-scroll right quick-zap channel list to currently playing channel when revealed
    LaunchedEffect(showControls, showRightChannels, appState.selectedCategoryId, currentChannel?.uniqueKey) {
        if (showControls && showRightChannels && quickZapChannels.isNotEmpty()) {
            val idx = currentChannel?.let { c -> quickZapChannels.indexOfFirst { it.uniqueKey == c.uniqueKey } } ?: 0
            if (idx >= 0) {
                rightListState.scrollToItem((idx - 2).coerceAtLeast(0))
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Fullscreen Touch Gesture Surface (Tap -> Show HUD + Right Quick-Zap Channels | Double-Tap ±10s | Vertical Swipe Brightness/Volume)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, pState.isLive) {
                    detectTapGestures(
                        onTap = {
                            if (isLocked) {
                                showUnlockButton = !showUnlockButton
                                controlsNonce++
                            } else {
                                if (!showControls) {
                                    showControls = true
                                    if (pState.isLive) showRightChannels = true
                                    controlsNonce++
                                } else {
                                    showControls = false
                                }
                            }
                        },
                        onDoubleTap = { offset ->
                            if (isLocked || pState.isLive) return@detectTapGestures
                            val isLeftHalf = offset.x < size.width / 2f
                            val delta = if (isLeftHalf) -10_000L else 10_000L
                            chosenPlayer.seekBy(delta)
                            seekIndicatorText = if (isLeftHalf) "⏪ -10s" else "⏩ +10s"
                            seekIndicatorNonce++
                        }
                    )
                }
                .pointerInput(isLocked) {
                    var dragIsLeft = true
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            if (isLocked) return@detectVerticalDragGestures
                            dragIsLeft = startOffset.x < size.width / 2f
                            if (dragIsLeft) {
                                val curB = activity?.window?.attributes?.screenBrightness
                                if (curB != null && curB in 0.01f..1f) brightnessState = curB
                            } else {
                                val maxV = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                                val curV = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxV / 2)
                                volumeFloat = curV.toFloat() / maxV.toFloat()
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (isLocked) return@detectVerticalDragGestures
                            change.consume()
                            val delta = -dragAmount / (size.height.coerceAtLeast(300) * 0.65f)
                            if (dragIsLeft) {
                                brightnessState = (brightnessState + delta).coerceIn(0.03f, 1.0f)
                                activity?.window?.let { w ->
                                    val lp = w.attributes
                                    lp.screenBrightness = brightnessState
                                    w.attributes = lp
                                }
                                gestureIsBrightness = true
                                gestureFraction = brightnessState
                                gestureLabel = "${Loc.t("Brightness", lang)} ${(brightnessState * 100).toInt()}%"
                                gestureNonce++
                            } else {
                                volumeFloat = (volumeFloat + delta).coerceIn(0f, 1f)
                                val maxV = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                                val target = (volumeFloat * maxV).toInt().coerceIn(0, maxV)
                                runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
                                gestureIsBrightness = false
                                gestureFraction = volumeFloat
                                gestureLabel = "${Loc.t("Volume", lang)} ${(volumeFloat * 100).toInt()}%"
                                gestureNonce++
                            }
                        }
                    )
                }
        )

        // 2. Buffering / Error Center Overlay
        if (pState.isBuffering && pState.errorMessage == null) {
            CircularProgressIndicator(
                color = RoyalGold,
                strokeWidth = 3.5.dp,
                modifier = Modifier.align(Alignment.Center).size(48.dp)
            )
        }
        if (!pState.errorMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                    .border(1.5.dp, DangerRed, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = pState.errorMessage ?: "",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton(
                        text = Loc.t("External Player", lang),
                        icon = Icons.Default.OpenInNew,
                        accentColor = NavySurface,
                        contentColor = RoyalGoldLight,
                        onClick = { vm.openCurrentInExternalPlayer() }
                    )
                    TvActionButton(
                        text = Loc.t("Back", lang),
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        accentColor = NavySurface,
                        onClick = onExitFullscreen
                    )
                }
            }
        }

        // 3. Gesture Indicator Pill
        if (gestureLabel.isNotEmpty() && gestureFraction >= 0f) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(999.dp))
                    .border(1.dp, RoyalGold.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (gestureIsBrightness) Icons.Default.WbSunny else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = RoyalGoldLight,
                    modifier = Modifier.size(18.dp)
                )
                Text(gestureLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(
                    progress = { gestureFraction },
                    color = RoyalGold,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.width(84.dp).height(5.dp).clip(RoundedCornerShape(4.dp))
                )
            }
        }

        // 4. Double-Tap Seek Indicator Pill
        if (seekIndicatorText.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                    .border(1.dp, RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(seekIndicatorText, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
            }
        }

        // 5. Screen Lock Unlock Pill
        if (isLocked && showUnlockButton) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
            ) {
                TvActionButton(
                    text = Loc.t("Unlock Screen", lang),
                    icon = Icons.Default.LockOpen,
                    accentColor = RoyalGold,
                    contentColor = NavyDeep,
                    onClick = {
                        isLocked = false
                        showUnlockButton = false
                        showControls = true
                        if (pState.isLive) showRightChannels = true
                        controlsNonce++
                    }
                )
            }
        }

        // 6. Full Touch HUD + Instant Right-Side Quick-Zap Channels Panel (Physical Right Side in BOTH Hebrew & English!)
        AnimatedVisibility(
            visible = showControls && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            val showRightPanelNow = pState.isLive && showRightChannels && activeServer != null
            val rightPanelWidth = if (isLandscape) 268.dp else (config.screenWidthDp * 0.62f).coerceIn(200f, 275f).dp

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // LEFT PANE: Main Player Controls (Top Bar + Center Transport + Bottom Bar)
                    CompositionLocalProvider(LocalLayoutDirection provides appLayoutDir) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            // TOP BAR
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.45f), Color.Transparent)
                                        )
                                    )
                                    .statusBarsPadding()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(onClick = onExitFullscreen) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Loc.t("Back", lang), tint = Color.White)
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (pState.isLive) (currentChannel?.name ?: pState.title) else pState.title,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (pState.isLive) {
                                            Text(
                                                text = "● LIVE",
                                                color = Color(0xFFFCA5A5),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier
                                                    .background(DangerRed.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                        val q = pState.quality
                                        if (q.resolutionBadge.isNotEmpty()) {
                                            Text(
                                                text = q.resolutionBadge,
                                                color = NavyDeep,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier
                                                    .background(RoyalGold, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        if (q.fpsBadge.isNotEmpty()) {
                                            Text(q.fpsBadge, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        if (appState.sleepTimerRemainingMin > 0) {
                                            Text("🌙 ${appState.sleepTimerRemainingMin}m", color = RoyalGoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text(clockText, color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                IconButton(onClick = { onToggleOrientation(); controlsNonce++ }) {
                                    Icon(Icons.Default.ScreenRotation, contentDescription = Loc.t("Rotate", lang), tint = Color.White)
                                }
                                IconButton(onClick = { vm.requestPipMode() }) {
                                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = Loc.t("PiP", lang), tint = Color.White)
                                }
                                IconButton(onClick = { isLocked = true; showControls = false; showUnlockButton = true }) {
                                    Icon(Icons.Default.Lock, contentDescription = Loc.t("Lock", lang), tint = Color.White)
                                }
                            }

                            // CENTER TRANSPORT BUTTONS
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(if (showRightPanelNow && !isLandscape) 12.dp else 24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (pState.isLive) {
                                    PlayerCircleButton(
                                        icon = Icons.Default.SkipPrevious,
                                        desc = "Prev",
                                        sizeDp = if (showRightPanelNow && !isLandscape) 42 else 48,
                                        onClick = { onZapChannel(-1); controlsNonce++ }
                                    )
                                } else {
                                    PlayerCircleButton(
                                        icon = Icons.Default.Replay10,
                                        desc = "-10s",
                                        sizeDp = 50,
                                        onClick = { chosenPlayer.seekBy(-10_000L); controlsNonce++ }
                                    )
                                }

                                PlayerCircleButton(
                                    icon = if (pState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    desc = "Play/Pause",
                                    sizeDp = if (showRightPanelNow && !isLandscape) 54 else 64,
                                    accent = true,
                                    onClick = { chosenPlayer.togglePlayPause(); controlsNonce++ }
                                )

                                if (pState.isLive) {
                                    PlayerCircleButton(
                                        icon = Icons.Default.SkipNext,
                                        desc = "Next",
                                        sizeDp = if (showRightPanelNow && !isLandscape) 42 else 48,
                                        onClick = { onZapChannel(1); controlsNonce++ }
                                    )
                                } else {
                                    PlayerCircleButton(
                                        icon = Icons.Default.Forward10,
                                        desc = "+10s",
                                        sizeDp = 50,
                                        onClick = { chosenPlayer.seekBy(10_000L); controlsNonce++ }
                                    )
                                }
                            }

                            // BOTTOM BAR
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.92f))
                                        )
                                    )
                                    .navigationBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (pState.isLive) {
                                    if (curProg != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${timeFmt.format(Date(curProg.startUtcMs))}–${timeFmt.format(Date(curProg.endUtcMs))}  ·  ${curProg.title}",
                                                color = TurqBright,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${curProg.remainingMinutesAt(checkMs)} ${Loc.t("min left", lang)}",
                                                color = RoyalGoldLight,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { curProg.progressAt(checkMs) },
                                            color = RoyalGold,
                                            trackColor = Color.White.copy(alpha = 0.22f),
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp))
                                        )
                                        if (nextProg != null) {
                                            Text(
                                                text = "${Loc.t("Up Next", lang)}: ${timeFmt.format(Date(nextProg.startUtcMs))} · ${nextProg.title}",
                                                color = TextMuted,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else {
                                    val durMs = progress.durationMs.coerceAtLeast(1L)
                                    val curMs = if (isScrubbing) scrubPosMs else progress.positionMs.coerceIn(0L, durMs)
                                    val sliderFraction = (curMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = formatDurationMs(curMs),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Slider(
                                            value = sliderFraction,
                                            onValueChange = { frac ->
                                                isScrubbing = true
                                                scrubPosMs = (frac * durMs).toLong()
                                                controlsNonce++
                                            },
                                            onValueChangeFinished = {
                                                chosenPlayer.exoPlayer.seekTo(scrubPosMs)
                                                chosenPlayer.pollProgress(force = true)
                                                isScrubbing = false
                                                controlsNonce++
                                            },
                                            colors = SliderDefaults.colors(
                                                thumbColor = RoyalGold,
                                                activeTrackColor = RoyalGold,
                                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (progress.durationMs > 0L) formatDurationMs(progress.durationMs) else "--:--",
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (pState.isLive) {
                                        TvActionButton(
                                            text = Loc.t("Channels", lang),
                                            icon = Icons.Default.LiveTv,
                                            accentColor = if (showRightChannels) TurqAccent else NavySurface,
                                            onClick = { showRightChannels = !showRightChannels; controlsNonce++ }
                                        )
                                        if (currentChannel != null) {
                                            val isFav = currentChannel.uniqueKey in appState.favorites
                                            TvActionButton(
                                                text = if (isFav) "★" else "☆",
                                                accentColor = if (isFav) RoyalGold else NavySurface,
                                                contentColor = if (isFav) NavyDeep else Color.White,
                                                onClick = { vm.toggleFavorite(currentChannel); controlsNonce++ }
                                            )
                                            val isRec = recordingState.isRecording && recordingState.channelKey == currentChannel.uniqueKey
                                            TvActionButton(
                                                text = if (isRec) Loc.t("Stop Recording", lang) else Loc.t("Record Now", lang),
                                                icon = if (isRec) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                                                accentColor = if (isRec) DangerRed else NavySurface,
                                                onClick = { vm.toggleRecordChannel(currentChannel); controlsNonce++ }
                                            )
                                            if (currentChannel.hasArchive) {
                                                TvActionButton(
                                                    text = Loc.t("Catchup Archive", lang),
                                                    icon = Icons.Default.History,
                                                    accentColor = NavySurface,
                                                    onClick = { vm.openCatchupForChannel(currentChannel) }
                                                )
                                            }
                                        }
                                    } else {
                                        TvActionButton(
                                            text = Loc.t("Subtitles", lang),
                                            icon = Icons.Default.Subtitles,
                                            accentColor = TurqAccent,
                                            onClick = { onOpenSubtitles(); controlsNonce++ }
                                        )
                                    }

                                    TvActionButton(
                                        text = Loc.t("Audio & Video", lang),
                                        icon = Icons.Default.Tune,
                                        accentColor = NavySurface,
                                        onClick = { showTracksDialog = true; controlsNonce++ }
                                    )

                                    val nextAspectLabel = when (pState.resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> Loc.t("Fit", lang)
                                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> Loc.t("Stretch", lang)
                                        else -> Loc.t("Zoom", lang)
                                    }
                                    TvActionButton(
                                        text = nextAspectLabel,
                                        icon = Icons.Default.AspectRatio,
                                        accentColor = NavySurface,
                                        onClick = {
                                            val nextMode = when (pState.resizeMode) {
                                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                            }
                                            chosenPlayer.setResizeMode(nextMode)
                                            controlsNonce++
                                        }
                                    )

                                    TvActionButton(
                                        text = if (appState.sleepTimerRemainingMin > 0) "${appState.sleepTimerRemainingMin}m" else Loc.t("Sleep Timer", lang),
                                        icon = Icons.Default.Bedtime,
                                        accentColor = if (appState.sleepTimerRemainingMin > 0) RoyalGold else NavySurface,
                                        contentColor = if (appState.sleepTimerRemainingMin > 0) NavyDeep else Color.White,
                                        onClick = { showSleepPicker = !showSleepPicker; controlsNonce++ }
                                    )

                                    TvActionButton(
                                        text = Loc.t("External Player", lang),
                                        icon = Icons.Default.OpenInNew,
                                        accentColor = NavySurface,
                                        onClick = { vm.openCurrentInExternalPlayer() }
                                    )
                                }

                                if (showSleepPicker) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(0, 15, 30, 45, 60, 90, 120).forEach { mins ->
                                            TvActionButton(
                                                text = if (mins == 0) Loc.t("Off", lang) else "${mins}m",
                                                accentColor = if (appState.sleepTimerRemainingMin == mins && mins > 0) RoyalGold else NavySurface,
                                                contentColor = if (appState.sleepTimerRemainingMin == mins && mins > 0) NavyDeep else Color.White,
                                                onClick = {
                                                    vm.setSleepTimerMinutes(mins)
                                                    showSleepPicker = false
                                                    controlsNonce++
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // RIGHT PANE (Physical RIGHT side): Instant Quick-Zap Channels List!
                    if (showRightPanelNow && activeServer != null) {
                        CompositionLocalProvider(LocalLayoutDirection provides appLayoutDir) {
                            Column(
                                modifier = Modifier
                                    .width(rightPanelWidth)
                                    .fillMaxHeight()
                                    .background(NavyDeep.copy(alpha = 0.90f))
                                    .border(1.dp, RoyalGold.copy(alpha = 0.45f))
                                    .clickable(enabled = false) {}
                                    .systemBarsPadding()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${Loc.t("Channels", lang)} (${quickZapChannels.size})",
                                        color = RoyalGoldLight,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { showRightChannels = false; controlsNonce++ },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = Loc.t("Close", lang), tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }

                                // Compact Category Chips right inside Quick-Zap Panel
                                val visibleCats = activeServer.liveCategories.filter { "${activeServer.profile.id}|${it.id}" !in appState.hiddenCategories }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    item(key = "rcat_all") {
                                        TvActionButton(
                                            text = Loc.t("All Categories", lang),
                                            accentColor = if (appState.selectedCategoryId == "*") TurqAccent else NavySurface,
                                            onClick = { vm.selectCategory("*"); controlsNonce++ }
                                        )
                                    }
                                    itemsIndexed(appState.customGroups, key = { idx, g -> "rcg_${idx}_${g.id}" }) { _, grp ->
                                        val cid = "custom:${grp.id}"
                                        TvActionButton(
                                            text = "★ ${grp.name}",
                                            accentColor = if (appState.selectedCategoryId == cid) RoyalGold else NavySurface,
                                            contentColor = if (appState.selectedCategoryId == cid) NavyDeep else RoyalGoldLight,
                                            onClick = { vm.selectCategory(cid); controlsNonce++ }
                                        )
                                    }
                                    itemsIndexed(visibleCats, key = { idx, c -> "rcat_${idx}_${c.id}" }) { _, cat ->
                                        TvActionButton(
                                            text = cat.name,
                                            accentColor = if (appState.selectedCategoryId == cat.id) TurqAccent else NavySurface,
                                            onClick = { vm.selectCategory(cat.id); controlsNonce++ }
                                        )
                                    }
                                }

                                LazyColumn(
                                    state = rightListState,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    itemsIndexed(quickZapChannels, key = { idx, ch -> "rch_${idx}_${ch.uniqueKey}" }) { idx, ch ->
                                        val isSel = currentChannel?.uniqueKey == ch.uniqueKey
                                        val chEpg = remember(ch.uniqueKey, appState.epgRevision) {
                                            vm.epgEngine.resolve(activeServer.profile.epgOffsetMinutes, ch)
                                        }
                                        val chNowCheck = System.currentTimeMillis() - chEpg.effectiveOffset(activeServer.profile.epgOffsetMinutes) * 60_000L
                                        val chProg = chEpg.programs.firstOrNull { it.isLiveAt(chNowCheck) }
                                        TvFocusCardStateful(
                                            onClick = {
                                                vm.playChannel(ch, goFullscreen = true)
                                                controlsNonce++
                                            },
                                            selected = isSel,
                                            modifier = Modifier.fillMaxWidth()
                                        ) { _ ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    color = if (isSel) RoyalGold else TextMuted,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (ch.logoUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = ch.logoUrl,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(26.dp)
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(NavyDeep)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = (if (isSel) "▶ " else "") + ch.name,
                                                        color = if (isSel) RoyalGoldLight else Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (chProg != null) {
                                                        Text(
                                                            text = chProg.title,
                                                            color = TurqBright,
                                                            fontSize = 10.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTracksDialog) {
        TracksSelectionDialog(
            chosenPlayer = chosenPlayer,
            lang = lang,
            onDismiss = { showTracksDialog = false }
        )
    }
}

@Composable
private fun PlayerCircleButton(
    icon: ImageVector,
    desc: String,
    sizeDp: Int,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (accent) RoyalGold.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.58f),
        border = BorderStroke(
            1.5.dp,
            if (accent) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f)
        ),
        modifier = Modifier.size(sizeDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = if (accent && activeThemePreset != AppThemePreset.OBSIDIAN) NavyDeep else Color.White,
                modifier = Modifier.size((sizeDp * 0.54f).dp)
            )
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
