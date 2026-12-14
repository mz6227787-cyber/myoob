package com.myoob.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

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

    private var started = false

    private fun start() {
        if (!started) {
            NewPipe.init(DownloaderImpl.instance, Localization("ar", "EG"))
            started = true
        }
    }

    private fun doSearch(query: String, filter: String): List<VideoItem> {
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(query, listOf(filter), "")
        val extractor = service.getSearchExtractor(handler)
        extractor.fetchPage()
        return extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .map { item ->
                val videoId = Regex("(?:v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})")
                    .find(item.url)?.groupValues?.getOrNull(1)
                val thumbUrl = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                    ?: item.thumbnails.lastOrNull()?.url
                    ?: item.thumbnails.firstOrNull()?.url

                VideoItem(
                    title = item.name ?: "",
                    channel = item.uploaderName ?: "",
                    url = item.url,
                    durationSec = item.duration,
                    thumbnail = thumbUrl
                )
            }
    }

    suspend fun trending(category: String = ""): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            val q = when (category) {
                "music" -> "أغاني عربية مشهورة"
                "gaming" -> "ألعاب جيمنج"
                "movies" -> "أفلام ومسلسلات"
                "news" -> "أخبار"
                "sports" -> "رياضة وكرة قدم"
                else -> "فيديوهات ترند"
            }
            runCatching {
                doSearch(q, YoutubeSearchQueryHandlerFactory.VIDEOS)
            }.getOrDefault(emptyList())
        }

    suspend fun search(query: String, music: Boolean = false): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            if (music) {
                val songs = runCatching {
                    doSearch(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
                }.getOrDefault(emptyList())
                if (songs.isNotEmpty()) songs
                else doSearch(query, YoutubeSearchQueryHandlerFactory.VIDEOS)
            } else {
                doSearch(query, YoutubeSearchQueryHandlerFactory.VIDEOS)
            }
        }

    suspend fun searchWithFilter(query: String, filterKey: String): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            val filter = when (filterKey) {
                "music" -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                "music_video" -> YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
                "live" -> YoutubeSearchQueryHandlerFactory.STREAMS
                else -> YoutubeSearchQueryHandlerFactory.VIDEOS
            }
            doSearch(query, filter)
        }

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        start()
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val options = mutableListOf<StreamOption>()

        // جودات الفيديو اللي فيها صوت وصورة معاً (360p / 720p)
        val muxed = info.videoStreams
            .filter { it.isUrl && !it.content.isNullOrBlank() && !it.isVideoOnly }
            .sortedByDescending { it.resolution.substringBefore('p').toIntOrNull() ?: 0 }

        muxed.forEach { s ->
            val res = s.resolution.substringBefore('p').toIntOrNull() ?: 0
            options.add(
                StreamOption(
                    label = "فيديو ${s.resolution} • مع الصوت",
                    url = s.content,
                    isAudio = false,
                    extension = s.format?.suffix ?: "mp4",
                    sortValue = res
                )
            )
        }

        // لو مفيش جودة مدموجة، نعرض الفيديو المتاح
        if (options.isEmpty()) {
            val videos = info.videoStreams
                .filter { it.isUrl && !it.content.isNullOrBlank() }
                .sortedByDescending { it.resolution.substringBefore('p').toIntOrNull() ?: 0 }
                .distinctBy { it.resolution }

            videos.forEach { s ->
                val res = s.resolution.substringBefore('p').toIntOrNull() ?: 0
                options.add(
                    StreamOption(
                        label = "فيديو ${s.resolution}",
                        url = s.content,
                        isAudio = false,
                        extension = s.format?.suffix ?: "mp4",
                        sortValue = res
                    )
                )
            }
        }

        // جودات الصوت فقط (MP3 / M4A)
        info.audioStreams
            .filter { it.isUrl && !it.content.isNullOrBlank() }
            .sortedByDescending { it.averageBitrate }
            .take(5)
            .forEach { s ->
                options.add(
                    StreamOption(
                        label = "صوت فقط • ${s.averageBitrate} kbps",
                        url = s.content,
                        isAudio = true,
                        extension = s.format?.suffix ?: "m4a",
                        sortValue = s.averageBitrate
                    )
                )
            }

        StreamData(info.name ?: "", options)
    }
}
