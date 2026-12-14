package com.myoob.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    var tab by remember { mutableIntStateOf(0) }
    val labels = listOf("الرئيسية", "التنزيلات")
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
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
    ) { padding ->
        Box(Modifier.padding(padding)) {
            if (tab == 0) HomeScreen() else DownloadsScreen()
        }
    }
}

@Composable
fun HomeScreen() {
    var link by remember { mutableStateOf("") }
    var audioOnly by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf("720p") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("منزّل", fontSize = 32.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "انسخ الرابط والصقه، اختر فيديو أو صوت، ثم نزّل.",
            color = MaterialTheme.colorScheme.onBackground
        )
        OutlinedTextField(
            value = link,
            onValueChange = { link = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("رابط الفيديو") },
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !audioOnly,
                onClick = { audioOnly = false },
                label = { Text("فيديو") }
            )
            FilterChip(
                selected = audioOnly,
                onClick = { audioOnly = true },
                label = { Text("صوت MP3") }
            )
        }
        Text("الجودة", color = MaterialTheme.colorScheme.onBackground)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("360p", "720p", "1080p").forEach { item ->
                FilterChip(
                    selected = quality == item,
                    onClick = { quality = item },
                    label = { Text(item) }
                )
            }
        }
        Button(
            onClick = { },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text("تنزيل")
        }
    }
}

@Composable
fun DownloadsScreen() {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text("التنزيلات", fontSize = 28.sp, color = MaterialTheme.colorScheme.onBackground)
        Text("لا توجد تنزيلات بعد.", color = MaterialTheme.colorScheme.onBackground)
    }
}
