package com.xiaozhi.simple.model

/**
 * Xiaozhi configuration
 */
data class XiaozhiConfig(
    val serverUrl: String = "wss://ws.xiaozhi.ai",
    val token: String = "",
    val deviceId: String = android.os.Build.MODEL,
    val autoConnect: Boolean = true
)
