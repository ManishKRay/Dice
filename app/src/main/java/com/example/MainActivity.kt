package com.example

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.DiceBotApp
import com.example.ui.theme.DiceBotTheme
import com.example.viewmodel.DiceBotViewModel

class MainActivity : FragmentActivity() {

    private val viewModel: DiceBotViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isDark = settings.isDarkMode
            val anyRunning = uiState.auto.isRunning || uiState.bot.isRunning || uiState.script.isRunning
            val isAmoledFullscreen = uiState.isAmoledSaverActive && !uiState.isAppLocked
            val shouldKeepScreenOn = (settings.keepScreenAwake && anyRunning) || uiState.isAmoledSaverActive

            LaunchedEffect(isDark, isAmoledFullscreen) {
                if (isAmoledFullscreen) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.BLACK),
                        navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
                    )
                    applyImmersiveFullscreen(true)
                } else {
                    if (isDark) {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        )
                    } else {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        )
                    }
                    applyImmersiveFullscreen(false)
                }
            }

            LaunchedEffect(shouldKeepScreenOn) {
                applyKeepScreenOn(shouldKeepScreenOn)
            }

            DiceBotTheme(darkTheme = isDark) {
                DiceBotApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val state = viewModel.uiState.value
        val settings = viewModel.settings.value
        val anyRunning = state.auto.isRunning || state.bot.isRunning || state.script.isRunning
        applyKeepScreenOn((settings.keepScreenAwake && anyRunning) || state.isAmoledSaverActive)
        if (state.isAmoledSaverActive && !state.isAppLocked) {
            applyImmersiveFullscreen(true)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val state = viewModel.uiState.value
            val settings = viewModel.settings.value
            val anyRunning = state.auto.isRunning || state.bot.isRunning || state.script.isRunning
            applyKeepScreenOn((settings.keepScreenAwake && anyRunning) || state.isAmoledSaverActive)
            if (state.isAmoledSaverActive && !state.isAppLocked) {
                applyImmersiveFullscreen(true)
            }
        }
    }

    private fun applyKeepScreenOn(keepOn: Boolean) {
        if (keepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        window.decorView.keepScreenOn = keepOn
    }

    private fun applyImmersiveFullscreen(enable: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enable) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onStop() {
        viewModel.flushPersistedPlayState()
        super.onStop()
    }
}
