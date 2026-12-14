package com.myoob.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MyoobApp()
                }
            }
        }
    }
}

@Composable
fun MyoobApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var musicOnly by remember { mutableStateOf(false) }

    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    var streamData by remember { mutableStateOf<StreamData?>(null) }
    var loadingStreams by remember { mutableStateOf(false) }

    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var downloadStatus by remember { mutableStateOf<String?>(null) }

    var downloadedFiles by remember { mutableStateOf<List<DownloadedMedia>>(emptyList()) }
    var playingTitle by remember { mutableStateOf<String?>(null) }
    var playingUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        downloadedFiles = loadSavedFiles()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { currentTab = 0 },
                modifier = Modifier.weight(1f)
            ) {
                Text("البحث")
            }
            OutlinedButton(
                onClick = {
                    currentTab = 1
                    scope.launch { downloadedFiles = loadSavedFiles() }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("التحميلات")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (currentTab == 0) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("اكتب اسم الفيديو أو الأغنية") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { musicOnly = !musicOnly }
                ) {
                    Checkbox(
                        checked = musicOnly,
                        onCheckedChange = { musicOnly = it }
                    )
                    Text("بحث في الأغاني والموسيقى فقط")
                }

                Button(
                    onClick = {
                        if (query.isNotBlank() && !isSearching) {
                            scope.launch {
                                isSearching = true
                                errorMessage = null
                                searchResults = emptyList()
                                try {
                                    searchResults = YouTubeRepo.search(query, musicOnly)
                                } catch (e: Exception) {
                                    errorMessage = "خطأ في البحث: ${e.message}"
                                } finally {
                                    isSearching = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSearching && query.isNotBlank()
                ) {
                    Text(if (isSearching) "جاري البحث..." else "بحث")
                }

                if (isSearching) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = Color.Red,
                        fontSize = 13.sp
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(searchResults, key = { it.url }) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!loadingStreams) {
                                        scope.launch {
                                            loadingStreams = true
                                            errorMessage = null
                                            selectedVideo = item
                                            streamData = null
                                            try {
                                                streamData = YouTubeRepo.streams(item.url)
                                            } catch (e: Exception) {
                                                errorMessage = "فشل جلب روابط التحميل: ${e.message}"
                                                selectedVideo = null
                                            } finally {
                                                loadingStreams = false
                                            }
                                        }
                                    }
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = item.title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${item.channel} • ${item.durationSec} ثانية",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            DownloadsTab(
                items = downloadedFiles,
                onPlayItem = { media ->
                    playingTitle = media.title
                    playingUri = Uri.fromFile(File(media.filePath))
                },
                onShareItem = { media ->
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "الملف: ${media.title}\nالمسار: ${media.filePath}"
                        )
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة"))
                },
                onDeleteItem = { media ->
                    runCatching { File(media.filePath).delete() }
                    scope.launch {
                        downloadedFiles = loadSavedFiles()
                    }
                }
            )
        }
    }

    if (loadingStreams || selectedVideo != null) {
        Dialog(
            onDismissRequest = {
                if (!loadingStreams) {
                    selectedVideo = null
                    streamData = null
                }
            }
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val title = streamData?.title ?: selectedVideo?.title ?: "جاري التحميل..."
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )

                    if (loadingStreams) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        val data = streamData
                        if (data != null) {
                            if (data.options.isEmpty()) {
                                Text("لا توجد جودات متاحة لهذا الفيديو.")
                            } else {
                                data.options.forEach { option ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = option.label,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = {
                                                        playingTitle = data.title
                                                        playingUri = Uri.parse(option.url)
                                                        selectedVideo = null
                                                        streamData = null
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    enabled = downloadProgress == null
                                                ) {
                                                    Text("تشغيل")
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        if (downloadProgress == null) {
                                                            scope.launch {
                                                                downloadProgress = 0f
                                                                downloadStatus = "جاري التحميل..."
                                                                val result = performDownload(
                                                                    url = option.url,
                                                                    customTitle = data.title,
                                                                    audioOnly = option.isAudio,
                                                                    qualityLabel = option.label
                                                                ) { progress ->
                                                                    downloadProgress = progress
                                                                }
                                                                if (result.isSuccess) {
                                                                    val saved = result.getOrNull()
                                                                    downloadStatus = "تم الحفظ: ${saved?.title ?: ""}"
                                                                    downloadedFiles = loadSavedFiles()
                                                                } else {
                                                                    downloadStatus = "فشل التحميل: ${result.exceptionOrNull()?.message}"
                                                                }
                                                                downloadProgress = null
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    enabled = downloadProgress == null
                                                ) {
                                                    Text("تحميل")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (downloadProgress != null) {
                        LinearProgressIndicator(
                            progress = { downloadProgress ?: 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    downloadStatus?.let { status ->
                        Text(
                            text = status,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                if (downloadProgress == null) {
                                    selectedVideo = null
                                    streamData = null
                                    downloadStatus = null
                                }
                            },
                            enabled = downloadProgress == null
                        ) {
                            Text("إغلاق")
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
            onDismiss = {
                playingTitle = null
                playingUri = null
            }
        )
    }
}
