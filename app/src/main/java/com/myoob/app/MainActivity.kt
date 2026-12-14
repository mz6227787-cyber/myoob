package com.myoob.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class DownloadedMedia(
    val id: String,
    val title: String,
    val filePath: String,
    val isAudio: Boolean,
    val qualityLabel: String,
    val sizeMb: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = Color(0xFF2EC4B6),
                        onPrimary = Color(0xFF0B1F1D),
                        background = Color(0xFF12141A),
                        onBackground = Color(0xFFF2F4F8),
                        surface = Color(0xFF1C2029),
                        onSurface = Color(0xFFF2F4F8)
                    )
                ) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableIntStateOf(0) }
    val labels = listOf("البحث", "الرئيسية", "التنزيلات")

    var draftLink by remember { mutableStateOf("") }
    var draftTitle by remember { mutableStateOf("") }
    var draftAudioOnly by remember { mutableStateOf(false) }
    var draftQuality by remember { mutableStateOf("720p") }
    var availableOptions by remember { mutableStateOf<List<StreamOption>>(emptyList()) }

    val downloads = remember { mutableStateListOf<DownloadedMedia>() }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var activeVideoUri by remember { mutableStateOf<Uri?>(null) }
    var activeVideoTitle by remember { mutableStateOf("") }
    var currentAudioTitle by remember { mutableStateOf<String?>(null) }
    var currentAudioQuality by remember { mutableStateOf("320kbps") }
    var isAudioPlaying by remember { mutableStateOf(false) }
    var audioProgress by remember { mutableFloatStateOf(0f) }

    val audioPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    isAudioPlaying = isPlaying
                }
            })
        }
    }

    LaunchedEffect(currentAudioTitle, isAudioPlaying) {
        while (isAudioPlaying && currentAudioTitle != null) {
            val dur = audioPlayer.duration
            if (dur > 0) {
                audioProgress = (audioPlayer.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            delay(400)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            audioPlayer.release()
        }
    }

    fun playMedia(uri: Uri, title: String, isAudio: Boolean, qualityLabel: String) {
        if (isAudio) {
            audioPlayer.stop()
            audioPlayer.setMediaItem(MediaItem.fromUri(uri))
            audioPlayer.prepare()
            audioPlayer.play()
            currentAudioTitle = title
            currentAudioQuality = qualityLabel
            isAudioPlaying = true
        } else {
            audioPlayer.pause()
            isAudioPlaying = false
            activeVideoTitle = title
            activeVideoUri = uri
        }
    }

    LaunchedEffect(Unit) {
        downloads.clear()
        downloads.addAll(loadSavedFiles())
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                if (currentAudioTitle != null) {
                    MusicMiniPlayerBar(
                        title = currentAudioTitle!!,
                        qualityLabel = currentAudioQuality,
                        isPlaying = isAudioPlaying,
                        progress = audioProgress,
                        onTogglePlay = {
                            if (audioPlayer.isPlaying) audioPlayer.pause() else audioPlayer.play()
                        },
                        onSeek = { nextFraction ->
                            val dur = audioPlayer.duration
                            if (dur > 0) {
                                audioPlayer.seekTo((dur * nextFraction).toLong())
                                audioProgress = nextFraction
                            }
                        },
                        onClose = {
                            audioPlayer.stop()
                            currentAudioTitle = null
                            isAudioPlaying = false
                            audioProgress = 0f
                        }
                    )
                }
                NavigationBar {
                    labels.forEachIndexed { index, label ->
                        
