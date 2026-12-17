package com.myoob.app

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.net.URLDecoder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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

    private data class SearchCacheEntry(val createdAtMs: Long, val items: List<VideoItem>)
    private data class StreamCacheEntry(val createdAtMs: Long, val data: StreamData)

    private val searchCache = object : LinkedHashMap<String, SearchCacheEntry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SearchCacheEntry>?): Boolean =
            size > 40
    }
    private val streamCache = object : LinkedHashMap<String, StreamCacheEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, StreamCacheEntry>?): Boolean =
            size > 20
    }
    private var started = false

    @Synchronized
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
                val videoId = extractVideoId(item.url)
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

    suspend fun trending(category: String = ""): List<VideoItem> {
        val (query, filter) = when (category) {
            "music" -> "أغاني عربية مشهورة" to YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
            "gaming" -> "ألعاب جيمنج" to YoutubeSearchQueryHandlerFactory.VIDEOS
            "movies" -> "أفلام ومسلسلات" to YoutubeSearchQueryHandlerFactory.VIDEOS
            "news" -> "أخبار" to YoutubeSearchQueryHandlerFactory.VIDEOS
            "sports" -> "رياضة وكرة قدم" to YoutubeSearchQueryHandlerFactory.VIDEOS
            else -> "فيديوهات ترند" to YoutubeSearchQueryHandlerFactory.VIDEOS
        }
        return cachedSearch(query, filter)
    }

    suspend fun search(query: String, music: Boolean = false): List<VideoItem> =
        searchWithFilter(
            query,
            if (music) "music" else "video"
        )

    suspend fun searchWithFilter(query: String, filterKey: String): List<VideoItem> {
        val filter = when (filterKey) {
            "music" -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
            "music_video" -> YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
            else -> YoutubeSearchQueryHandlerFactory.VIDEOS
        }
        return cachedSearch(query, filter)
    }

    suspend fun related(item: VideoItem, filterKey: String = "video"): List<VideoItem> {
        val results = searchWithFilter(item.title, filterKey)
        val itemId = extractVideoId(item.url)
        return results
            .filterNot { it.url == item.url || (itemId != null && extractVideoId(it.url) == itemId) }
            .take(20)
    }

    private suspend fun cachedSearch(query: String, filter: String): List<VideoItem> {
        if (query.isBlank()) return emptyList()
        val key = "${filter}\u0000${query.trim().lowercase()}"
        val now = System.currentTimeMillis()
        synchronized(searchCache) {
            searchCache[key]?.let { cached ->
                if (now - cached.createdAtMs < SEARCH_CACHE_TTL_MS) return cached.items
                searchCache.remove(key)
            }
        }

        return withContext(Dispatchers.IO) {
            start()
            val items = withTimeoutOrNull(SEARCH_TIMEOUT_MS) { doSearch(query.trim(), filter) }
                ?: throw IOException("انتهت مهلة البحث")
            synchronized(searchCache) {
                searchCache[key] = SearchCacheEntry(System.currentTimeMillis(), items)
            }
            items
        }
    }

    private fun extractVideoId(url: String): String? {
        return Regex("(?:v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})")
            .find(url)?.groupValues?.getOrNull(1)
    }

    // دالة لتحويل JSONObject إلى Map<String, Any> لتجنب مشاكل optJSONObject
    private fun jsonToMap(json: JSONObject?): Map<String, Any> {
        if (json == null) return emptyMap()
        val map = mutableMapOf<String, Any>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.opt(key)
            if (value != null && value != JSONObject.NULL) {
                map[key] = value
            }
        }
        return map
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

    // 1) Piped API
    private fun fetchViaPiped(videoId: String): StreamData? {
        val instances = listOf(
            "https://pipedapi.kavin.rocks/streams/$videoId",
            "https://pipedapi.adminforge.de/streams/$videoId",
            "https://api.piped.private.coffee/streams/$videoId",
            "https://pipedapi.reallyaweso.me/streams/$videoId",
            "https://pipedapi.drgns.space/streams/$videoId",
            "https://pipedapi.leptons.xyz/streams/$videoId"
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

            val bestByHeight = mutableMapOf<Int, Pair<Int, StreamOption>>()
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
                    val existing = bestByHeight[height]
                    if (existing == null || score > existing.first) {
                        bestByHeight[height] = score to opt
                    }
                }
            }

            val videoEntries = bestByHeight.values.map { it.second }.sortedByDescending { it.sortValue }
            for (v in videoEntries) {
                options.add(
                    if (v.audioUrl == null && bestAudioUrl != null) v.copy(audioUrl = bestAudioUrl) else v
                )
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

    // 2) InnerTube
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
                put("params", "CgIQBg")
            }.toString()

            val (code, respText) = DownloaderImpl.instance.postJson(
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                bodyJson,
                mapOf("User-Agent" to ua)
            )
            if (code !in 200..299 || respText.isNullOrBlank()) continue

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
                            audioUrl = null,
                            isAudio = true,
                            extension = ext,
                            sortValue = bitrate
                        )
                    )
                } else if (isVideo) {
                    val height = qualityLabel.substringBefore('p').toIntOrNull() ?: 0
                    if (height <= 0) return
                    if (!isAdaptive) {
                        muxed.add(
                            height to StreamOption(
                                label = "${height}p • مع الصوت",
                                url = directUrl,
                                audioUrl = null,
                                isAudio = false,
                                extension = ext,
                                sortValue = height * 100
                            )
                        )
                    } else {
                        videoOnly.add(
                            height to StreamOption(
                                label = "${height}p",
                                url = directUrl,
                                audioUrl = null,
                                isAudio = false,
                                extension = ext,
                                sortValue = height * 100
                            )
                        )
                    }
                }
            }

            streamingData.optJSONArray("formats")?.let { arr ->
                for (i in 0 until arr.length()) {
                    parseFormat(arr.optJSONObject(i) ?: continue, false)
                }
            }
            streamingData.optJSONArray("adaptiveFormats")?.let { arr ->
                for (i in 0 until arr.length()) {
                    parseFormat(arr.optJSONObject(i) ?: continue, true)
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
                        if (added >= 3) break
                    }
                }
            }

            if (options.any { !it.isAudio }) {
                return StreamData(title, options)
            }
        }
        return null
    }

    // 3) NewPipeExtractor
    private fun fetchViaNewPipe(url: String): StreamData? {
        start()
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

        val bestByHeight = mutableMapOf<Int, Pair<Int, StreamOption>>()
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
            val existing = bestByHeight[height]
            if (existing == null || score > existing.first) {
                bestByHeight[height] = score to opt
            }
        }

        val options = mutableListOf<StreamOption>()
        val videoEntries = bestByHeight.values.map { it.second }.sortedByDescending { it.sortValue }
        for (v in videoEntries) {
            options.add(
                if (v.audioUrl == null && bestAudioUrl != null) v.copy(audioUrl = bestAudioUrl) else v
            )
        }

        audioOptions.sortByDescending { it.first }
        var count = 0
        for (pair in audioOptions) {
            if (count >= 3) break
            options.add(pair.second)
            count++
        }

        if (options.any { !it.isAudio }) return StreamData(title, options)
        return null
    }

    // 4) yt-dlp مع مهلة 20 ثانية
    private fun fetchViaYtDlp(url: String): StreamData? {
        val executor = Executors.newSingleThreadExecutor()
        return try {
            val future = executor.submit<StreamData?> {
                val request = YoutubeDLRequest(url)
                request.addOption("-J")
                request.addOption("--no-playlist")
                request.addOption("--no-warnings")
                request.addOption(
                    "--extractor-args",
                    "youtube:player_client=android_vr,ios,web_safari"
                )

                val response = YoutubeDL.getInstance().execute(request)
                val rawOut = response.out ?: return@submit null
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

                val bestByHeight = mutableMapOf<Int, Triple<Int, Boolean, StreamOption>>()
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
                        val abr = fmt.optInt("abr", 0).let { if (it > 0) it else fmt.optInt("tbr", 128) / 10 }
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
                        val existing = bestByHeight[height]
                        if (existing == null || score > existing.first) {
                            bestByHeight[height] = Triple(score, hasAudio, opt)
                        }
                    }
                }

                val options = mutableListOf<StreamOption>()
                val videoEntries = bestByHeight.values.sortedByDescending { it.third.sortValue }
                for ((_, isMuxed, vOpt) in videoEntries) {
                    options.add(
                        if (!isMuxed && bestAudioUrl != null) vOpt.copy(audioUrl = bestAudioUrl) else vOpt
                    )
                }

                audioList.sortByDescending { it.first }
                var added = 0
                for ((_, aUrl, aExt) in audioList) {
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
                    added++
                    if (added >= 3) break
                }

                if (options.any { !it.isAudio }) StreamData(title, options) else null
            }
            future.get(20, TimeUnit.SECONDS)
        } catch (e: Throwable) {
            try { executor.shutdownNow() } catch (_: Throwable) {}
            null
        } finally {
            try { executor.shutdownNow() } catch (_: Throwable) {}
        }
    }

    suspend fun streams(url: String): StreamData {
        synchronized(streamCache) {
            streamCache[url]?.let { cached ->
                if (System.currentTimeMillis() - cached.createdAtMs < STREAM_CACHE_TTL_MS) {
                    return cached.data
                }
                streamCache.remove(url)
            }
        }
        val vid = extractVideoId(url)
        val sources = mutableListOf<RaceSource>()
        if (vid != null) {
            sources.add(RaceSource("Piped", 0, 10_000) { fetchViaPiped(vid) })
            sources.add(RaceSource("InnerTube", 0, 10_000) { fetchViaInnerTube(vid) })
        }
        sources.add(RaceSource("NewPipe", 0, 15_000) { fetchViaNewPipe(url) })
        sources.add(RaceSource("yt-dlp", 2_000, 20_000) { fetchViaYtDlp(url) })
        val data = withTimeoutOrNull(STREAM_TIMEOUT_MS) { raceStreams(sources) }
            ?: throw IOException("انتهت مهلة جلب روابط التشغيل")
        synchronized(streamCache) {
            streamCache[url] = StreamCacheEntry(System.currentTimeMillis(), data)
        }
        return data
    }

    private const val SEARCH_TIMEOUT_MS = 18_000L
    private const val STREAM_TIMEOUT_MS = 22_000L
    private const val SEARCH_CACHE_TTL_MS = 3 * 60_000L
    private const val STREAM_CACHE_TTL_MS = 2 * 60_000L
}
