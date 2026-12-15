package com.myoob.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.util.concurrent.TimeUnit
import org.schabi.newpipe.extractor.downloader.Request as NPRequest

class DownloaderImpl private constructor() : Downloader() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    override fun execute(request: NPRequest): Response {
        val url = request.url()
        val method = request.httpMethod()
        val dataToSend = request.dataToSend()
        val body = if (method.equals("GET", true) || method.equals("HEAD", true)) {
            null
        } else {
            dataToSend?.toRequestBody()
        }

        val builder = Request.Builder()
            .method(method, body)
            .url(url)
            .addHeader("User-Agent", USER_AGENT)

        for ((name, values) in request.headers()) {
            builder.removeHeader(name)
            for (v in values) builder.addHeader(name, v)
        }

        val response = client.newCall(builder.build()).execute()

        if (response.code == 429) {
            response.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }

        val text = response.body?.string()
        val finalUrl = response.request.url.toString()

        return Response(
            response.code,
            response.message,
            response.headers.toMultimap(),
            text,
            finalUrl
        )
    }

    fun openStream(url: String, extraHeaders: Map<String, String> = emptyMap()): okhttp3.Response {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
        for ((k, v) in extraHeaders) {
            builder.header(k, v)
        }
        return client.newCall(builder.build()).execute()
    }

    fun postJson(
        url: String,
        jsonBody: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): Pair<Int, String?> {
        val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", USER_AGENT)
            .header("Content-Type", "application/json")
        for ((k, v) in extraHeaders) {
            builder.header(k, v)
        }
        return try {
            client.newCall(builder.build()).execute().use { resp ->
                Pair(resp.code, if (resp.isSuccessful) resp.body?.string() else null)
            }
        } catch (e: Exception) {
            Pair(-1, null)
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
        val instance: DownloaderImpl by lazy { DownloaderImpl() }
    }
}
