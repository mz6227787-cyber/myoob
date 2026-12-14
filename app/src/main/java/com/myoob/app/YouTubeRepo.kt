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
            if (music) {
                val songs = try {
                    doSearch(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
                } catch (e: Exception) {
                    emptyList()
                }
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
        val options = mutableListOf<StreamOption>()

        val infoObj: Any? = try {
            val streamingServiceClass = Class.forName("org.schabi.newpipe.extractor.StreamingService")
            val method = StreamInfo::class.java.getMethod(
                "getInfo",
                streamingServiceClass,
                String::class.java
            )
            method.invoke(null, ServiceList.YouTube, url)
        } catch (e: Throwable) {
            try {
                val method = StreamInfo::class.java.getMethod("getInfo", String::class.java)
                method.invoke(null, url)
            } catch (e2: Throwable) {
                null
            }
        }

        if (infoObj == null) {
            return@withContext StreamData("", emptyList())
        }

        val title = try {
            infoObj.javaClass.getMethod("getName").invoke(infoObj) as? String
        } catch (e: Throwable) {
            null
        } ?: ""

        val videoList: List<Any> = try {
            @Suppress("UNCHECKED_CAST")
            infoObj.javaClass.getMethod("getVideoStreams").invoke(infoObj) as? List<Any>
        } catch (e: Throwable) {
            null
        } ?: emptyList()

        val muxedList = mutableListOf<Pair<Int, StreamOption>>()
        val videoOnlyList = mutableListOf<Pair<Int, StreamOption>>()

        for (v in videoList) {
            val isUrl = try {
                v.javaClass.getMethod("isUrl").invoke(v) as? Boolean
            } catch (e: Throwable) {
                null
            } ?: false
            if (!isUrl) continue

            val content = try {
                v.javaClass.getMethod("getContent").invoke(v) as? String
            } catch (e: Throwable) {
                null
            } ?: ""
            if (content.isBlank()) continue

            val isVideoOnly = try {
                v.javaClass.getMethod("isVideoOnly").invoke(v) as? Boolean
            } catch (e: Throwable) {
                null
            } ?: false

            val resolution = try {
                v.javaClass.getMethod("getResolution").invoke(v) as? String
            } catch (e: Throwable) {
                null
            } ?: "720p"

            val resInt = resolution.substringBefore('p').toIntOrNull() ?: 0

            val suffix = try {
                val fmt = v.javaClass.getMethod("getFormat").invoke(v)
                fmt?.javaClass?.getMethod("getSuffix")?.invoke(fmt) as? String
            } catch (e: Throwable) {
                null
            } ?: "mp4"

            val option = StreamOption(
                label = if (!isVideoOnly) "فيديو $resolution • مع الصوت" else "فيديو $resolution",
                url = content,
                isAudio = false,
                extension = suffix,
                sortValue = resInt
            )

            if (!isVideoOnly) {
                muxedList.add(resInt to option)
            } else {
                videoOnlyList.add(resInt to option)
            }
        }

        if (muxedList.isNotEmpty()) {
            muxedList.sortByDescending { pair -> pair.first }
            for (pair in muxedList) {
                options.add(pair.second)
            }
        } else {
            videoOnlyList.sortByDescending { pair -> pair.first }
            for (pair in videoOnlyList) {
                options.add(pair.second)
            }
        }

        val audioList: List<Any> = try {
            @Suppress("UNCHECKED_CAST")
            infoObj.javaClass.getMethod("getAudioStreams").invoke(infoObj) as? List<Any>
        } catch (e: Throwable) {
            null
        } ?: emptyList()

        val audioListSorted = mutableListOf<Pair<Int, StreamOption>>()

        for (a in audioList) {
            val isUrl = try {
                a.javaClass.getMethod("isUrl").invoke(a) as? Boolean
            } catch (e: Throwable) {
                null
            } ?: false
            if (!isUrl) continue

            val content = try {
                a.javaClass.getMethod("getContent").invoke(a) as? String
            } catch (e: Throwable) {
                null
            } ?: ""
            if (content.isBlank()) continue

            val bitrate = try {
                a.javaClass.getMethod("getAverageBitrate").invoke(a) as? Int
            } catch (e: Throwable) {
                null
            } ?: 128

            val suffix = try {
                val fmt = a.javaClass.getMethod("getFormat").invoke(a)
                fmt?.javaClass?.getMethod("getSuffix")?.invoke(fmt) as? String
            } catch (e: Throwable) {
                null
            } ?: "m4a"

            val option = StreamOption(
                label = "صوت فقط • $bitrate kbps",
                url = content,
                isAudio = true,
                extension = suffix,
                sortValue = bitrate
            )
            audioListSorted.add(bitrate to option)
        }

        audioListSorted.sortByDescending { pair -> pair.first }
        var addedAudio = 0
        for (pair in audioListSorted) {
            if (addedAudio >= 5) break
            options.add(pair.second)
            addedAudio++
        }

        StreamData(title, options)
    }
}
