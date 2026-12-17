package com.myoob.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

private val YouTubeDarkColors = darkColorScheme(
    primary = Color(0xFFFF0000),
    onPrimary = Color.White,
    background = Color(0xFF0F0F0F),
    surface = Color(0xFF181818),
    surfaceVariant = Color(0xFF272727),
    onBackground = Color.White,
    onSurface = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
        try {
            YoutubeDL.getInstance().init(this)
        } catch (e: YoutubeDLException) {
            e.printStackTrace()
        }
        setContent {
            MaterialTheme(colorScheme = YouTubeDarkColors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MyoobYouTubeApp()
                    }
                }
            }
        }
    }
}

fun formatDuration(sec: Long): String {
    if (sec <= 0L) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%d:%02d", m, s)
}

@Composable
fun NetworkThumbnail(url: String?, modifier: Modifier = Modifier) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(url) {
        if (!url.isNullOrBlank()) {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = URL(url).openConnection()
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    BitmapFactory.decodeStream(conn.getInputStream())?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF272727)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(42.dp)
            )
        }
    }
}

@Composable
fun MyoobYouTubeApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(0) }
    var homeCategory by remember { mutableStateOf("all") }
    var homeItems by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loadingHome by remember { mutableStateOf(false) }
    var homeRetry by remember { mutableStateOf(0) }

    var query by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf("video") }
    var searchItems by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchRetry by remember { mutableStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var musicQuery by remember { mutableStateOf("") }
    var musicCategory by remember { mutableStateOf("all") }
    var musicItems by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loadingMusic by remember { mutableStateOf(false) }
    var musicRetry by remember { mutableStateOf(0) }

    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    var streamData by remember { mutableStateOf<StreamData?>(null) }
    var selectedOption by remember { mutableStateOf<StreamOption?>(null) }
    var loadingStreams by remember { mutableStateOf(false) }
    var streamError by remember { mutableStateOf<String?>(null) }
    var activeStreamJob by remember { mutableStateOf<Job?>(null) }
    var streamRequestId by remember { mutableStateOf(0) }

    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var downloadStatus by remember { mutableStateOf<String?>(null) }

    var downloadedFiles by remember { mutableStateOf<List<DownloadedMedia>>(emptyList()) }
    var playingTitle by remember { mutableStateOf<String?>(null) }
    var playingUri by remember { mutableStateOf<Uri?>(null) }
    var playingAudioUri by remember { mutableStateOf<Uri?>(null) }
    var playingOption by remember { mutableStateOf<StreamOption?>(null) }
    var playingOptions by remember { mutableStateOf<List<StreamOption>>(emptyList()) }
    var playingVideo by remember { mutableStateOf<VideoItem?>(null) }
    var relatedItems by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loadingRelated by remember { mutableStateOf(false) }
    var relatedError by remember { mutableStateOf<String?>(null) }
    var relatedJob by remember { mutableStateOf<Job?>(null) }
    var relatedRequestId by remember { mutableStateOf(0) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var showMiniPlayer by remember { mutableStateOf(false) }
    var activeTrackTitle by remember { mutableStateOf("") }
    var activeTrackChannel by remember { mutableStateOf("") }
    var activeTrackArtwork by remember { mutableStateOf<String?>(null) }
    var activeTrackQuality by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var playbackProgress by remember { mutableStateOf(0f) }
    var currentPosMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }

    var musicPlaylist by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var currentTrackIndex by remember { mutableStateOf(-1) }
    var showNowPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(
                    context.applicationContext,
                    YoutubeDL.UpdateChannel._STABLE
                )
            }
        }
    }

    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { controller = future.get() }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            MediaController.releaseFuture(future)
        }
    }

    LaunchedEffect(showMiniPlayer) {
        while (showMiniPlayer) {
            val c = controller
            if (c != null) {
                isPlaying = c.isPlaying
                val dur = c.duration.coerceAtLeast(0L)
                val pos = c.currentPosition.coerceAtLeast(0L)
                durationMs = dur
                currentPosMs = pos
                if (dur > 0) {
                    playbackProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
            }
            delay(500)
        }
    }

    LaunchedEffect(Unit) {
        downloadedFiles = loadSavedFiles(context)
    }

    LaunchedEffect(homeCategory, homeRetry) {
        loadingHome = true
        try {
            homeItems = YouTubeRepo.trending(homeCategory)
            errorMsg = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = "تعذر تحميل التصنيف: ${e.message ?: "خطأ غير معروف"}"
        } finally {
            loadingHome = false
        }
    }

    LaunchedEffect(tab, musicCategory, musicRetry) {
        if (tab == 1) {
            loadingMusic = true
            val q = when (musicCategory) {
                "arabic" -> "أغاني عربية مشهورة"
                "foreign" -> "top english songs 2026"
                "rap" -> "راب عربي"
                "mahragan" -> "مهرجانات 2026"
                "romantic" -> "أغاني رومانسية هادئة"
                else -> "أغاني عربية مشهورة 2026"
            }
            try {
                musicItems = YouTubeRepo.searchWithFilter(q, "music")
                errorMsg = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = "تعذر تحميل الأغاني: ${e.message ?: "خطأ غير معروف"}"
            } finally {
                loadingMusic = false
            }
        }
    }

    LaunchedEffect(tab, query, searchFilter, searchRetry) {
        if (tab == 2 && query.isNotBlank()) {
            delay(350)
            isSearching = true
            try {
                searchItems = YouTubeRepo.searchWithFilter(query, searchFilter)
                errorMsg = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = "تعذر البحث: ${e.message ?: "خطأ غير معروف"}"
            } finally {
                isSearching = false
            }
        } else if (tab == 2) {
            searchItems = emptyList()
        }
    }

    fun loadRelated(item: VideoItem) {
        relatedJob?.cancel()
        relatedRequestId += 1
        val requestId = relatedRequestId
        relatedJob = scope.launch {
            loadingRelated = true
            relatedError = null
            try {
                val items = YouTubeRepo.related(item, if (tab == 1) "music" else "video")
                if (requestId == relatedRequestId && playingVideo?.url == item.url) {
                    relatedItems = items
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId == relatedRequestId && playingVideo?.url == item.url) {
                    relatedError = "تعذر تحميل المقترحات: ${e.message ?: "خطأ غير معروف"}"
                }
            } finally {
                if (requestId == relatedRequestId && playingVideo?.url == item.url) {
                    loadingRelated = false
                }
            }
        }
    }

    fun playVideo(item: VideoItem) {
        activeStreamJob?.cancel()
        relatedJob?.cancel()
        relatedRequestId += 1
        relatedItems = emptyList()
        loadingRelated = false
        relatedError = null
        streamRequestId += 1
        val requestId = streamRequestId
        selectedVideo = item
        streamData = null
        selectedOption = null
        streamError = null
        errorMsg = null
        loadingStreams = true
        activeStreamJob = scope.launch {
            try {
                val data = YouTubeRepo.streams(item.url)
                if (requestId != streamRequestId) return@launch
                val option = data.options.firstOrNull { !it.isAudio }
                    ?: throw IllegalStateException("لم يتوفر رابط فيديو صالح")
                playingVideo = item
                playingTitle = data.title.ifBlank { item.title }
                playingUri = Uri.parse(option.url)
                playingAudioUri = option.audioUrl?.let { Uri.parse(it) }
                playingOption = option
                playingOptions = data.options
                selectedVideo = null
                streamData = null
                selectedOption = null
                relatedItems = emptyList()
                loadRelated(item)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId == streamRequestId) {
                    streamError = "تعذر بدء التشغيل: ${e.message ?: "خطأ غير معروف"}"
                }
            } finally {
                if (requestId == streamRequestId) loadingStreams = false
            }
        }
    }

    fun startFloating(url: String, audioUrl: String?, title: String) {
        if (!Settings.canDrawOverlays(context)) {
            errorMsg = "يرجى السماح للتطبيق بالظهور فوق التطبيقات الأخرى ثم اضغط مرة أخرى"
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
        } else {
            val intent = Intent(context, FloatingPlayerService::class.java).apply {
                putExtra(FloatingPlayerService.EXTRA_URL, url)
                putExtra(FloatingPlayerService.EXTRA_AUDIO_URL, audioUrl)
                putExtra(FloatingPlayerService.EXTRA_TITLE, title)
            }
            context.startService(intent)
            selectedVideo = null
            streamData = null
            selectedOption = null
        }
    }

    fun playAudioInBackground(
        item: VideoItem,
        preferredUrl: String? = null,
        preferredLabel: String? = null,
        playlist: List<VideoItem>? = null,
        index: Int = -1
    ) {
        scope.launch {
            try {
                val urlToPlay: String
                val labelToShow: String
                val titleToShow: String
                if (!preferredUrl.isNullOrBlank()) {
                    urlToPlay = preferredUrl
                    labelToShow = preferredLabel ?: "صوت"
                    titleToShow = item.title
                } else {
                    val data = YouTubeRepo.streams(item.url)
                    val audioOpt = data.options.firstOrNull { it.isAudio } ?: data.options.firstOrNull()
                    if (audioOpt == null) {
                        errorMsg = "تعذر جلب رابط الصوت"
                        return@launch
                    }
                    urlToPlay = audioOpt.url
                    labelToShow = audioOpt.label
                    titleToShow = data.title.ifBlank { item.title }
                }

                if (playlist != null) {
                    musicPlaylist = playlist
                    currentTrackIndex = index
                }

                val c = controller
                if (c != null) {
                    val mediaItem = MediaItem.Builder()
                        .setUri(urlToPlay)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(titleToShow)
                                .setArtist(item.channel.ifBlank { "Myoob Music" })
                                .setArtworkUri(item.thumbnail?.let { Uri.parse(it) })
                                .build()
                        )
                        .build()
                    c.setMediaItem(mediaItem)
                    c.prepare()
                    c.play()
                    activeTrackTitle = titleToShow
                    activeTrackChannel = item.channel.ifBlank { "Myoob Music" }
                    activeTrackArtwork = item.thumbnail
                    activeTrackQuality = labelToShow
                    showMiniPlayer = true
                    selectedVideo = null
                    streamData = null
                    selectedOption = null
                } else {
                    playingTitle = titleToShow
                    playingUri = Uri.parse(urlToPlay)
                    playingAudioUri = null
                    playingOption = null
                    playingOptions = emptyList()
                }
            } catch (e: Exception) {
                errorMsg = "خطأ في التشغيل: ${e.message}"
            }
        }
    }

    fun playTrackAt(idx: Int) {
        if (idx in musicPlaylist.indices) {
            val item = musicPlaylist[idx]
            playAudioInBackground(item, playlist = musicPlaylist, index = idx)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F0F0F))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Myoob",
                color = Color(0xFFFF0000),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp
            )
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedTextField(
                value = if (tab == 1) musicQuery else query,
                onValueChange = {
                    if (tab == 1) musicQuery = it else query = it
                },
                placeholder = {
                    Text(
                        if (tab == 1) "ابحث عن أغنية أو فنان..." else "ابحث في يوتيوب...",
                        fontSize = 14.sp
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                singleLine = true,
                shape = RoundedCornerShape(24.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = {
                    if (tab == 1) {
                        if (musicQuery.isNotBlank() && !loadingMusic) {
                            scope.launch {
                                loadingMusic = true
                                errorMsg = null
                                try {
                                    musicItems = YouTubeRepo.searchWithFilter(musicQuery, "music")
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorMsg = "خطأ في البحث: ${e.message ?: "خطأ غير معروف"}"
                                } finally {
                                    loadingMusic = false
                                }
                            }
                        }
                    } else {
                        if (query.isNotBlank()) {
                            tab = 2
                            searchRetry += 1
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "بحث",
                    tint = Color.White
                )
            }
        }

        errorMsg?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = msg,
                    color = Color(0xFFFF6B6B),
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                if (tab in 0..2) {
                    TextButton(
                        onClick = {
                            when (tab) {
                                0 -> homeRetry += 1
                                1 -> musicRetry += 1
                                2 -> searchRetry += 1
                            }
                        }
                    ) {
                        Text("إعادة المحاولة")
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        val categories = listOf(
                            "all" to "الرئيسية",
                            "music" to "أغاني",
                            "gaming" to "ألعاب",
                            "movies" to "أفلام",
                            "sports" to "رياضة",
                            "news" to "أخبار"
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            items(categories) { (key, label) ->
                                val selected = homeCategory == key
                                Button(
                                    onClick = { homeCategory = key },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) Color.White else Color(0xFF272727),
                                        contentColor = if (selected) Color.Black else Color.White
                                    ),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text(label, fontSize = 13.sp)
                                }
                            }
                        }

                        if (loadingHome) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color(0xFFFF0000))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(homeItems, key = { it.url }) { item ->
                                    YouTubeVideoCard(
                                        item = item,
                                        onClick = { playVideo(item) }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        val mCats = listOf(
                            "all" to "الكل",
                            "arabic" to "عربي",
                            "foreign" to "أجنبي",
                            "rap" to "راب",
                            "mahragan" to "مهرجانات",
                            "romantic" to "رومانسي"
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            items(mCats) { (key, label) ->
                                val selected = musicCategory == key
                                Button(
                                    onClick = { musicCategory = key },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) Color(0xFFFF0000) else Color(0xFF272727),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text(label, fontSize = 13.sp)
                                }
                            }
                        }

                        if (loadingMusic) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color(0xFFFF0000))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(musicItems, key = { _, it -> it.url }) { idx, item ->
                                    MusicSongRow(
                                        item = item,
                                        onPlay = {
                                            playAudioInBackground(
                                                item = item,
                                                playlist = musicItems,
                                                index = idx
                                            )
                                        },
                                        onDownloadClick = {
                                            scope.launch {
                                                selectedVideo = item
                                                selectedOption = null
                                                loadingStreams = true
                                                streamData = null
                                                errorMsg = null
                                                try {
                                                    val data = YouTubeRepo.streams(item.url)
                                                    streamData = data
                                                    selectedOption = data.options.firstOrNull { !it.isAudio }
                                                        ?: data.options.firstOrNull()
                                                } catch (e: Exception) {
                                                    errorMsg = "فشل جلب الجودات: ${e.message}"
                                                    selectedVideo = null
                                                } finally {
                                                    loadingStreams = false
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filters = listOf(
                            "video" to "فيديوهات",
                            "music" to "أغاني",
                            "music_video" to "كليبات",
                            "live" to "بث مباشر"
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            items(filters) { (key, label) ->
                                val selected = searchFilter == key
                                OutlinedButton(
                                    onClick = {
                                        searchFilter = key
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (selected) Color(0xFFFF0000) else Color.Transparent,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text(label, fontSize = 12.sp)
                                }
                            }
                        }

                        if (isSearching) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(30.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color(0xFFFF0000))
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(searchItems, key = { it.url }) { item ->
                                YouTubeVideoCard(
                                    item = item,
                                    onClick = { playVideo(item) }
                                )
                            }
                        }
                    }
                }

                else -> {
                    DownloadsTab(
                        items = downloadedFiles,
                        onPlayItem = { media ->
                            playingTitle = media.title
                            playingUri = Uri.fromFile(File(media.filePath))
                            playingAudioUri = null
                            playingOption = null
                            playingOptions = emptyList()
                        },
                        onShareItem = { media ->
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "الملف: ${media.title}\nالمسار: ${media.filePath}")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "مشاركة"))
                        },
                        onDeleteItem = { media ->
                            runCatching { File(media.filePath).delete() }
                            scope.launch { downloadedFiles = loadSavedFiles(context) }
                        }
                    )
                }
            }
        }

        if (showMiniPlayer && activeTrackTitle.isNotBlank()) {
            MusicMiniPlayerBar(
                title = activeTrackTitle,
                qualityLabel = activeTrackQuality,
                isPlaying = isPlaying,
                progress = playbackProgress,
                onTogglePlay = {
                    val c = controller
                    if (c != null) {
                        if (c.isPlaying) c.pause() else c.play()
                    }
                },
                onSeek = { frac ->
                    val c = controller
                    val dur = c?.duration ?: 0L
                    if (c != null && dur > 0) {
                        c.seekTo((dur * frac).toLong())
                    }
                },
                onExpand = { showNowPlaying = true },
                onClose = {
                    controller?.stop()
                    showMiniPlayer = false
                    showNowPlaying = false
                    activeTrackTitle = ""
                }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF181818))
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                icon = Icons.Default.Home,
                label = "الرئيسية",
                selected = tab == 0,
                onClick = { tab = 0 }
            )
            BottomNavItem(
                icon = Icons.Default.LibraryMusic,
                label = "Music",
                selected = tab == 1,
                onClick = { tab = 1 }
            )
            BottomNavItem(
                icon = Icons.Default.Search,
                label = "البحث",
                selected = tab == 2,
                onClick = { tab = 2 }
            )
            BottomNavItem(
                icon = Icons.Default.List,
                label = "التحميلات",
                selected = tab == 3,
                onClick = {
                    tab = 3
                    scope.launch { downloadedFiles = loadSavedFiles(context) }
                }
            )
        }
    }

    if (loadingStreams || selectedVideo != null) {
        Dialog(
            onDismissRequest = {
                if (downloadProgress == null) {
                    activeStreamJob?.cancel()
                    activeStreamJob = null
                    streamRequestId += 1
                    loadingStreams = false
                    selectedVideo = null
                    streamData = null
                    selectedOption = null
                    streamError = null
                    downloadStatus = null
                }
            }
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val title = streamData?.title ?: selectedVideo?.title ?: "جاري التحميل..."
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (loadingStreams) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color(0xFFFF0000))
                        }
                    } else {
                        streamError?.let { message ->
                            Text(text = message, color = Color(0xFFFF6B6B))
                            Button(
                                onClick = { selectedVideo?.let { playVideo(it) } },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("إعادة المحاولة")
                            }
                        }
                        val data = streamData
                        val chosen = selectedOption
                        if (data != null && chosen != null) {
                            val videoOpts = data.options.filter { !it.isAudio }
                            val audioOpts = data.options.filter { it.isAudio }

                            Text(
                                text = "جودة الفيديو الحالي • ${chosen.label}",
                                color = Color(0xFFAAAAAA),
                                fontSize = 13.sp
                            )

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                    videoOpts.forEach { opt ->
                                        val isSel = opt.label == chosen.label
                                        Text(
                                            text = opt.label,
                                            color = if (isSel) Color(0xFFFF0000) else Color.White,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 16.sp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedOption = opt }
                                                .padding(vertical = 10.dp, horizontal = 16.dp)
                                        )
                                    }
                                    if (audioOpts.isNotEmpty()) {
                                        Text(
                                            text = "الصوت فقط",
                                            color = Color(0xFFAAAAAA),
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                        )
                                        audioOpts.forEach { opt ->
                                            val isSel = opt.label == chosen.label
                                            Text(
                                                text = opt.label,
                                                color = if (isSel) Color(0xFFFF0000) else Color(0xFFCCCCCC),
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 14.sp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { selectedOption = opt }
                                                    .padding(vertical = 8.dp, horizontal = 16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        if (chosen.isAudio) {
                                            val v = selectedVideo
                                            if (v != null) {
                                                playAudioInBackground(
                                                    item = v,
                                                    preferredUrl = chosen.url,
                                                    preferredLabel = chosen.label,
                                                    playlist = musicItems,
                                                    index = musicItems.indexOfFirst { it.url == v.url }
                                                )
                                            }
                                        } else {
                                            playingTitle = data.title
                                            playingUri = Uri.parse(chosen.url)
                                            playingAudioUri = chosen.audioUrl?.let { Uri.parse(it) }
                                            playingOption = chosen
                                            playingOptions = data.options
                                            selectedVideo = null
                                            streamData = null
                                            selectedOption = null
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    enabled = downloadProgress == null,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFFF0000)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(if (chosen.isAudio) "تشغيل بالخلفية" else "تشغيل")
                                }

                                Button(
                                    onClick = {
                                        startFloating(chosen.url, chosen.audioUrl, data.title)
                                    },
                                    modifier = Modifier.weight(1f),
                                    enabled = downloadProgress == null,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF2B6CB0)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("نافذة عائمة")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    if (downloadProgress == null) {
                                        scope.launch {
                                            downloadProgress = 0f
                                            downloadStatus = "جاري التحميل..."
                                            try {
                                                val result = performDownload(
                                                    context = context,
                                                    url = chosen.url,
                                                    customTitle = data.title,
                                                    audioOnly = chosen.isAudio,
                                                    qualityLabel = chosen.label
                                                ) { progress ->
                                                    downloadProgress = progress
                                                }
                                                if (result.isSuccess) {
                                                    val saved = result.getOrNull()
                                                    downloadStatus = "تم الحفظ: ${saved?.title ?: ""}"
                                                    downloadedFiles = loadSavedFiles(context)
                                                } else {
                                                    downloadStatus = "فشل التحميل: ${result.exceptionOrNull()?.message}"
                                                }
                                            } finally {
                                                downloadProgress = null
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = downloadProgress == null,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("تحميل ${chosen.label}")
                            }
                        }
                    }

                    if (downloadProgress != null) {
                        LinearProgressIndicator(
                            progress = { downloadProgress ?: 0f },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFFF0000)
                        )
                    }

                    downloadStatus?.let { status ->
                        Text(
                            text = status,
                            fontSize = 12.sp,
                            color = Color(0xFFFF0000)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                if (downloadProgress == null) {
                                    activeStreamJob?.cancel()
                                    activeStreamJob = null
                                    streamRequestId += 1
                                    loadingStreams = false
                                    selectedVideo = null
                                    streamData = null
                                    selectedOption = null
                                    streamError = null
                                    downloadStatus = null
                                }
                            },
                            enabled = downloadProgress == null
                        ) {
                            Text("إغلاق", color = Color.White)
                        }
                    }
                }
            }
        }
    }

    val pTitle = playingTitle
    val pUri = playingUri
    if (pTitle != null && pUri != null) {
        FullVideoPlayerDialog(
            title = pTitle,
            mediaUri = pUri,
            audioUri = playingAudioUri,
            options = playingOptions,
            currentOption = playingOption,
            recommendations = relatedItems,
            loadingRecommendations = loadingRelated,
            recommendationsError = relatedError,
            onRetryRecommendations = { playingVideo?.let { loadRelated(it) } },
            onClickRecommendation = { playVideo(it) },
            onSelectOption = { newOpt ->
                playingOption = newOpt
                playingUri = Uri.parse(newOpt.url)
                playingAudioUri = newOpt.audioUrl?.let { Uri.parse(it) }
            },
            onDismiss = {
                playingTitle = null
                playingUri = null
                playingAudioUri = null
                playingOption = null
                playingOptions = emptyList()
                playingVideo = null
                relatedJob?.cancel()
                relatedRequestId += 1
                relatedItems = emptyList()
                loadingRelated = false
                relatedError = null
            }
        )
    }

    if (showNowPlaying && activeTrackTitle.isNotBlank()) {
        NowPlayingDialog(
            title = activeTrackTitle,
            channel = activeTrackChannel,
            artworkUrl = activeTrackArtwork,
            isPlaying = isPlaying,
            progress = playbackProgress,
            posMs = currentPosMs,
            durMs = durationMs,
            onTogglePlay = {
                val c = controller
                if (c != null) {
                    if (c.isPlaying) c.pause() else c.play()
                }
            },
            onSeek = { frac ->
                val c = controller
                val dur = c?.duration ?: 0L
                if (c != null && dur > 0) {
                    c.seekTo((dur * frac).toLong())
                }
            },
            onPrev = {
                if (currentTrackIndex > 0) playTrackAt(currentTrackIndex - 1)
            },
            onNext = {
                if (currentTrackIndex >= 0 && currentTrackIndex < musicPlaylist.lastIndex) {
                    playTrackAt(currentTrackIndex + 1)
                }
            },
            onDismiss = { showNowPlaying = false }
        )
    }
}

@Composable
fun NowPlayingDialog(
    title: String,
    channel: String,
    artworkUrl: String?,
    isPlaying: Boolean,
    progress: Float,
    posMs: Long,
    durMs: Long,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF121212),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "تصغير",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "Myoob Music",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.size(48.dp))
                }

                Spacer(modifier = Modifier.height(24.dp))

                NetworkThumbnail(
                    url = artworkUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                )

                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = channel,
                    color = Color(0xFFAAAAAA),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(24.dp))

                Slider(
                    value = progress.coerceIn(0f, 1f),
                    onValueChange = onSeek,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDuration(posMs / 1000),
                        color = Color(0xFFAAAAAA),
                        fontSize = 12.sp
                    )
                    Text(
                        text = formatDuration(durMs / 1000),
                        color = Color(0xFFAAAAAA),
                        fontSize = 12.sp
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrev) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "السابق",
                            tint = Color.White,
                            modifier = Modifier.size(42.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFF0000),
                        modifier = Modifier
                            .size(72.dp)
                            .clickable { onTogglePlay() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "تشغيل / إيقاف",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "التالي",
                            tint = Color.White,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun MusicSongRow(
    item: VideoItem,
    onPlay: () -> Unit,
    onDownloadClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clickable { onPlay() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NetworkThumbnail(
                url = item.thumbnail,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.channel,
                    color = Color(0xFFAAAAAA),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "تشغيل",
                    tint = Color(0xFFFF0000),
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(onClick = onDownloadClick) {
                Icon(
                    imageVector = Icons.Default.List,
                    contentDescription = "تحميل",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
fun YouTubeVideoCard(
    item: VideoItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            NetworkThumbnail(
                url = item.thumbnail,
                modifier = Modifier.fillMaxSize()
            )
            if (item.durationSec > 0) {
                Text(
                    text = formatDuration(item.durationSec),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (!item.channelAvatar.isNullOrBlank()) {
                NetworkThumbnail(
                    url = item.channelAvatar,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFCC0000)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.channel.take(1).ifBlank { "M" },
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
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

@Composable
fun BottomNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else Color(0xFFAAAAAA),
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFFAAAAAA),
            fontSize = 11.sp
        )
    }
}
