package com.myoob.app

data class DownloadedMedia(
    val id: String,
    val title: String,
    val filePath: String,
    val isAudio: Boolean,
    val qualityLabel: String,
    val sizeMb: String
)
