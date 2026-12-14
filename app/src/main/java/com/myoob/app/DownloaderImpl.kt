package com.myoob.app

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class DownloaderImpl private constructor() {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Throws(IOException::class)
    fun execute(url: String, method: String = "GET"): Response {
        val request = Request.Builder()
            .url(url)
            .method(method, null)
            .header("User-Agent", USER_AGENT)
            .build()
        return client.newCall(request).execute()
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        val instance: DownloaderImpl by lazy { DownloaderImpl() }
    }
}

