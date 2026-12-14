package com.myoob.app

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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
import okhttp3.OkHttpClient
import okhttp3.Request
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
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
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
    val labels = listOf("الرئيسية", "التنزيلات")

    val downloads = remember { mutableStateListOf<DownloadedMedia>() }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var activeVideoItem by remember { mutableStateOf<DownloadedMedia?>(null) }
    var currentAudioItem by remember { mutableStateOf<DownloadedMedia?>(null) }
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

    LaunchedEffect(currentAudioItem, isAudioPlaying) {
        while (isAudioPlaying && currentAudioItem != null) {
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

    fun playMedia(item: DownloadedMedia) {
        if (item.isAudio) {
            audioPlayer.stop()
            audioPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(item.filePath))))
            audioPlayer.prepare()
            audioPlayer.play()
            currentAudioItem = item
            isAudioPlaying = true
        } else {
            audioPlayer.pause()
            isAudioPlaying = false
            activeVideoItem = item
        }
    }

    LaunchedEffect(Unit) {
        val loaded = loadExistingMediaFiles(context)
        downloads.clear()
        downloads.addAll(loaded)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                if (currentAudioItem != null) {
                    MusicMiniPlayerBar(
                        item = currentAudioItem!!,
                        isPlaying = isAudioPlaying,
                        progress = audioProgress,
                        onTogglePlay = {
                            if (audioPlayer.isPlaying) {
                                audioPlayer.pause()
                            } else {
                                audioPlayer.play()
                            }
                        },
                        onSeek = { newFraction ->
                            val dur = audioPlayer.duration
                            if (dur > 0) {
                                audioPlayer.seekTo((dur * newFraction).toLong())
                                audioProgress = newFraction
                            }
                        },
                        onClose = {
                            audioPlayer.stop()
                            currentAudioItem = null
                            isAudioPlaying = false
                            audioProgress = 0f
                        }
                    )
                }
                NavigationBar {
                    labels.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (tab == 0) {
                HomeScreen(
                    isDownloading = isDownloading,
                    progress = downloadProgress,
                    statusMessage = statusMessage,
                    onStartDownload = { rawUrl, audioOnly, selectedQuality ->
                        val url = rawUrl.trim()
                        if (url.isEmpty()) {
                            statusMessage = "من فضلك الصق رابطاً أولاً."
                            return@HomeScreen
                        }
                        scope.launch {
                            isDownloading = true
                            downloadProgress = 0.05f
                            statusMessage = "جاري التحميل ($selectedQuality)..."
                            val result = downloadMediaFile(
                                url = url,
                                audioOnly = audioOnly,
                                qualityLabel = selectedQuality,
                                onProgress = { p -> downloadProgress = p }
                            )
                            isDownloading = false
                            result.onSuccess { savedItem ->
                                downloads.add(0, savedItem)
                                statusMessage = "تم التحميل وحفظ الملف: ${savedItem.title}"
                                tab = 1
                            }.onFailure { err ->
                                statusMessage = "تعذر التحميل المباشر: ${err.localizedMessage ?: "تحقق من الرابط"}"
                            }
                        }
                    }
                )
            } else {
                DownloadsScreen(
                    items = downloads,
                    currentPlayingId = if (isAudioPlaying) currentAudioItem?.id else null,
                    onPlayItem = { item -> playMedia(item) }
                )
            }

            if (activeVideoItem != null) {
                VideoPlayerDialog(
                    item = activeVideoItem!!,
                    onDismiss = { activeVideoItem = null }
                )
            }
        }
    }
}

@Composable
fun HomeScreen(
    isDownloading: Boolean,
    progress: Float,
    statusMessage: String?,
    onStartDownload: (url: String, audioOnly: Boolean, quality: String) -> Unit
) {
    var link by remember { mutableStateOf("") }
    var audioOnly by remember { mutableStateOf(false) }
    val videoQualities = listOf("360p", "720p", "1080p")
    val audioQualities = listOf("128kbps", "256kbps", "320kbps")
    var videoQuality by remember { mutableStateOf("720p") }
    var audioQuality by remember { mutableStateOf("320kbps") }

    val activeQuality = if (audioOnly) audioQuality else videoQuality

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "منزّل",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            "انسخ الرابط والصقه، اختر فيديو أو صوت، ثم نزّل.",
            color = MaterialTheme.colorScheme.onBackground
        )
        OutlinedTextField(
            value = link,
            onValueChange = { link = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("رابط الفيديو أو الموسيقى") },
            singleLine = true,
            enabled = !isDownloading
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !audioOnly,
                onClick = { audioOnly = false },
                label = { Text("فيديو") },
                enabled = !isDownloading
            )
            FilterChip(
                selected = audioOnly,
                onClick = { audioOnly = true },
                label = { Text("صوت MP3") },
                enabled = !isDownloading
            )
        }
        Text(
            if (audioOnly) "جودة الصوت والموسيقى" else "جودة الفيديو",
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val list = if (audioOnly) audioQualities else videoQualities
            list.forEach { item ->
                FilterChip(
                    selected = activeQuality == item,
                    onClick = {
                        if (audioOnly) audioQuality = item else videoQuality = item
                    },
                    label = { Text(item) },
                    enabled = !isDownloading
                )
            }
        }

        if (isDownloading) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
        }

        if (statusMessage != null) {
            Text(
                text = statusMessage,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp
            )
        }

        Button(
            onClick = { onStartDownload(link, audioOnly, activeQuality) },
            enabled = !isDownloading,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(if (isDownloading) "جاري التنزيل..." else "تنزيل")
        }
    }
}

@Composable
fun DownloadsScreen(
    items: List<DownloadedMedia>,
    currentPlayingId: String?,
    onPlayItem: (DownloadedMedia) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "التنزيلات",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (items.isEmpty()) {
            Text(
                "لا توجد تنزيلات بعد.",
                color = MaterialTheme.colorScheme.onBackground
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val playingThis = currentPlayingId == item.id
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayItem(item) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.isAudio) Icons.Default.AudioFile else Icons.Default.VideoFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${if (item.isAudio) "صوت" else "فيديو"} • ${item.qualityLabel} • ${item.sizeMb} MB",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                    fontSize = 12.sp
                                )
                            }
                            IconButton(onClick = { onPlayItem(item) }) {
                                Icon(
                                    imageVector = if (playingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "تشغيل",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MusicMiniPlayerBar(
    item: DownloadedMedia,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clickable {
                        val next = if (progress + 0.1f > 1f) 0f else progress + 0.1f
                        onSeek(next)
                    }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AudioFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "مشغل الموسيقى • ${item.qualityLabel}",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "تشغيل أو إيقاف",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق المشغل",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
         
