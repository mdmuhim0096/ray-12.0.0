package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.app.CutFrameApplication
import com.example.app.CutFrameNavHost
import com.example.app.PendingSharePayload
import com.example.app.RayPreloaderScreen
import com.example.core.designsystem.CutFrameTheme
import com.example.core.model.MediaType
import com.example.core.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.engine.media.MediaUrlResolver

class MainActivity : ComponentActivity() {

    private val pendingShareState = mutableStateOf<PendingSharePayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val container = (application as CutFrameApplication).container

        setContent {
            val preferences by container.preferencesRepository.userPreferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())

            var showPreloader by rememberSaveable { mutableStateOf(true) }
            val pendingShare by pendingShareState

            val isDark = when (preferences.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }

            CutFrameTheme(themeMode = preferences.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CutFrameNavHost(
                        container = container,
                        pendingShare = pendingShare,
                        onConsumePendingShare = { pendingShareState.value = null }
                    )

                    AnimatedVisibility(
                        visible = showPreloader,
                        enter = fadeIn(animationSpec = tween(150)),
                        exit = fadeOut(animationSpec = tween(350))
                    ) {
                        RayPreloaderScreen(
                            onFinished = { showPreloader = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mimeType = intent.type.orEmpty()
        if (mimeType.startsWith("text/")) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val normalized = MediaUrlResolver.normalizeUrlInput(sharedText) ?: sharedText.trim()
            if (normalized.isNotEmpty()) {
                pendingShareState.value = PendingSharePayload.SharedTextUrl(normalized)
            }
        } else if (mimeType.startsWith("video/") || mimeType.startsWith("audio/")) {
            val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (streamUri != null) {
                val type = if (mimeType.startsWith("audio/")) MediaType.AUDIO else MediaType.VIDEO
                pendingShareState.value = PendingSharePayload.SharedMediaUri(streamUri, type)
            }
        }
    }
}
