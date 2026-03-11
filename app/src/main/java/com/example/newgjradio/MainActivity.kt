package com.example.newgjradio

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.newgjradio.ui.theme.NewgjradioTheme
import com.google.accompanist.systemuicontroller.rememberSystemUiController
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.JavaNetCookieJar
import okhttp3.OkHttpClient
import java.io.InputStream
import java.net.CookieManager
import java.net.CookiePolicy
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

// Data models to match the nested JSON structure
data class RadioCategory(val name: String, val samples: List<RadioStation>)
data class RadioStation(val name: String, val uri: String, val image: String? = null, val isFavorite: Boolean = false)

// Decryption function
fun decrypt(inputStream: InputStream): String {
    val key = BuildConfig.AES_KEY.toByteArray()
    val iv = BuildConfig.AES_IV.toByteArray()
    val encryptedData = inputStream.readBytes()

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    val keySpec = SecretKeySpec(key, "AES")
    val gcmParameterSpec = GCMParameterSpec(128, iv)

    cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmParameterSpec)
    val decryptedData = cipher.doFinal(encryptedData)

    return String(decryptedData, Charsets.UTF_8)
}

class MainActivity : ComponentActivity() {
    private var mediaSession: MediaSession? = null
    override fun onStart() {
        super.onStart()
        val player = (application as? RadioApp)?.player
        if (player != null && mediaSession == null) {
            mediaSession = MediaSession.Builder(this, player).build()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NewgjradioTheme {
                MainScreen()
            }
        }
    }

    override fun onStop() {
        mediaSession?.release()
        mediaSession = null
        super.onStop()
    }
}

// A simple Application class to hold the ExoPlayer instance
class RadioApp : android.app.Application() {
    lateinit var player: ExoPlayer
    override fun onCreate() {
        super.onCreate()
        initializePlayer()
    }

    private fun initializePlayer() {
        // Create a CookieManager to handle cookies
        val cookieManager = CookieManager()
        cookieManager.setCookiePolicy(CookiePolicy.ACCEPT_ALL)

        // Create an OkHttpClient that uses the CookieManager and has sensible timeouts
        val okHttpClient = OkHttpClient.Builder()
            .cookieJar(JavaNetCookieJar(cookieManager))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        // Create a data source factory that uses the OkHttpClient
        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36")

        // Create a media source factory with the new data source factory
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Disable text tracks (subtitles)
        val trackSelector = DefaultTrackSelector(this).apply {
            setParameters(buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true))
        }

        // Build ExoPlayer with wake mode, unified factory, and track selector
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setTrackSelector(trackSelector)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val prefs = remember { context.getSharedPreferences("gjradio_prefs", Context.MODE_PRIVATE) }

    var radioStations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var currentStationName by remember { mutableStateOf("") }
    var currentStationImage by remember { mutableStateOf<String?>(null) }
    var currentStationIndex by remember { mutableStateOf(0) }
    var isVideoAvailable by remember { mutableStateOf(false) }
    var sleepTimeRemaining by remember { mutableStateOf(0L) }
    var isTimerRunning by remember { mutableStateOf(false) }
    var showVolumeControl by remember { mutableStateOf(false) }
    var playerVolume by remember { mutableStateOf(1f) }
    var hideVolumeJob by remember { mutableStateOf<Job?>(null) }
    var hideLockIconJob by remember { mutableStateOf<Job?>(null) }
    var hideControlsJob by remember { mutableStateOf<Job?>(null) }
    var isLocked by remember { mutableStateOf(false) }
    var showLockIcon by remember { mutableStateOf(true) }
    var showControls by remember { mutableStateOf(true) }
    var resizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var isPlaying by remember { mutableStateOf(false) }

    val exoPlayer: ExoPlayer = remember {
        (context.applicationContext as RadioApp).player.apply {
            // Explicitly disable text tracks on the instance as well
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
    }
    
    fun startLockIconHideTimer() {
        hideLockIconJob?.cancel()
        hideLockIconJob = scope.launch {
            delay(3000) // 3 seconds
            showLockIcon = false
        }
    }

    fun handleInteraction() {
        // General controls for video
        hideControlsJob?.cancel()
        showControls = true
        if (isVideoAvailable) {
            hideControlsJob = scope.launch {
                delay(3000)
                showControls = false
            }
        }

        // Specific logic for lock icon
        if (isLocked) {
            showLockIcon = true
            startLockIconHideTimer()
        }
    }

    LaunchedEffect(exoPlayer) { // Apply settings once exoPlayer is available
        exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
    }

    LaunchedEffect(isVideoAvailable) {
        handleInteraction()
    }

    fun startVolumeHideTimer() {
        hideVolumeJob?.cancel()
        hideVolumeJob = scope.launch {
            delay(5000)
            showVolumeControl = false
        }
    }

    fun toggleFavorite(stationName: String) {
        val updatedStations = radioStations.map {
            if (it.name == stationName) it.copy(isFavorite = !it.isFavorite) else it
        }
        radioStations = updatedStations
        prefs.edit().putStringSet("favorite_stations", updatedStations.filter { it.isFavorite }.map { it.name }.toSet()).apply()
    }

    fun toggleLock() {
        val newLockState = !isLocked
        isLocked = newLockState
        if (newLockState) {
            showLockIcon = true
            startLockIconHideTimer()
        } else {
            showLockIcon = true
            hideLockIconJob?.cancel()
        }
    }

    fun seekToNextWithWrap() {
        if (radioStations.isEmpty()) return
        val nextIndex = (exoPlayer.currentMediaItemIndex + 1) % radioStations.size
        exoPlayer.seekTo(nextIndex, C.TIME_UNSET)
    }

    fun seekToPreviousWithWrap() {
        if (radioStations.isEmpty()) return
        val prevIndex = (exoPlayer.currentMediaItemIndex - 1 + radioStations.size) % radioStations.size
        exoPlayer.seekTo(prevIndex, C.TIME_UNSET)
    }

    LaunchedEffect(isTimerRunning, sleepTimeRemaining) {
        if (isTimerRunning && sleepTimeRemaining > 0) {
            delay(1000)
            sleepTimeRemaining--
        } else if (isTimerRunning && sleepTimeRemaining <= 0) {
            isTimerRunning = false
            exoPlayer.stop()
            (context as? Activity)?.finish()
        }
    }

    DisposableEffect(exoPlayer) {
        playerVolume = exoPlayer.volume
        val stationsFromJson: List<RadioStation> = try {
            // --- START of manual switching block ---
            // To load plain JSON for debugging, use this line:
             val jsonString = context.assets.open("media.exolist.json").bufferedReader().use { it.readText() }

            // To load the encrypted file for release, comment the line above and uncomment the line below:
         //    val jsonString = context.assets.open("media.exolist.encrypted").use { decrypt(it) }
            // --- END of manual switching block ---

            val listType = object : TypeToken<List<RadioCategory>>() {}.type
            Gson().fromJson<List<RadioCategory>>(jsonString, listType).firstOrNull()?.samples ?: emptyList()
        } catch (e: Exception) {
            Log.e("MainScreen", "Error reading or parsing JSON", e)
            emptyList()
        }
        val allStationNames = stationsFromJson.map { it.name }.toSet()

        val finalFavoriteNames: Set<String>
        if (prefs.getBoolean("is_first_launch", true) && stationsFromJson.isNotEmpty()) {
            finalFavoriteNames = stationsFromJson.filter { it.isFavorite }.map { it.name }.toSet()
            prefs.edit()
                .putBoolean("is_first_launch", false)
                .putStringSet("favorite_stations", finalFavoriteNames)
                .apply()
        } else {
            val savedFavorites = prefs.getStringSet("favorite_stations", emptySet()) ?: emptySet()
            finalFavoriteNames = savedFavorites.intersect(allStationNames)
            if (finalFavoriteNames.size != savedFavorites.size) {
                prefs.edit().putStringSet("favorite_stations", finalFavoriteNames).apply()
            }
        }
        radioStations = stationsFromJson.map { it.copy(isFavorite = it.name in finalFavoriteNames) }

        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                scope.launch {
                    Toast.makeText(context, "Playback interrupted. Retrying...", Toast.LENGTH_SHORT).show()
                    delay(5000)
                    exoPlayer.prepare()
                    exoPlayer.play()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                isVideoAvailable = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val station = radioStations.find { it.uri == mediaItem?.localConfiguration?.uri?.toString() }
                currentStationName = station?.name ?: ""
                currentStationImage = station?.image
                currentStationIndex = exoPlayer.currentMediaItemIndex
                station?.name?.let { prefs.edit().putString("last_played_station_name", it).apply() }
                exoPlayer.play()
            }

            override fun onVolumeChanged(volume: Float) {
                playerVolume = volume
            }

            override fun onIsPlayingChanged(b: Boolean) {
                isPlaying = b
            }
        }
        exoPlayer.addListener(listener)

        if (radioStations.isNotEmpty() && exoPlayer.mediaItemCount == 0) {
            val lastPlayedName = prefs.getString("last_played_station_name", null)
            val startIndex = if (lastPlayedName != null && lastPlayedName in allStationNames) {
                radioStations.indexOfFirst { it.name == lastPlayedName }.coerceAtLeast(0)
            } else {
                if (lastPlayedName != null) prefs.edit().remove("last_played_station_name").apply()
                0
            }
            currentStationName = radioStations[startIndex].name
            currentStationImage = radioStations[startIndex].image
            currentStationIndex = startIndex

            val mediaItems = radioStations.map { station ->
                val metadataBuilder = MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist("Live Radio")

                station.image?.let { imageName ->
                    val resId = context.resources.getIdentifier(imageName, "drawable", context.packageName)
                    if (resId != 0) {
                        val artworkUri = Uri.parse("android.resource://${context.packageName}/$resId")
                        metadataBuilder.setArtworkUri(artworkUri)
                    }
                }

                MediaItem.Builder()
                    .setUri(station.uri)
                    .setMediaMetadata(metadataBuilder.build())
                    .build()
            }

            exoPlayer.setMediaItems(mediaItems, startIndex, C.TIME_UNSET)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }

        onDispose {
            hideVolumeJob?.cancel()
            exoPlayer.removeListener(listener)
            // Player is now managed by Application lifecycle, so we don't release it here.
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ModalNavigationDrawer(drawerState = drawerState, gesturesEnabled = drawerState.isOpen, modifier = Modifier.fillMaxSize().focusRequester(focusRequester).focusable().onKeyEvent { keyEvent ->
        if (showVolumeControl) {
            if (keyEvent.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        exoPlayer.volume = (exoPlayer.volume + 0.1f).coerceIn(0f, 1f)
                        startVolumeHideTimer()
                        return@onKeyEvent true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        exoPlayer.volume = (exoPlayer.volume - 0.1f).coerceIn(0f, 1f)
                        startVolumeHideTimer()
                        return@onKeyEvent true
                    }
                }
            }
        }
        if (keyEvent.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) {
            when (keyEvent.nativeKeyEvent.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (isLocked) return@onKeyEvent true
                    val videoStartIndex = 123
                    if (radioStations.size > videoStartIndex) {
                        val videoChannelCount = radioStations.size - videoStartIndex
                        val randomVideoIndex = videoStartIndex + Random.nextInt(videoChannelCount)
                        exoPlayer.seekTo(randomVideoIndex, C.TIME_UNSET)
                    } else {
                        Toast.makeText(context, "No video channels available", Toast.LENGTH_SHORT).show()
                    }
                    return@onKeyEvent true
                }
                KeyEvent.KEYCODE_R -> {
                    if (isLocked) return@onKeyEvent true
                    if (radioStations.isNotEmpty()) {
                        exoPlayer.seekTo(Random.nextInt(radioStations.size), C.TIME_UNSET)
                    } else {
                        Toast.makeText(context, "No channels to shuffle", Toast.LENGTH_SHORT).show()
                    }
                    return@onKeyEvent true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_N -> {
                    if(isLocked) return@onKeyEvent true
                    seekToNextWithWrap()
                    return@onKeyEvent true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_P -> {
                    if(isLocked) return@onKeyEvent true
                    seekToPreviousWithWrap()
                    return@onKeyEvent true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if(isLocked) return@onKeyEvent true
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    return@onKeyEvent true
                }
            }
        }
        false
    }, drawerContent = {
        StationList(
            stations = radioStations,
            currentStationName = currentStationName,
            onStationClick = { station ->
                exoPlayer.seekTo(radioStations.indexOf(station), C.TIME_UNSET)
            },
            onHeaderClick = {
                val videoStartIndex = 123
                if (radioStations.size > videoStartIndex) {
                    val videoChannelCount = radioStations.size - videoStartIndex
                    val randomVideoIndex = videoStartIndex + Random.nextInt(videoChannelCount)
                    exoPlayer.seekTo(randomVideoIndex, C.TIME_UNSET)
                } else {
                    Toast.makeText(context, "No video channels available", Toast.LENGTH_SHORT).show()
                }
            },
            onToggleFavorite = { toggleFavorite(it) }
        )
    }) {
        Box(modifier = Modifier.fillMaxSize()) {
            val currentStation = radioStations.find { it.name == currentStationName }
            PlayerScreen(
                exoPlayer = exoPlayer,
                currentStationName = currentStationName,
                currentStationImage = currentStationImage,
                currentStationIndex = currentStationIndex,
                isVideoAvailable = isVideoAvailable,
                isCurrentFavorite = currentStation?.isFavorite ?: false,
                sleepTimeRemaining = sleepTimeRemaining,
                isTimerRunning = isTimerRunning,
                playerVolume = playerVolume,
                showVolumeControl = showVolumeControl,
                isLocked = isLocked,
                showLockIcon = showLockIcon,
                showControls = showControls,
                resizeMode = resizeMode,
                isPlaying = isPlaying,
                onVolumeChange = { newVolume ->
                    exoPlayer.volume = newVolume
                    startVolumeHideTimer()
                },
                onToggleVolumeControl = {
                    showVolumeControl = !showVolumeControl
                    if (showVolumeControl) startVolumeHideTimer()
                },
                onToggleResizeMode = {
                    resizeMode = when (resizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                onShuffleClick = {
                    val favoriteStations = radioStations.filter { it.isFavorite }
                    if (favoriteStations.isNotEmpty()) {
                        exoPlayer.seekTo(radioStations.indexOf(favoriteStations.random()), C.TIME_UNSET)
                    } else {
                        Toast.makeText(context, "No favorite stations to shuffle", Toast.LENGTH_SHORT).show()
                    }
                },
                onShuffleAllClick = {
                    if (radioStations.isNotEmpty()) {
                        exoPlayer.seekTo(Random.nextInt(radioStations.size), C.TIME_UNSET)
                    } else {
                        Toast.makeText(context, "No channels to shuffle", Toast.LENGTH_SHORT).show()
                    }
                },
                onSetSleepTimer = { 
                    sleepTimeRemaining = it
                    isTimerRunning = true
                },
                onCancelSleepTimer = {
                    sleepTimeRemaining = 0
                    isTimerRunning = false
                },
                onPlayPauseClick = {
                    if(exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    handleInteraction()
                },
                onPreviousClick = {
                     seekToPreviousWithWrap()
                     handleInteraction()
                },
                onNextClick = {
                    seekToNextWithWrap()
                    handleInteraction()
                },
                onToggleFavorite = { toggleFavorite(currentStationName) },
                onToggleLock = { toggleLock() },
                onInteraction = { handleInteraction() }
            )

            val configuration = LocalConfiguration.current
            val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

            if (drawerState.isClosed && !isLocked && showControls) {
                IconButton(
                    onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = if (isPortrait) 30.dp else 30.dp)
                        .background(Color.Black.copy(alpha = 0.3f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = "Open menu",
                        tint = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationList(stations: List<RadioStation>, currentStationName: String, onStationClick: (RadioStation) -> Unit, onHeaderClick: () -> Unit, onToggleFavorite: (String) -> Unit) {
    val lazyListState = rememberLazyListState()
    LaunchedEffect(currentStationName) {
        stations.indexOfFirst { it.name == currentStationName }.takeIf { it != -1 }?.let { lazyListState.animateScrollToItem(it) }
    }
    ModalDrawerSheet(modifier = Modifier.width(270.dp)) { 
        Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onHeaderClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text("Generalist Jarod", fontSize = 24.sp, maxLines = 1)
        }
        HorizontalDivider()
        LazyColumn(state = lazyListState) {
            items(stations) { station ->
                val isPlaying = station.name == currentStationName
                ListItem(headlineContent = { Text(station.name, fontSize = 14.sp, maxLines = 1) }, colors = if (isPlaying) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.primaryContainer) else ListItemDefaults.colors(), leadingContent = {
                    station.image?.let { LocalContext.current.resources.getIdentifier(it, "drawable", LocalContext.current.packageName).takeIf { id -> id != 0 }?.let { resId ->
                        Image(painter = painterResource(resId), contentDescription = "${station.name} logo", contentScale = ContentScale.Crop, modifier = Modifier.size(24.dp).clip(CircleShape))
                    } }
                }, trailingContent = {
                    IconButton(onClick = { onToggleFavorite(station.name) }) {
                        Icon(imageVector = if (station.isFavorite) Icons.Filled.Favorite else Icons.Default.FavoriteBorder, contentDescription = "Favorite", tint = if (station.isFavorite) Color.Red else Color.Gray)
                    }
                }, modifier = Modifier.clickable { onStationClick(station) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    exoPlayer: Player,
    currentStationName: String,
    currentStationImage: String?,
    currentStationIndex: Int,
    isVideoAvailable: Boolean,
    isCurrentFavorite: Boolean,
    sleepTimeRemaining: Long,
    isTimerRunning: Boolean,
    playerVolume: Float,
    showVolumeControl: Boolean,
    isLocked: Boolean,
    showLockIcon: Boolean,
    showControls: Boolean,
    resizeMode: Int,
    isPlaying: Boolean,
    onVolumeChange: (Float) -> Unit,
    onToggleVolumeControl: () -> Unit,
    onToggleResizeMode: () -> Unit,
    onShuffleClick: () -> Unit,
    onShuffleAllClick: () -> Unit,
    onSetSleepTimer: (Long) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleLock: () -> Unit,
    onInteraction: () -> Unit
) {
    val systemUiController = rememberSystemUiController()
    val useDarkIcons = false // You can change this based on your theme

    DisposableEffect(systemUiController, useDarkIcons) {
        systemUiController.setSystemBarsColor(
            color = Color.Transparent,
            darkIcons = useDarkIcons
        )
        systemUiController.isSystemBarsVisible = false

        onDispose {
            systemUiController.isSystemBarsVisible = true
        }
    }

    var showSleepMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onInteraction() }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setBackgroundColor(android.graphics.Color.BLACK)
                    subtitleView?.visibility = View.GONE
                }
            },
            update = { playerView ->
                playerView.resizeMode = resizeMode
            }, 
            modifier = Modifier.fillMaxSize()
        )

        if (!isVideoAvailable && !isLocked) {
            currentStationImage?.let { imageName ->
                val imageResId = remember(imageName) {
                    context.resources.getIdentifier(imageName, "drawable", context.packageName)
                }
                if (imageResId != 0) {
                    Image(
                        painter = painterResource(id = imageResId),
                        contentDescription = "$currentStationName logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .align(Alignment.Center)
                    )
                }
            }
        }
        
        if (showControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = if (isPortrait) 20.dp else 24.dp, end = if (isPortrait) 20.dp else 32.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Left Part: Image and Station Name
                if (!isLocked) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(end = 16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically){
                            Text(
                                text = "(${currentStationIndex + 1}) $currentStationName",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                             IconButton(onClick = onToggleFavorite) {
                                Icon(imageVector = if (isCurrentFavorite) Icons.Filled.Favorite else Icons.Default.FavoriteBorder, contentDescription = "Favorite", tint = if (isCurrentFavorite) Color.Red else Color.White.copy(alpha = 0.7f))
                            }
                        }
                    }
                }

                // Right Part: Buttons
                Column(horizontalAlignment = Alignment.End) {
                    if (!isLocked || showLockIcon) {
                        IconButton(onClick = onToggleLock) {
                            Icon(imageVector = if (isLocked) Icons.Filled.Lock else Icons.Default.LockOpen, contentDescription = "Lock", tint = Color.Blue)
                        }
                    }

                    if (!isLocked) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isTimerRunning) {
                                Text(
                                    text = "%02d:%02d:%02d".format(
                                        sleepTimeRemaining / 3600,
                                        (sleepTimeRemaining % 3600) / 60,
                                        sleepTimeRemaining % 60
                                    ),
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                            Box {
                                IconButton(onClick = { showSleepMenu = true }) {
                                    Icon(
                                        Icons.Default.NightsStay,
                                        contentDescription = "Sleep Timer",
                                        tint = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSleepMenu,
                                    onDismissRequest = { showSleepMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("15 minutes") },
                                        onClick = { onSetSleepTimer(15 * 60L); showSleepMenu = false })
                                    DropdownMenuItem(
                                        text = { Text("30 minutes") },
                                        onClick = { onSetSleepTimer(30 * 60L); showSleepMenu = false })
                                    DropdownMenuItem(
                                        text = { Text("60 minutes") },
                                        onClick = { onSetSleepTimer(60 * 60L); showSleepMenu = false })
                                    if (isTimerRunning) {
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Cancel Timer") },
                                            onClick = { onCancelSleepTimer(); showSleepMenu = false })
                                    }
                                }
                            }
                        }

                        IconButton(onClick = onToggleResizeMode, enabled = isVideoAvailable) {
                            Icon(
                                Icons.Filled.AspectRatio,
                                contentDescription = "Aspect Ratio",
                                tint = Color.White.copy(alpha = 0.7f)
                            )
                        }
                        IconButton(onClick = onToggleVolumeControl) {
                            Icon(
                                Icons.Default.VolumeUp,
                                contentDescription = "Volume",
                                tint = Color.White.copy(alpha = 0.7f)
                            )
                        }
                        if (showVolumeControl) {
                            Slider(
                                value = playerVolume,
                                onValueChange = onVolumeChange,
                                modifier = Modifier.width(120.dp)
                            )
                        }
                        IconButton(onClick = onShuffleClick) {
                            Icon(
                                Icons.Default.Shuffle,
                                contentDescription = "Shuffle Favorites",
                                tint = Color.Red
                            )
                        }
                        IconButton(onClick = onShuffleAllClick) {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = "Shuffle All",
                                tint = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
            if (!isLocked) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(top = 8.dp, bottom = if (isPortrait) 240.dp else 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPreviousClick) {
                        Icon(
                            Icons.Default.SkipPrevious, 
                            contentDescription = "Previous", 
                            tint = Color.Gray, 
                            modifier = Modifier.size(56.dp)
                        )
                    }
                    IconButton(onClick = onPlayPauseClick) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Gray,
                            modifier = Modifier.size(72.dp)
                        )
                    }
                    IconButton(onClick = onNextClick) {
                        Icon(
                            Icons.Default.SkipNext, 
                            contentDescription = "Next", 
                            tint = Color.Gray, 
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }
            }
        }
    }
}
