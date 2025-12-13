package com.xiaozhi.simple.service

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.theeasiestway.opus.Constants
import com.theeasiestway.opus.Opus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioService(private val context: Context) {
    companion object {
        private const val TAG = "AudioService"
        
        private const val INPUT_SAMPLE_RATE = 16000
        private const val INPUT_FRAME_DURATION_MS = 60
        private const val INPUT_FRAME_SIZE = (INPUT_SAMPLE_RATE * INPUT_FRAME_DURATION_MS) / 1000
        
        private const val OUTPUT_SAMPLE_RATE = 16000
        private const val OUTPUT_FRAME_DURATION_MS = 60
        private const val OUTPUT_FRAME_SIZE = (OUTPUT_SAMPLE_RATE * OUTPUT_FRAME_DURATION_MS) / 1000
        
        private const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    
    private var opusEncoder: Opus? = null
    private var opusDecoder: Opus? = null
    
    private var oboePlayer: OboePlayer? = null
    
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    var onAudioData: ((ByteArray) -> Unit)? = null

    init {
        initializeDecoder()
    }

    private fun initializeDecoder() {
        try {
            Log.d(TAG, "Initializing decoder...")
            opusDecoder = Opus()
            opusDecoder?.decoderInit(
                Constants.SampleRate._16000(),
                Constants.Channels.mono()
            )
            Log.d(TAG, "Opus decoder initialized (${OUTPUT_SAMPLE_RATE}Hz)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize decoder: ${e.message}", e)
        }
    }
    
    private fun ensurePlayerStarted() {
        if (oboePlayer == null) {
            Log.d(TAG, "Creating OboePlayer...")
            oboePlayer = OboePlayer()
            val started = oboePlayer?.start() ?: false
            Log.d(TAG, "Oboe player start result: $started")
        }
    }


    private var playCount = 0
    
    fun playAudio(opusData: ByteArray) {
        if (oboePlayer == null) {
            playCount = 0
            ensurePlayerStarted()
        }
        _isPlaying.value = true
        
        try {
            val pcmBytes = opusDecoder?.decode(opusData, Constants.FrameSize._custom(OUTPUT_FRAME_SIZE))
            if (pcmBytes != null && pcmBytes.isNotEmpty()) {
                val pcmShorts = opusDecoder?.convert(pcmBytes)
                if (pcmShorts != null && pcmShorts.isNotEmpty()) {
                    oboePlayer?.enqueueAudio(pcmShorts)
                    playCount++
                    if (playCount % 10 == 1) {
                        val queueSize = oboePlayer?.getQueueSize() ?: 0
                        Log.d(TAG, "Play[$playCount]: opus=${opusData.size}, pcm=${pcmShorts.size}, queue=$queueSize")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Decode failed: ${e.message}")
        }
    }

    fun stopPlayback() {
        if (!_isPlaying.value) return
        
        _isPlaying.value = false
        oboePlayer?.stop()
        oboePlayer?.release()
        oboePlayer = null
        Log.d(TAG, "Playback stopped, Oboe released")
    }

    private fun initRecorder(): AudioRecord? {
        try {
            val minBufferSize = AudioRecord.getMinBufferSize(INPUT_SAMPLE_RATE, CHANNEL_IN, ENCODING)
            val bufferSize = maxOf(minBufferSize * 2, INPUT_FRAME_SIZE * 2 * 4)
            
            return AudioRecord(
                MediaRecorder.AudioSource.MIC,
                INPUT_SAMPLE_RATE,
                CHANNEL_IN,
                ENCODING,
                bufferSize
            ).also {
                if (it.state != AudioRecord.STATE_INITIALIZED) {
                    Log.e(TAG, "AudioRecord initialization failed")
                    return null
                }
                Log.d(TAG, "AudioRecord initialized, bufferSize=$bufferSize")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create AudioRecord: ${e.message}", e)
            return null
        }
    }

    private fun initOpusEncoder(): Boolean {
        return try {
            opusEncoder = Opus()
            opusEncoder?.encoderInit(
                Constants.SampleRate._16000(),
                Constants.Channels.mono(),
                Constants.Application.audio()
            )
            Log.d(TAG, "Opus encoder initialized (${INPUT_SAMPLE_RATE}Hz)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Opus encoder: ${e.message}", e)
            false
        }
    }

    fun startRecording() {
        if (_isRecording.value) {
            Log.w(TAG, "Already recording")
            return
        }

        if (opusEncoder == null && !initOpusEncoder()) {
            Log.e(TAG, "Cannot start recording: encoder initialization failed")
            return
        }

        audioRecord = initRecorder()
        if (audioRecord == null) {
            Log.e(TAG, "Cannot start recording: AudioRecord initialization failed")
            return
        }

        _isRecording.value = true
        audioRecord?.startRecording()
        
        recordingJob = scope.launch(Dispatchers.IO) {
            val shortBuffer = ShortArray(INPUT_FRAME_SIZE)
            
            Log.d(TAG, "Recording loop started")
            
            while (isActive && _isRecording.value) {
                val readCount = audioRecord?.read(shortBuffer, 0, INPUT_FRAME_SIZE) ?: -1
                
                if (readCount == INPUT_FRAME_SIZE) {
                    try {
                        val encodedShorts = opusEncoder?.encode(shortBuffer, Constants.FrameSize._960())
                        if (encodedShorts != null && encodedShorts.isNotEmpty()) {
                            val encodedBytes = opusEncoder?.convert(encodedShorts)
                            if (encodedBytes != null && encodedBytes.isNotEmpty()) {
                                onAudioData?.invoke(encodedBytes)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Opus encoding failed: ${e.message}")
                    }
                } else if (readCount < 0) {
                    Log.e(TAG, "Recording read error: $readCount")
                }
            }
            
            Log.d(TAG, "Recording loop ended")
        }
        
        Log.d(TAG, "Recording started")
    }

    fun stopRecording() {
        if (!_isRecording.value) return
        
        _isRecording.value = false
        recordingJob?.cancel()
        recordingJob = null
        
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping recording: ${e.message}")
        }
        audioRecord = null
        
        Log.d(TAG, "Recording stopped")
    }

    fun release() {
        Log.d(TAG, "Releasing AudioService resources")
        
        stopRecording()
        
        oboePlayer?.stop()
        oboePlayer?.release()
        oboePlayer = null
        
        _isPlaying.value = false
        
        try {
            opusEncoder?.encoderRelease()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing encoder: ${e.message}")
        }
        opusEncoder = null
        
        try {
            opusDecoder?.decoderRelease()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing decoder: ${e.message}")
        }
        opusDecoder = null
        
        Log.d(TAG, "AudioService resources released")
    }
}
