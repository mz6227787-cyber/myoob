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
            .map {
                VideoItem(
                    title = it.name ?: "",
                    channel = it.uploaderName ?: "",
                    url = it.url,
                    durationSec = it.duration,
                    thumbnail = it.thumbnails.firstOrNull()?.url
                )
            }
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

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        start()
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val options = mutableListOf<StreamOption>()

        val videos = info.videoStreams
            .filter { it.isUrl }
            .associateBy { it.resolution.substringBefore('p').toIntOrNull() ?: 0 }

        videos.entries.sortedByDescending { it.key }.forEach { (res, s) ->
            options.add(
                StreamOption(
                    label = "فيديو " + s.resolution,
                    url = s.content,
                    isAudio = false,
                    extension = s.format?.suffix ?: "mp4",
                    sortValue = res
                )
            )
        }

        info.audioStreams
            .filter { it.isUrl }
            .sortedByDescending { it.averageBitrate }
            .forEach { s ->
                options.add(
                    StreamOption(
                        label = "صوت " + s.averageBitrate + " kbps",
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
