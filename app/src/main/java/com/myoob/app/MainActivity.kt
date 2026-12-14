package com.myoob.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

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
            if (dur > 0L) {
                val pos = audioPlayer.currentPosition.toFloat()
                val total = dur.toFloat()
                audioProgress = (pos / total).coerceIn(0f, 1f)
            }
            delay(400L)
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
                val playingTitle = currentAudioTitle
                if (playingTitle != null) {
                    MusicMiniPlayerBar(
                        title = playingTitle,
                        qualityLabel = currentAudioQuality,
                        isPlaying = isAudioPlaying,
                        progress = audioProgress,
                        onTogglePlay = {
                            if (audioPlayer.isPlaying) audioPlayer.pause() else audioPlayer.play()
                        },
                        onSeek = { nextFraction: Float ->
                            val dur = audioPlayer.duration
                            if (dur > 0L) {
                                val targetMs = (dur.toFloat() * nextFraction).toLong()
                                audioPlayer.seekTo(targetMs)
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
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { },
                            label = { Text(text = label) }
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
            when (tab) {
                0 -> SearchTab(
                    onPlayItem = { video ->
                        val isAudio = video.url.endsWith(".mp3")
                        playMedia(
                            uri = Uri.parse(video.url),
                            title = video.title,
                            isAudio = isAudio,
                            qualityLabel = if (isAudio) "320kbps" else "720p"
                        )
                    },
                    onDownloadItem = { video ->
                        scope.launch {
                            val streamData = YouTubeRepo.streams(video.url)
                            val opts = streamData.options.sortedByDescending { it.sortValue }
                            availableOptions = opts
                            val firstOpt = opts.firstOrNull()
                            draftTitle = streamData.title
                            draftLink = firstOpt?.url ?: video.url
                            draftAudioOnly = firstOpt?.isAudio ?: video.url.endsWith(".mp3")
                            draftQuality = firstOpt?.label ?: if (draftAudioOnly) "320kbps" else "720p"
                            statusMessage = "تم نقل (${streamData.title}) إلى شاشة التحميل."
                            tab = 1
                        }
                    },
                    onCopyLink = { video ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("MYoob Link", video.url))
                        statusMessage = "تم نسخ الرابط: ${video.title}"
                    }
                )

                1 -> DownloaderTab(
                    link = draftLink,
                    onLinkChange = { draftLink = it },
                    title = draftTitle,
                    onTitleChange = { draftTitle = it },
                    audioOnly = draftAudioOnly,
                    onAudioOnlyChange = { draftAudioOnly = it },
                    selectedQuality = draftQuality,
                    onQualityChange = { draftQuality = it },
                    options = availableOptions,
                    isDownloading = isDownloading,
                    progress = downloadProgress,
                    statusMessage = statusMessage,
                    onStartDownload = { rawUrl, customTitle, audioOnly, quality ->
                        val cleanUrl = rawUrl.trim()
                        if (cleanUrl.isEmpty()) {
                            statusMessage = "من فضلك أدخل أو الصق رابطاً أولاً."
                            return@DownloaderTab
                        }
                        scope.launch {
                            isDownloading = true
                            downloadProgress = 0.05f
                            statusMessage = "جاري التحميل ($quality)..."
                            val result = performDownload(
                                url = cleanUrl,
                                customTitle = customTitle.trim(),
                                audioOnly = audioOnly,
                                qualityLabel = quality,
                                onProgress = { p -> downloadProgress = p }
                            )
                            isDownloading = false
                            result.onSuccess { saved ->
                                downloads.add(0, saved)
                                statusMessage = "تم حفظ الملف: ${saved.title}"
                                tab = 2
                            }.onFailure { err ->
                                statusMessage = "تعذر التحميل: ${err.localizedMessage ?: "تحقق من الرابط"}"
                            }
                        }
                    }
                )

                else -> DownloadsTab(
                    items = downloads,
                    onPlayItem = { media ->
                        playMedia(
                            uri = Uri.fromFile(File(media.filePath)),
                            title = media.title,
                            isAudio = media.isAudio,
                            qualityLabel = media.qualityLabel
                        )
                    },
                    onShareItem = { media ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = if (media.isAudio) "audio/*" else "video/*"
                            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(File(media.filePath)))
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "مشاركة ${media.title}"))
                    },
                    onDeleteItem = { media ->
                        val file = File(media.filePath)
                        if (file.exists()) {
                            file.delete()
                        }
                        downloads.remove(media)
                        statusMessage = "تم حذف الملف: ${media.title}"
                    }
                )
            }

            val videoUri = activeVideoUri
            if (videoUri != null) {
                FullVideoPlayerDialog(
                    title = activeVideoTitle,
                    mediaUri = videoUri,
                    onDismiss = { activeVideoUri = null }
                )
            }
        }
    }
}

@Composable
fun SearchTab(
    onPlayItem: (VideoItem) -> Unit,
    onDownloadItem: (VideoItem) -> Unit,
    onCopyLink: (VideoItem) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var musicOnly by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<VideoItem>>(emptyList()) }

    LaunchedEffect(query, musicOnly) {
        results = YouTubeRepo.search(query = query, music = musicOnly)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "بحث واستكشاف",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(text = "ابحث عن فيديو أو صوت...") },
            leadingIcon = {
                Icon(imageVector = Icons.Default.Search, contentDescription = null)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "مسح")
                    }
                }
            },
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !musicOnly,
                onClick = { musicOnly = false },
                label = { Text(text = "فيديو") }
            )
            FilterChip(
                selected = musicOnly,
                onClick = { musicOnly = true },
                label = { Text(text = "صوت MP3") }
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(results, key = { it.url }) { item ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (musicOnly) Icons.Default.AudioFile else Icons.Default.VideoFile,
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
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.channel} • ${item.durationSec} ثانية",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                    fontSize = 12.sp
                                )
                            }
                            IconButton(onClick = { onCopyLink(item) }) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "نسخ الرابط",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { onPlayItem(item) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = "تشغيل")
                            }
                            OutlinedButton(
                                onClick = { onDownloadItem(item) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
 18.dp
)
Spacer(modifier = Modifier.width(6.dp))
Text(text = "تحميل")
}
}
}
}
}
        } 
