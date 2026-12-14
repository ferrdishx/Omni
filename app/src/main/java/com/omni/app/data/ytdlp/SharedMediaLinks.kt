package com.omni.app.data.ytdlp

import kotlinx.coroutines.flow.MutableStateFlow

object SharedMediaLinks {
    val pending = MutableStateFlow<String?>(null)
}
