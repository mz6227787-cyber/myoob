package com.myoob.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VideoItem(
    val title: String,
    val channel: String,
    val url: String,
    val durationSec: Long,
    val thumbnail: String?
)

data class StreamOption(
    val label: String,
    val url: String,
    val isAudio: Boolean,
    val extension: String,
    val sortValue: Int
)

data class StreamData(
    val title: String,
    val options: List<StreamOption>
)

object YouTubeRepo {

    private val sampleItems = listOf(
        VideoItem(
            title = "جولة سريعة في الطبيعة - عرض فيديو",
            channel = "عدسة الرحالة",
            url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            durationSec = 72,
            thumbnail = null
        ),
        VideoItem(
            title = "مقتطف سينمائي قصير - اختبار التشغيل",
            channel = "صناع المحتوى",
            url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            durationSec = 58,
            thumbnail = null
        ),
        VideoItem(
            title = "جلسة عود هادئة - نسخة صوتية عالية",
            channel = "استوديو الطرب",
            url = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
            durationSec = 258,
            thumbnail = null
        )
    )

    suspend fun search(query: String, music: Boolean = false): List<VideoItem> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            sampleItems.filter { item ->
                val matchesType = if (music) item.url.endsWith(".mp3") else !item.url.endsWith(".mp3")
                val matchesQuery = q.isEmpty() ||
                    item.title.contains(q, ignoreCase = true) ||
                    item.channel.contains(q, ignoreCase = true)
                matchesType && matchesQuery
            }
        }

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        val found = sampleItems.find { it.url == url }
        val isAudio = url.endsWith(".mp3")
        val streamOptions = if (isAudio) {
            listOf(
                StreamOption("320kbps", url, isAudio = true, extension = "mp3", sortValue = 320),
                StreamOption("256kbps", url, isAudio = true, extension = "mp3", sortValue = 256),
                StreamOption("128kbps", url, isAudio = true, extension = "mp3", sortValue = 128)
            )
        } else {
            listOf(
                StreamOption("1080p", url, isAudio = false, extension = "mp4", sortValue = 1080),
                StreamOption("720p", url, isAudio = false, extension = "mp4", sortValue = 720),
                StreamOption("360p", url, isAudio = false, extension = "mp4", sortValue = 360)
            )
        }
        StreamData(
            title = found?.title ?: "ملف وسائط",
            options = streamOptions
        )
    }
}
