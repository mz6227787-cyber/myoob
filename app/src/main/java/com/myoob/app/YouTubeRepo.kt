package com.myoob.app

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class VideoItem(
    val title: String,
    val channel: String,
    val url: String,
    val durationSec: Long,
    val thumbnail: String?,
    val channelAvatar: String? = null
)

data class StreamOption(
    val label: String,
    val url: String,
    val audioUrl: String? = null,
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
                val videoId = Regex("(?:v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})")
                    .find(item.url)?.groupValues?.getOrNull(1)

                val thumbUrl = if (videoId != null) {
                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                } else {
                    item.thumbnails?.lastOrNull()?.url ?: item.thumbnails?.firstOrNull()?.url
                }

                val avatarUrl = try {
                    val avatars = item.uploaderAvatars
                    if (avatars != null && avatars.isNotEmpty()) avatars[avatars.size - 1].url else null
                } catch (e: Throwable) {
                    null
                }

                result.add(
                    VideoItem(
                        title = item.name ?: "",
                        channel = item.uploaderName ?: "",
                        url = item.url,
                        durationSec = item.duration,
                        thumbnail = thumbUrl,
                        channelAvatar = avatarUrl
                    )
                )
            }
        }
        return result
    }

    suspend fun trending(category: String = ""): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            val filter: String
            val q = when (category) {
                "music" -> {
                    filter = YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                    "أغاني عربية مشهورة"
                }
                "gaming" -> {
                    filter = YoutubeSearchQueryHandlerFactory.VIDEOS
                    "ألعاب جيمنج"
                }
                "movies" -> {
                    filter = YoutubeSearchQueryHandlerFactory.VIDEOS
                    "أفلام ومسلسلات"
                }
                "news" -> {
                    filter = YoutubeSearchQueryHandlerFactory.VIDEOS
                    "أخبار"
                }
                "sports" -> {
                    filter = YoutubeSearchQueryHandlerFactory.VIDEOS
                    "رياضة وكرة قدم"
                }
                else -> {
                    filter = YoutubeSearchQueryHandlerFactory.VIDEOS
                    "فيديوهات ترند"
                }
            }
            try {
                doSearch(q, filter)
            } catch (e: Exception) {
                emptyList()
            }
        }

    suspend fun search(query: String, music: Boolean = false): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            try {
                if (music) doSearch(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
                else doSearch(query, YoutubeSearchQueryHandlerFactory.VIDEOS)
            } catch (e: Exception) {
                emptyList()
            }
        }

    suspend fun searchWithFilter(query: String, filterKey: String): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            val filter = when (filterKey) {
                "music" -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                "music_video" -> YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
                "live" -> YoutubeSearchQueryHandlerFactory.VIDEOS
                else -> YoutubeSearchQueryHandlerFactory.VIDEOS
            }
            doSearch(query, filter)
        }

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest(url)
        request.addOption("-J")
        request.addOption("--no-playlist")
        request.addOption("--no-warnings")
        request.addOption(
            "--extractor-args",
            "youtube:player_client=android_vr,ios,web_safari"
        )

        val response = YoutubeDL.getInstance().execute(request)
        val rawOut = response.out ?: ""
        val startIdx = rawOut.indexOf("{")
        val endIdx = rawOut.lastIndexOf("}")
        val jsonStr = if (startIdx >= 0 && endIdx > startIdx) {
            rawOut.substring(startIdx, endIdx + 1)
        } else {
            rawOut
        }

        val root = JSONObject(jsonStr)
        val title = root.optString("title", "")
        val formatsArr = root.optJSONArray("formats") ?: JSONArray()

        val videoMap = mutableMapOf<Int, Triple<Int, Boolean, StreamOption>>()
        val audioList = mutableListOf<Triple<Int, String, String>>()
        var bestAudioUrl: String? = null
        var bestAudioScore = -1

        for (i in 0 until formatsArr.length()) {
            val fmt = formatsArr.optJSONObject(i) ?: continue
            val directUrl = fmt.optString("url", "")
            if (directUrl.isBlank()) continue

            val protocol = fmt.optString("protocol", "")
            val ext = fmt.optString("ext", "mp4")
            if (protocol.contains("mhtml") || ext == "mhtml") continue

            val vcodec = fmt.optString("vcodec", "none")
            val acodec = fmt.optString("acodec", "none")
            val hasVideo = vcodec.isNotBlank() && vcodec != "none"
            val hasAudio = acodec.isNotBlank() && acodec != "none"

            if (hasAudio && !hasVideo) {
                val abr = fmt.optInt("abr", 0).let {
                    if (it > 0) it else fmt.optInt("tbr", 128) / 10
                }
                var score = abr
                if (ext == "m4a" || ext == "mp4") score += 50
                audioList.add(Triple(score, directUrl, ext))
                if (score > bestAudioScore) {
                    bestAudioScore = score
                    bestAudioUrl = directUrl
                }
            } else if (hasVideo) {
                val height = fmt.optInt("height", 0).let { h ->
                    if (h > 0) h else {
                        val res = fmt.optString("resolution", "")
                        res.substringBefore('p').toIntOrNull() ?: 0
                    }
                }
                if (height <= 0) continue

                val fps = fmt.optInt("fps", 30)
                val tbr = fmt.optInt("tbr", 0)
                var score = tbr
                if (hasAudio) score += 1_000_000
                if (ext == "mp4") score += 500_000
                if (fps >= 60) score += 200_000

                val label = if (fps >= 60) "${height}p60" else "${height}p"
                val opt = StreamOption(
                    label = label,
                    url = directUrl,
                    audioUrl = null,
                    isAudio = false,
                    extension = ext,
                    sortValue = height * 100 + fps
                )
                val existing = videoMap[height]
                if (existing == null || score > existing.first) {
                    videoMap[height] = Triple(score, hasAudio, opt)
                }
            }
        }

        val options = mutableListOf<StreamOption>()
        val videoEntries = videoMap.values.sortedByDescending { it.third.sortValue }
        for ((_, isMuxed, vOpt) in videoEntries) {
            val finalOpt = if (!isMuxed && bestAudioUrl != null) {
                vOpt.copy(audioUrl = bestAudioUrl)
            } else {
                vOpt
            }
            options.add(finalOpt)
        }

        audioList.sortByDescending { it.first }
        val seenAudio = mutableSetOf<String>()
        var addedAudio = 0
        for ((_, aUrl, aExt) in audioList) {
            if (seenAudio.add(aExt) || addedAudio < 2) {
                options.add(
                    StreamOption(
                        label = "صوت فقط • ${if (aExt == "m4a" || aExt == "mp4") "AAC" else "OPUS"}",
                        url = aUrl,
                        audioUrl = null,
                        isAudio = true,
                        extension = aExt,
                        sortValue = 0
                    )
                )
                addedAudio++
                if (addedAudio >= 3) break
            }
        }

        if (options.isEmpty()) {
            throw IllegalStateException("تعذر جلب روابط التشغيل")
        }

        StreamData(title, options)
    }
}
