package com.myoob.app

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@Composable
fun DownloadsTab(
    items: List<DownloadedMedia>,
    onPlayItem: (DownloadedMedia) -> Unit,
    onShareItem: (DownloadedMedia) -> Unit,
    onDeleteItem: (DownloadedMedia) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "التحميلات",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (items.isEmpty()) {
            Text(
                text = "لا توجد تنزيلات بعد.",
                color = MaterialTheme.colorScheme.onBackground
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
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
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "تشغيل",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onShareItem(item) }) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "مشاركة",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = { onDeleteItem(item) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "حذف",
                                    tint = Color(0xFFFF6B6B)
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
    title: String,
    qualityLabel: String,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onExpand() }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clickable { onSeek(if (progress + 0.1f > 1f) 0f else progress + 0.1f) },
                color = Color(0xFFFF0000)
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
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Myoob Music • اضغط لفتح الغلاف",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "تشغيل / إيقاف",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق المشغل",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun FullVideoPlayerDialog(
    title: String,
    mediaUri: Uri,
    audioUri: Uri? = null,
    options: List<StreamOption> = emptyList(),
    currentOption: StreamOption? = null,
    onSelectOption: ((StreamOption) -> Unit)? = null,
    recommendations: List<VideoItem> = emptyList(),
    loadingRecommendations: Boolean = false,
    recommendationsError: String? = null,
    onRetryRecommendations: () -> Unit = {},
    onClickRecommendation: (VideoItem) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showQualityMenu by remember { mutableStateOf(false) }

    val player = remember(mediaUri, audioUri) {
        val ua = "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setAllowCrossProtocolRedirects(true)
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

        val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
            .createMediaSource(MediaItem.fromUri(mediaUri))

        ExoPlayer.Builder(context).build().apply {
            if (audioUri != null) {
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(audioUri))
                setMediaSource(MergingMediaSource(videoSource, audioSource))
            } else {
                setMediaSource(videoSource)
            }
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (options.isNotEmpty()) {
                            Text(
                                text = currentOption?.label ?: "الجودة",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .background(Color(0xFF272727), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                    .clickable { showQualityMenu = !showQualityMenu }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إغلاق",
                                tint = Color.White
                            )
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                this.player = player
                                useController = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            bottom = 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = "مقترحات",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        if (loadingRecommendations) {
                            item {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFFFF0000)
                                )
                            }
                        }
                        if (recommendationsError != null) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = recommendationsError,
                                        color = Color(0xFFFF6B6B),
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onRetryRecommendations) {
                                        Text("إعادة المحاولة")
                                    }
                                }
                            }
                        }
                        items(recommendations, key = { it.url }) { item ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF181818)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onClickRecommendation(item) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NetworkThumbnail(
                                        url = item.thumbnail,
                                        modifier = Modifier
                                            .width(140.dp)
                                            .height(80.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = item.channel,
                                            color = Color(0xFFAAAAAA),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showQualityMenu) {
                    val videoOpts = options.filter { !it.isAudio }
                    val audioOpts = options.filter { it.isAudio }
                    Surface(
                        color = Color(0xEE181818),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = "جودة الفيديو الحالي • ${currentOption?.label ?: ""}",
                                color = Color(0xFFAAAAAA),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().height(380.dp)
                            ) {
                                items(videoOpts) { opt ->
                                    val selected = opt.label == currentOption?.label
                                    Text(
                                        text = opt.label,
                                        color = if (selected) Color.White else Color(0xFFCCCCCC),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 16.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectOption?.invoke(opt)
                                                showQualityMenu = false
                                            }
                                            .padding(vertical = 12.dp, horizontal = 24.dp)
                                    )
                                }
                                if (audioOpts.isNotEmpty()) {
                                    item {
                                        Text(
                                            text = "الصوت فقط",
                                            color = Color(0xFFAAAAAA),
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                    }
                                    items(audioOpts) { opt ->
                                        val selected = opt.label == currentOption?.label
                                        Text(
                                            text = opt.label,
                                            color = if (selected) Color.White else Color(0xFFCCCCCC),
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 15.sp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onSelectOption?.invoke(opt)
                                                    showQualityMenu = false
                                                }
                                                .padding(vertical = 10.dp, horizontal = 24.dp)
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

suspend fun performDownload(
    context: Context,
    url: String,
    customTitle: String,
    audioOnly: Boolean,
    qualityLabel: String,
    onProgress: (Float) -> Unit
): Result<DownloadedMedia> = withContext(Dispatchers.IO) {
    runCatching {
        val response = DownloaderImpl.instance.openStream(url)
        if (!response.isSuccessful) error("HTTP ${response.code}")
        val body = response.body ?: error("جسم فارغ")
        val totalBytes = body.contentLength()

        val baseDir = context.getExternalFilesDir(
            if (audioOnly) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        ) ?: context.filesDir

        val outFolder = File(baseDir, "Myoob").apply { mkdirs() }
        val ext = if (audioOnly) "m4a" else "mp4"
        val safeBase = customTitle
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(40)
            .ifEmpty { "MYoob_${System.currentTimeMillis()}" }
        val outFile = File(outFolder, "${safeBase}_${qualityLabel.replace(" ", "_")}.$ext")

        body.byteStream().use { input ->
            FileOutputStream(outFile).use { output ->
                val buffer = ByteArray(8 * 1024)
                var read: Int
                var totalRead = 0L
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    totalRead += read
                    if (totalBytes > 0L) {
                        val ratio = totalRead.toFloat() / totalBytes.toFloat()
                        onProgress(ratio.coerceIn(0f, 1f))
                    }
                }
                output.flush()
            }
        }

        val sizeMb = String.format(Locale.US, "%.2f", outFile.length() / (1024.0 * 1024.0))
        DownloadedMedia(
            id = outFile.absolutePath,
            title = customTitle.ifBlank { outFile.nameWithoutExtension },
            filePath = outFile.absolutePath,
            isAudio = audioOnly,
            qualityLabel = qualityLabel,
            sizeMb = sizeMb
        )
    }
}

suspend fun loadSavedFiles(context: Context): List<DownloadedMedia> = withContext(Dispatchers.IO) {
    val dirs = listOf(
        true to context.getExternalFilesDir(Environment.DIRECTORY_MUSIC),
        false to context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
    )
    val results = mutableListOf<DownloadedMedia>()
    for ((isAudio, base) in dirs) {
        val dir = base?.let { File(it, "Myoob") } ?: continue
        if (dir.exists() && dir.isDirectory) {
            dir.listFiles()?.filter { it.isFile }?.forEach { file ->
                val sizeMb = String.format(Locale.US, "%.2f", file.length() / (1024.0 * 1024.0))
                results.add(
                    DownloadedMedia(
                        id = file.absolutePath,
                        title = file.nameWithoutExtension,
                        filePath = file.absolutePath,
                        isAudio = isAudio,
                        qualityLabel = if (isAudio) "AUDIO" else "VIDEO",
                        sizeMb = sizeMb
                    )
                )
            }
        }
    }
    results.sortedByDescending { File(it.filePath).lastModified() }
}
