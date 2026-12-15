package com.myoob.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.URLDecoder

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

    private fun extractVideoId(url: String): String? {
        return Regex("(?:v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})")
            .find(url)?.groupValues?.getOrNull(1)
    }

    private fun parseCipherUrl(fmt: JSONObject): String {
        val direct = fmt.optString("url", "")
        if (direct.isNotBlank()) return direct
        val cipher = fmt.optString("signatureCipher", "")
        if (cipher.isBlank()) return ""

        return try {
            var urlVal = ""
            var hasS = false
            for (p in cipher.split("&")) {
                val idx = p.indexOf('=')
                if (idx > 0) {
                    val k = p.substring(0, idx)
                    val v = p.substring(idx + 1)
                    if (k == "url") urlVal = URLDecoder.decode(v, "UTF-8")
                    if (k == "s") hasS = true
                }
            }
            if (hasS) "" else urlVal
        } catch (e: Throwable) {
            ""
        }
    }

    private fun buildInnerTubeData(root: JSONObject): StreamData? {
        val streamingData = root.optJSONObject("streamingData") ?: return null
        val title = root.optJSONObject("videoDetails")?.optString("title") ?: ""

        val bestVideoByRes = mutableMapOf<Int, Pair<Int, StreamOption>>()
        val audioList = mutableListOf<Pair<Int, String>>() // bitrate -> url
        var bestAudioUrl: String? = null
        var bestAudioScore = -1

        fun parseFormat(fmt: JSONObject, isAdaptive: Boolean) {
            val directUrl = parseCipherUrl(fmt)
            if (directUrl.isBlank()) return

            val mime = fmt.optString("mimeType", "")
            val bitrate = fmt.optInt("bitrate", 128)
            val qualityLabel = fmt.optString("qualityLabel", "")
            val fps = fmt.optInt("fps", 30)
            val isAudio = mime.startsWith("audio/")
            val isVideo = mime.startsWith("video/")
            val suffix = when {
                mime.contains("mp4") -> if (isAudio) "m4a" else "mp4"
                mime.contains("webm") -> "webm"
                else -> if (isAudio) "m4a" else "mp4"
            }

            if (isAudio) {
                audioList.add(bitrate to directUrl)
                var audioScore = bitrate
                if (suffix.contains("mp4") || suffix.contains("m4a")) audioScore += 50000
                if (audioScore > bestAudioScore) {
                    bestAudioScore = audioScore
                    bestAudioUrl = directUrl
                }
            } else if (isVideo) {
                val height = qualityLabel.substringBefore('p').toIntOrNull() ?: 0
                if (height <= 0) return

                var score = bitrate
                if (!isAdaptive) score += 1000000
                if (suffix.contains("mp4")) score += 500000
                if (fps >= 60) score += 200000

                val label = if (fps >= 60) "${height}p60" else "${height}p"
                val opt = StreamOption(
                    label = label,
                    url = directUrl,
                    audioUrl = if (isAdaptive) bestAudioUrl else null,
                    isAudio = false,
                    extension = suffix,
                    sortValue = height * 100 + fps
                )
                val existing = bestVideoByRes[height]
                if (existing == null || score > existing.first) {
                    bestVideoByRes[height] = score to opt
                }
            }
        }

        streamingData.optJSONArray("formats")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseFormat(obj, false)
            }
        }
        streamingData.optJSONArray("adaptiveFormats")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseFormat(obj, true)
            }
        }

        // بعد ما جبنا bestAudioUrl، نضمن ربطه بأي فيديو VideoOnly
        val options = mutableListOf<StreamOption>()
        val videoEntries = bestVideoByRes.values.map { it.second }.sortedByDescending { it.sortValue }
        for (v in videoEntries) {
            if (!v.isAudio && v.audioUrl == null && bestAudioUrl != null) {
                options.add(v.copy(audioUrl = bestAudioUrl))
            } else {
                options.add(v)
            }
        }

        val seenAudioBitrates = mutableSetOf<Int>()
        audioList.sortByDescending { it.first }
        var addedAudio = 0
        for ((br, url) in audioList) {
            val key = br / 16000
            if (seenAudioBitrates.add(key)) {
                options.add(
                    StreamOption(
                        label = "صوت فقط • ${br / 1000} kbps",
                        url = url,
                        audioUrl = null,
                        isAudio = true,
                        extension = "m4a",
                        sortValue = br
                    )
                )
                addedAudio++
                if (addedAudio >= 3) break
            }
        }

        if (options.isEmpty()) return null
        return StreamData(title, options)
    }

    private fun fetchViaInnerTube(videoId: String): StreamData? {
        val clients = listOf(
            Triple(
                "ANDROID_VR",
                "1.60.19",
                "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            ),
            Triple(
                "IOS",
                "19.29.1",
                "com.google.ios.youtube/19.29.1 (iPhone14,3; U; CPU iOS 15_6 like Mac OS X)"
            ),
            Triple(
                "ANDROID_TESTSUITE",
                "1.9",
                "com.google.android.youtube/1.9 (Linux; U; Android 11) gzip"
            )
        )

        for ((clientName, clientVersion, ua) in clients) {
            val clientObj = JSONObject().apply {
                put("clientName", clientName)
                put("clientVersion", clientVersion)
                put("hl", "ar")
                put("gl", "EG")
                if (clientName == "ANDROID_VR") {
                    put("androidSdkVersion", 32)
                    put("osName", "Android")
                    put("osVersion", "12L")
                    put("deviceMake", "Oculus")
                    put("deviceModel", "Quest 3")
                } else if (clientName == "IOS") {
                    put("deviceMake", "Apple")
                    put("deviceModel", "iPhone14,3")
                    put("osName", "iPhone")
                    put("osVersion", "15.6.0.19G71")
                }
            }

            val bodyJson = JSONObject().apply {
                put("context", JSONObject().put("client", clientObj))
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }.toString()

            val respText = DownloaderImpl.instance.postJson(
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                bodyJson,
                mapOf("User-Agent" to ua)
            ) ?: continue

            val root = runCatching { JSONObject(respText) }.getOrNull() ?: continue
            val data = buildInnerTubeData(root)
            if (data != null && data.options.any { !it.isAudio }) {
                return data
            }
        }
        return null
    }

    private fun fetchViaPiped(videoId: String): StreamData? {
        val instances = listOf(
            "https://pipedapi.kavin.rocks/streams/$videoId",
            "https://pipedapi.adminforge.de/streams/$videoId"
        )
        for (inst in instances) {
            val resp = runCatching { DownloaderImpl.instance.openStream(inst) }.getOrNull() ?: continue
            if (!resp.isSuccessful) {
                resp.close()
                continue
            }
            val bodyStr = runCatching { resp.body?.string() }.getOrNull()
            resp.close()
            if (bodyStr.isNullOrBlank()) continue

            val root = runCatching { JSONObject(bodyStr) }.getOrNull() ?: continue
            val title = root.optString("title", "")
            val options = mutableListOf<StreamOption>()

            var bestAudioUrl: String? = null
            var bestAudioScore = -1
            val audioList = mutableListOf<Pair<Int, String>>()

            root.optJSONArray("audioStreams")?.let { aArr ->
                for (i in 0 until aArr.length()) {
                    val obj = aArr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "")
                    if (url.isBlank()) continue
                    val bitrate = obj.optInt("bitrate", 128000) / 1000
                    val mime = obj.optString("mimeType", "audio/mp4")
                    val score = bitrate + if (mime.contains("mp4")) 50 else 0
                    audioList.add(bitrate to url)
                    if (score > bestAudioScore) {
                        bestAudioScore = score
                        bestAudioUrl = url
                    }
                }
            }

            val bestVideoByHeight = mutableMapOf<Int, Pair<Int, StreamOption>>()
            root.optJSONArray("videoStreams")?.let { vArr ->
                for (i in 0 until vArr.length()) {
                    val obj = vArr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "")
                    if (url.isBlank()) continue
                    val quality = obj.optString("quality", "720p")
                    val mime = obj.optString("mimeType", "video/mp4")
                    val isVideoOnly = obj.optBoolean("videoOnly", false)
                    val fps = obj.optInt("fps", 30)
                    val bitrate = obj.optInt("bitrate", 0)
                    val height = quality.substringBefore('p').toIntOrNull() ?: 0
                    if (height <= 0) continue
                    val ext = if (mime.contains("webm")) "webm" else "mp4"

                    var score = bitrate
                    if (!isVideoOnly) score += 1000000
                    if (ext == "mp4") score += 500000
                    if (fps >= 60) score += 200000

                    val label = if (fps >= 60) "${height}p60" else "${height}p"
                    val opt = StreamOption(
                        label = label,
                        url = url,
                        audioUrl = if (isVideoOnly) bestAudioUrl else null,
                        isAudio = false,
                        extension = ext,
                        sortValue = height * 100 + fps
                    )
                    val existing = bestVideoByHeight[height]
                    if (existing == null || score > existing.first) {
                        bestVideoByHeight[height] = score to opt
                    }
                }
            }

            val videoEntries = bestVideoByHeight.values.map { it.second }.sortedByDescending { it.sortValue }
            for (v in videoEntries) {
                if (v.audioUrl == null && bestAudioUrl != null) {
                    options.add(v.copy(audioUrl = bestAudioUrl))
                } else {
                    options.add(v)
                }
            }

            audioList.sortByDescending { it.first }
            var added = 0
            for ((br, url) in audioList) {
                options.add(
                    StreamOption(
                        label = "صوت فقط • $br kbps",
                        url = url,
                        audioUrl = null,
                        isAudio = true,
                        extension = "m4a",
                        sortValue = br
                    )
                )
                added++
                if (added >= 3) break
            }

            if (options.any { !it.isAudio }) {
                return StreamData(title, options)
            }
        }
        return null
    }

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        start()
        val vid = extractVideoId(url)

        // 1) NewPipeExtractor مع Rhino (يجيب كل الجودات من 144p لـ 2160p ويفك التشفير)
        var npError: Throwable? = null
        try {
            val info = StreamInfo.getInfo(ServiceList.YouTube, url)
            val title = info.name ?: ""

            var bestAudioUrl: String? = null
            var bestAudioScore = -1
            val audioOptions = mutableListOf<Pair<Int, StreamOption>>()

            for (a in info.audioStreams) {
                if (!a.isUrl) continue
                val content = a.content ?: continue
                if (content.isBlank()) continue
                val bitrate = a.averageBitrate
                val suffix = a.format?.suffix ?: "m4a"
                val score = bitrate + if (suffix.contains("mp4") || suffix.contains("m4a")) 50000 else 0
                if (score > bestAudioScore) {
                    bestAudioScore = score
                    bestAudioUrl = content
                }
                audioOptions.add(
                    bitrate to StreamOption(
                        label = "صوت فقط • $bitrate kbps",
                        url = content,
                        audioUrl = null,
                        isAudio = true,
                        extension = suffix,
                        sortValue = bitrate
                    )
                )
            }

            val bestVideoByHeight = mutableMapOf<Int, Pair<Int, StreamOption>>()

            for (s in info.videoStreams) {
                if (!s.isUrl) continue
                val content = s.content ?: continue
                if (content.isBlank()) continue
                val resStr = s.resolution ?: continue
                val height = resStr.substringBefore('p').toIntOrNull() ?: 0
                if (height <= 0) continue

                val fps = try { s.fps } catch (e: Throwable) { 30 }
                val bitrate = try { s.bitrate } catch (e: Throwable) { 0 }
                val suffix = s.format?.suffix ?: "mp4"
                val isVideoOnly = s.isVideoOnly

                var score = bitrate
                if (!isVideoOnly) score += 1000000
                if (suffix.contains("mp4")) score += 500000
                if (fps >= 60) score += 200000

                val label = if (fps >= 60) "${height}p60" else "${height}p"
                val opt = StreamOption(
                    label = label,
                    url = content,
                    audioUrl = if (isVideoOnly) bestAudioUrl else null,
                    isAudio = false,
                    extension = suffix,
                    sortValue = height * 100 + fps
                )
                val existing = bestVideoByHeight[height]
                if (existing == null || score > existing.first) {
                    bestVideoByHeight[height] = score to opt
                }
            }

            val options = mutableListOf<StreamOption>()
            val videoEntries = bestVideoByHeight.values.map { it.second }.sortedByDescending { it.sortValue }
            for (v in videoEntries) {
                if (v.audioUrl == null && bestAudioUrl != null) {
                    options.add(v.copy(audioUrl = bestAudioUrl))
                } else {
                    options.add(v)
                }
            }

            audioOptions.sortByDescending { it.first }
            var count = 0
            for (pair in audioOptions) {
                if (count >= 3) break
                options.add(pair.second)
                count++
            }

            if (options.any { !it.isAudio }) {
                return@withContext StreamData(title, options)
            }
        } catch (t: Throwable) {
            npError = t
        }

        // 2) InnerTube احتياطي
        if (vid != null) {
            val fast = fetchViaInnerTube(vid)
            if (fast != null) return@withContext fast
        }

        // 3) Piped احتياطي
        if (vid != null) {
            val piped = fetchViaPiped(vid)
            if (piped != null) return@withContext piped
        }

        throw npError ?: IllegalStateException("تعذر جلب روابط التشغيل")
    }
}
