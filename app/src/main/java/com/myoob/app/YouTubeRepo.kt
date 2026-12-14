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

        val result = mutableListOf<VideoItem>()
        val items = extractor.initialPage.items

        for (item in items) {
            if (item is StreamInfoItem) {
                val videoId = Regex("(?:v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})")
                    .find(item.url)?.groupValues?.getOrNull(1)

                val thumbUrl = if (videoId != null) {
                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                } else {
                    item.thumbnails.lastOrNull()?.url ?: item.thumbnails.firstOrNull()?.url
                }

                result.add(
                    VideoItem(
                        title = item.name ?: "",
                        channel = item.uploaderName ?: "",
                        url = item.url,
                        durationSec = item.duration,
                        thumbnail = thumbUrl
                    )
                )
            }
        }
        return result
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
            try {
                doSearch(q, YoutubeSearchQueryHandlerFactory.VIDEOS)
            } catch (e: Exception) {
                emptyList()
            }
        }

    suspend fun search(query: String, music: Boolean = false): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            try {
                val q = if (music) "$query أغنية" else query
                doSearch(q, YoutubeSearchQueryHandlerFactory.VIDEOS)
            } catch (e: Exception) {
                emptyList()
            }
        }

    suspend fun searchWithFilter(query: String, filterKey: String): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            val q = when (filterKey) {
                "music" -> "$query أغنية"
                "music_video" -> "$query كليب"
                "live" -> "$query بث مباشر"
                else -> query
            }
            doSearch(q, YoutubeSearchQueryHandlerFactory.VIDEOS)
        }

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        start()
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val options = mutableListOf<StreamOption>()

        val muxedOptions = mutableListOf<Pair<Int, StreamOption>>()
        val videoOnlyOptions = mutableListOf<Pair<Int, StreamOption>>()

        for (s in info.videoStreams) {
            if (!s.isUrl) continue
            val content = s.content
            if (content.isNullOrBlank()) continue

            val res = s.resolution.substringBefore('p').toIntOrNull() ?: 0
            val suffix = s.format?.suffix ?: "mp4"

            if (!s.isVideoOnly) {
                muxedOptions.add(
                    res to StreamOption(
                        label = "فيديو ${s.resolution} • مع الصوت",
                        url = content,
                        isAudio = false,
                        extension = suffix,
                        sortValue = res
                    )
                )
            } else {
                videoOnlyOptions.add(
                    res to StreamOption(
                        label = "فيديو ${s.resolution} (بدون صوت)",
                        url = content,
                        isAudio = false,
                        extension = suffix,
                        sortValue = res
                    )
                )
            }
        }

        val chosenVideos = if (muxedOptions.isNotEmpty()) muxedOptions else videoOnlyOptions
        chosenVideos.sortByDescending { it.first }
        for (pair in chosenVideos) {
            options.add(pair.second)
        }

        val audioOptions = mutableListOf<Pair<Int, StreamOption>>()
        for (a in info.audioStreams) {
            if (!a.isUrl) continue
            val content = a.content
            if (content.isNullOrBlank()) continue

            val bitrate = a.averageBitrate
            val suffix = a.format?.suffix ?: "m4a"
            audioOptions.add(
                bitrate to StreamOption(
                    label = "صوت فقط • $bitrate kbps",
                    url = content,
                    isAudio = true,
                    extension = suffix,
                    sortValue = bitrate
                )
            )
        }

        audioOptions.sortByDescending { it.first }
        var count = 0
        for (pair in audioOptions) {
            if (count >= 5) break
            options.add(pair.second)
            count++
        }

        StreamData(info.name ?: "", options)
    }
}
