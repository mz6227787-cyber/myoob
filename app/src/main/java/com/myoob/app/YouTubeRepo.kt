package com.myoob.app

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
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

    suspend fun trending(category: String = ""): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            val (q, filter) = when (category) {
                "music" -> "أغاني عربية مشهورة" to YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                "gaming" -> "ألعاب جيمنج" to YoutubeSearchQueryHandlerFactory.VIDEOS
                "movies" -> "أفلام ومسلسلات" to YoutubeSearchQueryHandlerFactory.VIDEOS
                "news" -> "أخبار" to YoutubeSearchQueryHandlerFactory.VIDEOS
                "sports" -> "رياضة وكرة قدم" to YoutubeSearchQueryHandlerFactory.VIDEOS
                else -> "فيديوهات ترند" to YoutubeSearchQueryHandlerFactory.VIDEOS
            }
            runCatching { doSearch(q, filter) }.getOrDefault(emptyList())
        }

    suspend fun search(query: String, music: Boolean = false): List<VideoItem> =
        withContext(Dispatchers.IO) {
            start()
            runCatching {
                if (music) doSearch(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
                else doSearch(query, YoutubeSearchQueryHandlerFactory.VIDEOS)
            }.getOrDefault(emptyList())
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
            runCatching { doSearch(query, filter) }.getOrDefault(emptyList())
        }

    private fun extractVideoId(url: String): String? {
        return Regex("(?:v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})")
            .find(url)?.groupValues?.getOrNull(1)
    }

    // 1) Cobalt API (سريع جداً ومباشر)
    private fun fetchViaCobalt(videoUrl: String): StreamData? {
        val endpoints = listOf(
            "https://api.cobalt.tools/api/json",
            "https://co.wuk.sh/api/json"
        )
        val headers = mapOf(
            "Accept" to "application/json",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
        )

        val videoBody = JSONObject().apply {
            put("url", videoUrl)
            put("vQuality", "720")
            put("isAudioOnly", false)
            put("aFormat", "mp4")
        }.toString()

        for (ep in endpoints) {
            val (codeV, respV) = DownloaderImpl.instance.postJson(ep, videoBody, headers)
            if (codeV in 200..299 && !respV.isNullOrBlank()) {
                val json = runCatching { JSONObject(respV) }.getOrNull()
                val status = json?.optString("status", "") ?: ""
                val streamUrl = when (status) {
                    "stream", "redirect" -> json?.optString("url", "")
                    "picker" -> json?.optJSONArray("picker")?.optJSONObject(0)?.optString("url", "")
                    else -> json?.optString("url", "")
                }

                if (!streamUrl.isNullOrBlank()) {
                    val options = mutableListOf<StreamOption>()
                    options.add(
                        StreamOption(
                            label = "720p",
                            url = streamUrl,
                            audioUrl = null,
                            isAudio = false,
                            extension = "mp4",
                            sortValue = 72000
                        )
                    )
                    return StreamData("", options)
                }
            }
        }
        return null
    }

    // 2) Piped API
    private fun fetchViaPiped(videoId: String): StreamData? {
        val instances = listOf(
            "https://pipedapi.kavin.rocks/streams/$videoId",
            "https://pipedapi.adminforge.de/streams/$videoId",
            "https://api.piped.private.coffee/streams/$videoId",
            "https://pipedapi.reallyaweso.me/streams/$videoId",
            "https://pipedapi.drgns.space/streams/$videoId"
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

    // 3) NewPipeExtractor (داخل PipePipeExtractor) - يدعم SABR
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

    // 4) yt-dlp (بمهلة 20 ثانية كاحتياطي أخير)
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

    suspend fun streams(url: String): StreamData = withContext(Dispatchers.IO) {
        val vid = extractVideoId(url)
        var lastError: Throwable? = null

        // 1) Cobalt (سريع جداً ومباشر)
        runCatching { withTimeoutOrNull(10_000L) { runInterruptible { fetchViaCobalt(url) } } }
            .getOrNull()?.let { if (it.options.isNotEmpty()) return@withContext it }

        // 2) Piped API
        if (vid != null) {
            runCatching { withTimeoutOrNull(10_000L) { runInterruptible { fetchViaPiped(vid) } } }
                .getOrNull()?.let { if (it.options.isNotEmpty()) return@withContext it }
        }

        // 3) NewPipeExtractor (PipePipeExtractor) - المصدر الأساسي والموثوق
        try {
            val np = withTimeoutOrNull(20_000L) {
                runInterruptible { fetchViaNewPipe(url) }
            }
            if (np != null && np.options.any { !it.isAudio }) return@withContext np
        } catch (t: Throwable) {
            lastError = t
        }

        // 4) yt-dlp كاحتياطي أخير
        val ytdlp = runCatching { fetchViaYtDlp(url) }.getOrNull()
        if (ytdlp != null && ytdlp.options.any { !it.isAudio }) return@withContext ytdlp

        throw lastError ?: IllegalStateException("تعذر جلب روابط التشغيل من جميع المصادر")
    }
}
