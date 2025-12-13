package com.xiaozhi.simple.service

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.xiaozhi.simple.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

class WebSocketService {
    companion object {
        private const val TAG = "WebSocketService"
        private const val MAX_RECONNECT_ATTEMPTS = 5
        private const val MAX_RECONNECT_DELAY = 30000L
    }

    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var sessionId: String? = null
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private var deviceId: String = ""
    private var serialNumber: String = ""
    
    private var currentUrl: String = ""
    private var currentToken: String = ""
    private var reconnectAttempts = 0
    private var autoReconnectEnabled = true
    private var isManualDisconnect = false

    var onTextMessage: ((String) -> Unit)? = null
    var onSttMessage: ((String) -> Unit)? = null
    var onAudioData: ((ByteArray) -> Unit)? = null
    var onSessionId: ((String) -> Unit)? = null
    var onTtsStateChanged: ((String) -> Unit)? = null
    var onActivationRequired: ((challenge: String, code: String) -> Unit)? = null
    var onReconnecting: ((attempt: Int, maxAttempts: Int) -> Unit)? = null

    fun connect(url: String, deviceId: String = "", serialNumber: String = "", token: String = "") {
        this.deviceId = deviceId
        this.serialNumber = serialNumber
        this.currentUrl = url
        this.currentToken = token
        this.isManualDisconnect = false
        
        if (_connectionState.value is ConnectionState.Connected) {
            Log.d(TAG, "Already connected, skip")
            return
        }

        _connectionState.value = ConnectionState.Connecting
        Log.d(TAG, "Connecting: $url")

        val requestBuilder = Request.Builder().url(url)
        
        if (token.isNotEmpty()) {
            requestBuilder.addHeader("Authorization", "Bearer $token")
            requestBuilder.addHeader("Protocol-Version", "1")
            requestBuilder.addHeader("Device-Id", deviceId)
            requestBuilder.addHeader("Client-Id", serialNumber)
        }
        
        val request = requestBuilder.build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WebSocket connected")
                _connectionState.value = ConnectionState.Connected
                reconnectAttempts = 0
                sendHello()
                startHeartbeat()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleTextMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                onAudioData?.invoke(bytes.toByteArray())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Connection closing: $code - $reason")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Connection closed: $code - $reason")
                stopHeartbeat()
                handleConnectionLoss("Closed: $code $reason")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "Connection failed: ${t.message}", t)
                stopHeartbeat()
                handleConnectionLoss("Failed: ${t.message}")
            }
        })
    }
    
    private fun handleConnectionLoss(reason: String) {
        Log.w(TAG, "Connection lost: $reason")
        
        if (isManualDisconnect) {
            _connectionState.value = ConnectionState.Disconnected
            return
        }
        
        if (autoReconnectEnabled && reconnectAttempts < MAX_RECONNECT_ATTEMPTS) {
            attemptReconnect()
        } else {
            _connectionState.value = ConnectionState.Error(reason)
            if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
                Log.e(TAG, "Max reconnect attempts reached")
            }
        }
    }
    
    private fun attemptReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            reconnectAttempts++
            
            Log.i(TAG, "Reconnecting ($reconnectAttempts/$MAX_RECONNECT_ATTEMPTS)")
            onReconnecting?.invoke(reconnectAttempts, MAX_RECONNECT_ATTEMPTS)
            _connectionState.value = ConnectionState.Connecting
            
            val delayMs = minOf(reconnectAttempts * 2000L, MAX_RECONNECT_DELAY)
            Log.d(TAG, "Waiting ${delayMs}ms before reconnect...")
            delay(delayMs)
            
            if (!isManualDisconnect) {
                connect(currentUrl, deviceId, serialNumber, currentToken)
            }
        }
    }

    fun disconnect() {
        Log.d(TAG, "Manual disconnect")
        isManualDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAttempts = 0
        stopHeartbeat()
        webSocket?.close(1000, "Normal close")
        webSocket = null
        sessionId = null
        _connectionState.value = ConnectionState.Disconnected
    }
    
    fun setAutoReconnect(enabled: Boolean) {
        autoReconnectEnabled = enabled
        Log.d(TAG, "Auto reconnect: ${if (enabled) "enabled" else "disabled"}")
    }

    private fun sendHello() {
        val hello = mapOf(
            "type" to "hello",
            "version" to 1,
            "features" to mapOf(
                "mcp" to true
            ),
            "transport" to "websocket",
            "audio_params" to mapOf(
                "format" to "opus",
                "sample_rate" to 16000,
                "channels" to 1,
                "frame_duration" to 60
            )
        )
        
        Log.d(TAG, "Sending Hello")
        sendJson(hello)
    }

    fun startListening(mode: String = "auto") {
        if (sessionId == null) {
            Log.w(TAG, "No session ID, cannot start listening")
            return
        }
        
        Log.d(TAG, "Start listening, mode: $mode, session: $sessionId")
        val message = mutableMapOf<String, Any>(
            "type" to "listen",
            "state" to "start",
            "mode" to mode,
            "session_id" to sessionId!!
        )
        sendJson(message)
    }

    fun stopListening() {
        if (sessionId == null) {
            Log.w(TAG, "No session ID, cannot stop listening")
            return
        }
        
        Log.d(TAG, "Stop listening, session: $sessionId")
        val message = mutableMapOf<String, Any>(
            "type" to "listen",
            "state" to "stop",
            "session_id" to sessionId!!
        )
        sendJson(message)
    }

    fun sendText(text: String) {
        val message = mutableMapOf<String, Any>(
            "type" to "listen",
            "state" to "detect",
            "text" to text
        )
        sessionId?.let { message["session_id"] = it }
        sendJson(message)
    }

    fun sendAudio(audioData: ByteArray) {
        webSocket?.send(ByteString.of(*audioData))
    }

    fun abort() {
        Log.d(TAG, "Sending abort")
        val message = mutableMapOf<String, Any>(
            "type" to "abort"
        )
        sessionId?.let { message["session_id"] = it }
        sendJson(message)
    }
    
    fun sendAbort() = abort()

    private fun sendJson(data: Any) {
        val json = gson.toJson(data)
        Log.d(TAG, "Send: $json")
        webSocket?.send(json)
    }

    private fun handleTextMessage(text: String) {
        try {
            val json = gson.fromJson(text, JsonObject::class.java)
            val type = json.get("type")?.asString ?: ""

            json.get("session_id")?.asString?.let {
                if (sessionId != it) {
                    sessionId = it
                    Log.d(TAG, "Session ID updated: $it")
                    onSessionId?.invoke(it)
                }
            }

            when (type) {
                "hello" -> {}
                "activation_required" -> {
                    val challenge = json.get("challenge")?.asString ?: ""
                    val code = json.get("code")?.asString ?: ""
                    if (challenge.isNotEmpty() && code.isNotEmpty()) {
                        Log.i(TAG, "Activation required, code: $code")
                        onActivationRequired?.invoke(challenge, code)
                    }
                }
                "tts" -> {
                    val state = json.get("state")?.asString
                    val ttsText = json.get("text")?.asString
                    Log.d(TAG, "TTS state: $state, text: $ttsText")
                    
                    when (state) {
                        "start", "sentence_start" -> {
                            if (!ttsText.isNullOrEmpty()) {
                                Log.d(TAG, "TTS text: $ttsText")
                                onTextMessage?.invoke(ttsText)
                            }
                            onTtsStateChanged?.invoke("start")
                        }
                        "sentence_end" -> {
                            Log.d(TAG, "TTS sentence end")
                        }
                        "stop" -> {
                            Log.d(TAG, "TTS stopped")
                            onTtsStateChanged?.invoke("end")
                        }
                    }
                }
                "stt" -> {
                    val sttText = json.get("text")?.asString
                    if (!sttText.isNullOrEmpty()) {
                        Log.d(TAG, "STT text: $sttText")
                        onSttMessage?.invoke(sttText)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Parse message failed: ${e.message}", e)
        }
    }

    private fun startHeartbeat() {
        stopHeartbeat()
        heartbeatJob = scope.launch {
            while (webSocket != null && _connectionState.value is ConnectionState.Connected) {
                try {
                    delay(30000)
                    val heartbeat = mapOf("type" to "ping")
                    sendJson(heartbeat)
                    Log.d(TAG, "Heartbeat sent")
                } catch (e: Exception) {
                    Log.e(TAG, "Heartbeat failed: ${e.message}")
                    break
                }
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }
}
