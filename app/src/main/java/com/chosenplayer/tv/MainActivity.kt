package com.chosenplayer.tv

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.chosenplayer.tv.ui.ChosenPlayerAppRoot
import com.chosenplayer.tv.ui.theme.ChosenPlayerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, true)

        viewModel.onRequestPip = { enterPipIfSupported() }

        setContent {
            val state by viewModel.ui.collectAsState()
            val layoutDir = if (state.language == "he") LayoutDirection.Rtl else LayoutDirection.Ltr

            LaunchedEffect(state.isFullscreen) {
                applySystemBars(immersive = state.isFullscreen)
                requestedOrientation = if (state.isFullscreen) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }

            BackHandler(enabled = true) {
                when {
                    state.showQrPairingDialog -> viewModel.closeQrPairingDialog()
                    state.showThemesDialog -> viewModel.closeThemesDialog()
                    state.showManageGroupsDialog -> viewModel.closeManageGroupsDialog()
                    state.showServerDialog -> viewModel.closeServerDialog()
                    state.showSubtitlesDialog -> viewModel.closeSubtitlesDialog()
                    state.showCatchupDialog -> viewModel.closeCatchupDialog()
                    state.vodDetailsItem != null -> viewModel.closeVodDetails()
                    state.seriesDetailsItem != null -> viewModel.closeSeriesDetails()
                    state.contextMenuChannel != null -> viewModel.closeChannelContextMenu()
                    state.assignEpgChannel != null -> viewModel.closeAssignEpgDialog()
                    state.epgGridProgramAction != null -> viewModel.closeEpgProgramAction()
                    state.showPinDialog -> viewModel.closePinDialog()
                    state.isFullscreen -> viewModel.setFullscreen(false)
                    state.showExitDialog -> viewModel.dismissExitDialog()
                    state.section != MainSection.HOME && state.section != MainSection.LIVE_TV -> viewModel.setSection(MainSection.HOME)
                    else -> viewModel.requestExitDialog()
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                ChosenPlayerTheme(themeId = state.themeId) {
                    ChosenPlayerAppRoot(
                        vm = viewModel,
                        onConfirmExit = { finish() },
                        onToggleOrientation = { toggleManualOrientation() }
                    )
                }
            }
        }
    }

    private fun applySystemBars(immersive: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (immersive) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun toggleManualOrientation() {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (viewModel.ui.value.isFullscreen && viewModel.player.state.value.isPlaying) {
            enterPipIfSupported()
        }
    }

    override fun onStop() {
        super.onStop()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !isInPictureInPictureMode) {
            viewModel.player.exoPlayer.pause()
        }
    }
}
