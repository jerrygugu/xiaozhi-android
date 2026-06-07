package com.xiaozhi.simple.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xiaozhi.simple.model.ConnectionState
import com.xiaozhi.simple.model.DeviceState
import com.xiaozhi.simple.model.Message
import com.xiaozhi.simple.model.MessageType
import com.xiaozhi.simple.model.XiaozhiConfig
import com.xiaozhi.simple.service.AudioService
import com.xiaozhi.simple.service.WebSocketService
import com.xiaozhi.simple.service.ActivationService
import com.xiaozhi.simple.service.OTAService
import com.xiaozhi.simple.service.DeviceFingerprint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    
    private val webSocketService = WebSocketService()
    private val audioService = AudioService(application)
    private val activationService = ActivationService(application)
    private val otaService = OTAService(application)
    private val deviceFingerprint = DeviceFingerprint.getInstance(application)
    
    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages
    
    private val _deviceState = MutableStateFlow(DeviceState.IDLE)
    val deviceState: StateFlow<DeviceState> = _deviceState
    
    private val _config = MutableStateFlow(XiaozhiConfig())
    val config: StateFlow<XiaozhiConfig> = _config
    
    val connectionState: StateFlow<ConnectionState> = webSocketService.connectionState
    val isRecording: StateFlow<Boolean> = audioService.isRecording
    
    private val _activationRequired = MutableStateFlow(false)
    val activationRequired: StateFlow<Boolean> = _activationRequired
    
    private val _activationCode = MutableStateFlow("")
    val activationCode: StateFlow<String> = _activationCode
    
    private val _activationMessage = MutableStateFlow("")
    val activationMessage: StateFlow<String> = _activationMessage
    
    init {
        loadConfig()
        setupWebSocketCallbacks()
        setupAudioCallbacks()
        
        viewModelScope.launch {
            webSocketService.connectionState.collect { state ->
                when (state) {
                    is ConnectionState.Connected -> {
                        android.util.Log.i("MainViewModel", "Connected to server")
                    }
                    is ConnectionState.Disconnected -> {
                        android.util.Log.i("MainViewModel", "Disconnected")
                    }
                    is ConnectionState.Error -> {
                        android.util.Log.e("MainViewModel", "Connection error: ${state.message}")
                    }
                    else -> {}
                }
            }
        }
        
        viewModelScope.launch {
            checkActivationAndConnect()
        }
    }
    
    companion object {
        private const val SKIP_OTA_CHECK = false
    }
    
    private suspend fun checkActivationAndConnect() {
        try {
            val cfg = _config.value
            
            android.util.Log.i("MainViewModel", "Initializing...")
            
            val (serialNumber, _, _) = deviceFingerprint.ensureDeviceIdentity()
            val clientId = deviceFingerprint.getClientId()
            
            if (SKIP_OTA_CHECK) {
                android.util.Log.i("MainViewModel", "Debug mode: skip activation check")
                if (cfg.autoConnect) {
                    webSocketService.connect(cfg.serverUrl, serialNumber, serialNumber, "")
                }
                return
            }
            
            val otaResult = try {
                android.util.Log.i("MainViewModel", "Fetching config...")
                otaService.fetchConfig(serialNumber, clientId)
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "OTA config fetch failed", e)
                if (cfg.autoConnect) {
                    webSocketService.connect(cfg.serverUrl, serialNumber, serialNumber, "")
                }
                return
            }
            
            if (otaResult.needActivation && otaResult.activationData != null) {
                _activationRequired.value = true
                _activationCode.value = otaResult.activationData.code
                _activationMessage.value = otaResult.activationData.message
                
                android.util.Log.i("MainViewModel", "Device needs activation, code: ${otaResult.activationData.code}")
                
                val otaUrl = OTAService.OTA_URL
                
                val success = activationService.processActivation(
                    activationData = otaResult.activationData,
                    otaUrl = otaUrl,
                    deviceId = serialNumber,
                    clientId = clientId,
                    onProgress = { progress ->
                        android.util.Log.i("MainViewModel", "Activation progress: $progress")
                    }
                )
                
                if (success) {
                    _activationRequired.value = false
                    android.util.Log.i("MainViewModel", "Activation successful!")
                } else {
                    android.util.Log.e("MainViewModel", "Activation failed")
                    return
                }
            } else {
                android.util.Log.i("MainViewModel", "Device already activated")
            }
            
            val websocketUrl = otaResult.websocketUrl ?: cfg.serverUrl
            val websocketToken = otaResult.websocketToken ?: ""
            
            android.util.Log.i("MainViewModel", "Connecting to WebSocket: $websocketUrl")
            
            if (cfg.autoConnect) {
                webSocketService.connect(websocketUrl, serialNumber, clientId, websocketToken)
            }
            
        } catch (e: Exception) {
            android.util.Log.e("MainViewModel", "Initialization failed: ${e.message}", e)
        }
    }
    
    private fun loadConfig() {
        val prefs = getApplication<Application>().getSharedPreferences(
            "xiaozhi_config",
            Context.MODE_PRIVATE
        )
        
        _config.value = XiaozhiConfig(
            serverUrl = prefs.getString("server_url", "wss://ws.xiaozhi.ai") ?: "wss://ws.xiaozhi.ai",
            token = prefs.getString("token", "") ?: "",
            deviceId = prefs.getString("device_id", android.os.Build.MODEL) ?: android.os.Build.MODEL,
            autoConnect = prefs.getBoolean("auto_connect", true)
        )
    }
    
    fun saveConfig(config: XiaozhiConfig) {
        viewModelScope.launch {
            val prefs = getApplication<Application>().getSharedPreferences(
                "xiaozhi_config",
                Context.MODE_PRIVATE
            )
            
            prefs.edit().apply {
                putString("server_url", config.serverUrl)
                putString("token", config.token)
                putString("device_id", config.deviceId)
                putBoolean("auto_connect", config.autoConnect)
                apply()
            }
            
            _config.value = config
        }
    }
    
    private fun setupWebSocketCallbacks() {
        webSocketService.onTextMessage = { text ->
            viewModelScope.launch {
                addMessage(Message(
                    type = MessageType.AI,
                    content = text
                ))
            }
        }
        
        webSocketService.onSttMessage = { text ->
            viewModelScope.launch {
                addMessage(Message(
                    type = MessageType.USER,
                    content = text
                ))
            }
        }
        
        webSocketService.onAudioData = { audioData ->
            if (_deviceState.value == DeviceState.IDLE) {
                _deviceState.value = DeviceState.SPEAKING
            }
            audioService.playAudio(audioData)
        }
        
        webSocketService.onSessionId = { sessionId ->
            android.util.Log.i("MainViewModel", "Session ID: $sessionId")
        }
        
        webSocketService.onActivationRequired = { challenge, code ->
            viewModelScope.launch {
                _activationCode.value = code
                _activationMessage.value = "请在 xiaozhi.me 输入验证码"
                _activationRequired.value = true
                startActivation(challenge, code)
            }
        }
        
        webSocketService.onTtsStateChanged = { state ->
            when (state) {
                "start" -> {
                    if (_deviceState.value == DeviceState.IDLE) {
                        _deviceState.value = DeviceState.SPEAKING
                    }
                }
                "end" -> {
                    if (_deviceState.value == DeviceState.SPEAKING) {
                        _deviceState.value = DeviceState.IDLE
                    }
                }
            }
        }
    }
    
    private fun setupAudioCallbacks() {
        audioService.onAudioData = { audioData ->
            webSocketService.sendAudio(audioData)
        }
    }
    
    fun connect() {
        val cfg = _config.value
        val (serialNumber, _, _) = deviceFingerprint.ensureDeviceIdentity()
        webSocketService.connect(cfg.serverUrl, serialNumber, serialNumber, "")
        android.util.Log.i("MainViewModel", "Connecting to server...")
    }
    
    fun disconnect() {
        webSocketService.disconnect()
        audioService.stopRecording()
        audioService.stopPlayback()
        _deviceState.value = DeviceState.IDLE
        android.util.Log.i("MainViewModel", "Disconnected")
    }
    
    fun onPressStart() {
        android.util.Log.i("MainViewModel", "onPressStart called, state: ${_deviceState.value}, connection: ${connectionState.value}")
        
        if (connectionState.value !is ConnectionState.Connected) {
            android.util.Log.w("MainViewModel", "Not connected, cannot record")
            return
        }
        
        if (_deviceState.value == DeviceState.LISTENING) {
            android.util.Log.w("MainViewModel", "Already recording")
            return
        }
        
        if (_deviceState.value == DeviceState.SPEAKING) {
            android.util.Log.i("MainViewModel", "TTS playing, interrupting")
            webSocketService.sendAbort()
            audioService.stopPlayback()
            _deviceState.value = DeviceState.IDLE
        }
        
        android.util.Log.i("MainViewModel", "Start recording")
        _deviceState.value = DeviceState.LISTENING
        webSocketService.startListening("manual")
        audioService.startRecording()
    }
    
    fun onPressEnd() {
        if (_deviceState.value != DeviceState.LISTENING) {
            return
        }
        
        android.util.Log.i("MainViewModel", "Stop recording and send")
        audioService.stopRecording()
        
        webSocketService.stopListening()
        _deviceState.value = DeviceState.IDLE
    }
    
    fun sendTextMessage(text: String) {
        if (text.isBlank()) return
        
        if (connectionState.value !is ConnectionState.Connected) {
            android.util.Log.w("MainViewModel", "Not connected, cannot send message")
            return
        }
        
        if (_deviceState.value == DeviceState.SPEAKING) {
            android.util.Log.i("MainViewModel", "Sending text, interrupting TTS")
            webSocketService.abort()
            audioService.stopPlayback()
            _deviceState.value = DeviceState.IDLE
        }
        
        webSocketService.sendText(text)
    }
    
    private fun addMessage(message: Message) {
        _messages.value = _messages.value + message
    }
    
    fun clearMessages() {
        _messages.value = emptyList()
    }
    
    private fun startActivation(challenge: String, code: String) {
        viewModelScope.launch {
            try {
                val activationData = ActivationService.ActivationData(
                    challenge = challenge,
                    code = code,
                    message = "请在 xiaozhi.me 输入验证码"
                )
                
                val otaUrl = OTAService.OTA_URL
                
                android.util.Log.i("MainViewModel", "Activating device...")
                
                val (serialNumber, _, _) = deviceFingerprint.ensureDeviceIdentity()
                val clientId = deviceFingerprint.getClientId()
                
                val success = activationService.processActivation(
                    activationData = activationData,
                    otaUrl = otaUrl,
                    deviceId = serialNumber,
                    clientId = clientId,
                    onProgress = { progress: String ->
                        android.util.Log.i("MainViewModel", "Activation progress: $progress")
                    }
                )
                
                if (success) {
                    _activationRequired.value = false
                    android.util.Log.i("MainViewModel", "Device activated!")
                    disconnect()
                    kotlinx.coroutines.delay(1000)
                    connect()
                } else {
                    android.util.Log.e("MainViewModel", "Activation failed")
                }
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "Activation error: ${e.message}", e)
            }
        }
    }
    
    fun getSerialNumber(): String {
        return deviceFingerprint.getSerialNumber()
    }
    
    override fun onCleared() {
        super.onCleared()
        webSocketService.disconnect()
        audioService.release()
    }
}
