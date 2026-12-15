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
            val decoded = URLDecoder.decode(cipher, "UTF-8")
            val u = Regex("(?:^|&)url=([^&]+)").find(decoded)?.groupValues?.getOrNull(1) ?: ""
            if (u.isNotBlank()) URLDecoder.decode(u, "UTF-8") else ""
        } catch (e: Throwable) {
            ""
        }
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
            ),
            Triple(
                "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                "2.0",
                "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) Version/6.0 TV Safari/537.36"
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
                }
            }
            val bodyJson = JSONObject().apply {
                put("context", JSONObject().put("client", clientObj))
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }.toString()

            val urlEndpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
            val respText = DownloaderImpl.instance.postJson(
                urlEndpoint,
                bodyJson,
                mapOf("User-Agent" to ua)
            ) ?: continue

            val root = runCatching { JSONObject(respText) }.getOrNull() ?: continue
            val streamingData = root.optJSONObject("streamingData") ?: continue
            val title = root.optJSONObject("videoDetails")?.optString("title") ?: ""

            val options = mutableListOf<StreamOption>()
            val muxed = mutableListOf<Pair<Int, StreamOption>>()
            val videoOnly = mutableListOf<Pair<Int, StreamOption>>()
            val audio = mutableListOf<Pair<Int, StreamOption>>()

            fun parseFormat(fmt: JSONObject, isAdaptive: Boolean) {
                val directUrl = parseCipherUrl(fmt)
                if (directUrl.isBlank()) return
                val mime = fmt.optString("mimeType", "")
                val bitrate = fmt.optInt("bitrate", 128)
                val qualityLabel = fmt.optString("qualityLabel", "")
                val isAudio = mime.startsWith("audio/")
                val isVideo = mime.startsWith("video/")
                val ext = when {
                    mime.contains("mp4") -> if (isAudio) "m4a" else "mp4"
                    mime.contains("webm") -> "webm"
                    else -> if (isAudio) "m4a" else "mp4"
                }

                if (isAudio) {
                    audio.add(
                        bitrate to StreamOption(
                            label = "صوت فقط • ${bitrate / 1000} kbps",
                            url = directUrl,
                            isAudio = true,
                            extension = ext,
                            sortValue = bitrate
                        )
                    )
                } else if (isVideo) {
                    val height = qualityLabel.substringBefore('p').toIntOrNull() ?: 0
                    if (!isAdaptive) {
                        muxed.add(
                            height to StreamOption(
                                label = "فيديو ${qualityLabel.ifBlank { "فيديو" }} • مع الصوت",
                                url = directUrl,
                                isAudio = false,
                                extension = ext,
                                sortValue = height
                            )
                        )
                    } else {
                        videoOnly.add(
                            height to StreamOption(
                                label = "فيديو ${qualityLabel.ifBlank { "فيديو" }} (بدون صوت)",
                                url = directUrl,
                                isAudio = false,
                                extension = ext,
                                sortValue = height
                            )
                        )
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

            val chosen = if (muxed.isNotEmpty()) muxed else videoOnly
            chosen.sortByDescending { it.first }
            val seen = mutableSetOf<Int>()
            for (pair in chosen) {
                if (seen.add(pair.first)) options.add(pair.second)
            }

            if (audio.isNotEmpty()) {
                audio.sortByDescending { it.first }
                val seenA = mutableSetOf<Int>()
                var added = 0
                for (pair in audio) {
                    val key = pair.first / 16000
                    if (seenA.add(key)) {
                        options.add(pair.second)
                        added++
                        if (added >= 4) break
                    }
                }
            }

            if (options.isNotEmpty()) {
                return StreamData(title, options)
            }
        }
        return null
    }

    private fun fetchViaPiped(videoId: String): StreamData? {
        val instances = listOf(
            "https://pipedapi.kavin.rocks/streams/$videoId",
            "https://pipedapi.adminforge.de/streams/$videoId",
            "https://api.piped.private.coffee/streams/$videoId",
            "https://pipedapi.reallyaweso.me/streams/$videoId"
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

            val vArr = root.optJSONArray("videoStreams")
            if (vArr != null) {
                val muxedList = mutableListOf<Pair<Int, StreamOption>>()
                val onlyList = mutableListOf<Pair<Int, StreamOption>>()
                for (i in 0 until vArr.length()) {
                    val obj = vArr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "")
                    if (url.isBlank()) continue
                    val quality = obj.optString("quality", "720p")
                    val mime = obj.optString("mimeType", "video/mp4")
                    val isVideoOnly = obj.optBoolean("videoOnly", false)
                    val height = quality.substringBefore('p').toIntOrNull() ?: 0
                    val ext = if (mime.contains("webm")) "webm" else "mp4"

                    val opt = StreamOption(
                        label = if (!isVideoOnly) "فيديو $quality • مع الصوت" else "فيديو $quality (بدون صوت)",
                        url = url,
                        isAudio = false,
                        extension = ext,
                        sortValue = height
                    )
                    if (!isVideoOnly) muxedList.add(height to opt) else onlyList.add(height to opt)
                }
                val chosen = if (muxedList.isNotEmpty()) muxedList else onlyList
                chosen.sortByDescending { it.first }
                val seen = mutableSetOf<Int>()
                for (pair in chosen) {
                    if (seen.add(pair.first)) options.add(pair.second)
                }
            }

            val aArr = root.optJSONArray("audioStreams")
            if (aArr != null) {
                val audioList = mutableListOf<Pair<Int, StreamOption>>()
                for (i in 0 until aArr.length()) {
                    val obj = aArr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "")
                    if (url.isBlank()) continue
                    val bitrate = obj.optInt("bitrate", 128000) / 1000
                    val mime = obj.optString("mimeType", "audio/mp4")
                    val ext = if (mime.contains("webm")) "webm" else "m4a"
                    audioList.add(
                        bitrate to StreamOption(
                            label = "صوت فقط • $bitrate kbps",
                            url = url,
                            isAudio = true,
                            extension = ext,
                            sortValue = bitrate
                        )
                    )
                }
                audioList.sortByDescending { it.first }
                var added = 0
                for (pair in audioList) {
                    options.add(pair.second)
                    added++
                    if (added >= 4) break
                }
            }

            if (options.isNotEmpty()) {
                return StreamData(title, options)
            }
        }
        return null
    }

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        start()
        val vid = extractVideoId(url)

        if (vid != null) {
            val fast = fetchViaInnerTube(vid)
            if (fast != null && fast.options.isNotEmpty()) {
                return@withContext fast
            }
        }

        if (vid != null) {
            val piped = fetchViaPiped(vid)
            if (piped != null && piped.options.isNotEmpty()) {
                return@withContext piped
            }
        }

        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val options = mutableListOf<StreamOption>()
        val muxedOptions = mutableListOf<Pair<Int, StreamOption>>()
        val videoOnlyOptions = mutableListOf<Pair<Int, StreamOption>>()

        for (s in info.videoStreams) {
            if (!s.isUrl) continue
            val content = s.content
            if (content.isNullOrBlank()) continue
            val resStr = s.resolution ?: ""
            val res = resStr.substringBefore('p').toIntOrNull() ?: 0
            val suffix = s.format?.suffix ?: "mp4"

            if (!s.isVideoOnly) {
                muxedOptions.add(
                    res to StreamOption(
                        label = "فيديو $resStr • مع الصوت",
                        url = content,
                        isAudio = false,
                        extension = suffix,
                        sortValue = res
                    )
                )
            } else {
                videoOnlyOptions.add(
                    res to StreamOption(
                        label = "فيديو $resStr (بدون صوت)",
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
        val seen = mutableSetOf<Int>()
        for (pair in chosenVideos) {
            if (seen.add(pair.first)) options.add(pair.second)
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

        if (options.isEmpty()) {
            throw IllegalStateException("تعذر جلب روابط التشغيل من كل المصادر")
        }
        StreamData(info.name ?: "", options)
    }
}
