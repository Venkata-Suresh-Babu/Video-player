package com.example

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.ui.AppViewModelFactory
import com.example.ui.library.FolderScreen
import com.example.ui.library.HomeScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.player.PlayerScreen
import com.example.ui.player.PlayerViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.VideoPlayerTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
data class FolderRoute(
    val treeUri: String,
    val folderName: String
)

@Serializable
object SettingsRoute

@Serializable
data class PlayerRoute(
    val videoUri: String,
    val queueUris: List<String>
)

class MainActivity : ComponentActivity() {

    private var isInPipMode by mutableStateOf(false)
    private var pipSettingEnabled by mutableStateOf(false)
    private var pipEnabledForCurrentScreen by mutableStateOf(false)
    private var pipAspectRatio by mutableStateOf(16f / 9f)
    private var pipIsPlaying by mutableStateOf(false)
    private var pipSourceRect by mutableStateOf<Rect?>(null)
    private var pipTogglePlayCallback: (() -> Unit)? = null
    private var incomingVideoUri by mutableStateOf<String?>(null)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_PIP_TOGGLE_PLAY) {
                pipTogglePlayCallback?.invoke()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter(ACTION_PIP_TOGGLE_PLAY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        handleViewIntent(intent)

        val app = application as VideoPlayerApp
        val viewModelFactory = AppViewModelFactory(applicationContext, app.repository)

        setContent {
            val prefs by app.repository.preferences.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            LaunchedEffect(prefs.pipEnabled) {
                pipSettingEnabled = prefs.pipEnabled
                if (!prefs.pipEnabled) {
                    pipEnabledForCurrentScreen = false
                    updatePipParams(autoEnter = false)
                }
            }

            LaunchedEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val navController = rememberNavController()
            val libraryViewModel: LibraryViewModel = viewModel(factory = viewModelFactory)

            LaunchedEffect(incomingVideoUri) {
                val externalUri = incomingVideoUri ?: return@LaunchedEffect
                incomingVideoUri = null
                val record = app.repository.openDirectVideo(Uri.parse(externalUri))
                val targetUri = record?.uriString ?: externalUri
                navController.navigate(
                    PlayerRoute(videoUri = targetUri, queueUris = listOf(targetUri))
                )
            }

            VideoPlayerTheme(darkTheme = isDarkTheme) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute
                ) {
                    composable<HomeRoute> {
                        pipEnabledForCurrentScreen = false
                        pipSourceRect = null
                        updatePipParams(autoEnter = false)
                        HomeScreen(
                            viewModel = libraryViewModel,
                            onPlayVideo = { video, queue ->
                                navController.navigate(
                                    PlayerRoute(
                                        videoUri = video.uriString,
                                        queueUris = queue.map { it.uriString }
                                    )
                                )
                            },
                            onOpenFolder = { folder ->
                                navController.navigate(
                                    FolderRoute(
                                        treeUri = folder.treeUri,
                                        folderName = folder.displayName
                                    )
                                )
                            },
                            onOpenSettings = {
                                navController.navigate(SettingsRoute)
                            }
                        )
                    }

                    composable<FolderRoute> { backStackEntry ->
                        pipEnabledForCurrentScreen = false
                        pipSourceRect = null
                        updatePipParams(autoEnter = false)
                        val route = backStackEntry.toRoute<FolderRoute>()
                        FolderScreen(
                            folderUri = route.treeUri,
                            folderName = route.folderName,
                            viewModel = libraryViewModel,
                            onBack = { navController.popBackStack() },
                            onPlayVideo = { video, queue ->
                                navController.navigate(
                                    PlayerRoute(
                                        videoUri = video.uriString,
                                        queueUris = queue.map { it.uriString }
                                    )
                                )
                            }
                        )
                    }

                    composable<SettingsRoute> {
                        pipEnabledForCurrentScreen = false
                        pipSourceRect = null
                        updatePipParams(autoEnter = false)
                        val settingsViewModel: SettingsViewModel = viewModel(factory = viewModelFactory)
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<PlayerRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<PlayerRoute>()
                        val playerViewModel: PlayerViewModel = viewModel(factory = viewModelFactory)
                        pipEnabledForCurrentScreen = prefs.pipEnabled
                        pipTogglePlayCallback = { playerViewModel.togglePlayPause() }

                        PlayerScreen(
                            videoUri = route.videoUri,
                            queueUris = route.queueUris,
                            viewModel = playerViewModel,
                            isInPipMode = isInPipMode,
                            onPipStateConfig = { ratio, playing, sourceRect ->
                                pipAspectRatio = ratio
                                pipIsPlaying = playing
                                pipSourceRect = sourceRect
                                updatePipParams(autoEnter = playing && prefs.pipEnabled)
                            },
                            onRequestPip = { ratio ->
                                if (prefs.pipEnabled) {
                                    pipAspectRatio = ratio
                                    enterPictureInPicture()
                                }
                            },
                            onBack = {
                                pipEnabledForCurrentScreen = false
                                pipTogglePlayCallback = null
                                pipSourceRect = null
                                updatePipParams(autoEnter = false)
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                lifecycleScope.launch {
                    incomingVideoUri = uri.toString()
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            pipSettingEnabled &&
            pipEnabledForCurrentScreen &&
            pipIsPlaying
        ) {
            enterPictureInPicture()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun buildPipParams(autoEnter: Boolean): PictureInPictureParams {
        val ratio = pipAspectRatio.coerceIn(0.45f, 2.39f)
        val width = 1000
        val height = (width / ratio).toInt().coerceIn(420, 2200)
        val actionIntent = PendingIntent.getBroadcast(
            this,
            0,
            Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val iconRes = if (pipIsPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val title = if (pipIsPlaying) "Pause" else "Play"
        val remoteAction = RemoteAction(
            Icon.createWithResource(this, iconRes),
            title,
            title,
            actionIntent
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(width, height))
            .setActions(listOf(remoteAction))

        pipSourceRect?.takeIf { !it.isEmpty }?.let { rect ->
            builder.setSourceRectHint(rect)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter && pipSettingEnabled && pipEnabledForCurrentScreen)
        }
        return builder.build()
    }

    private fun updatePipParams(autoEnter: Boolean) {
        runCatching {
            setPictureInPictureParams(buildPipParams(autoEnter))
        }
    }

    private fun enterPictureInPicture() {
        if (!pipSettingEnabled) return
        runCatching {
            enterPictureInPictureMode(buildPipParams(autoEnter = pipIsPlaying))
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PIP_TOGGLE_PLAY = "com.example.ACTION_PIP_TOGGLE_PLAY"
    }
}
