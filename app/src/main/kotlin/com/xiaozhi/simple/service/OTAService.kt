package com.xiaozhi.simple.service

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class OTAService(private val context: Context) {
    
    companion object {
        private const val TAG = "OTAService"
        private const val OTA_URL = "https://api.tenclass.net/xiaozhi/ota/"
    }
    
    private val gson = Gson()
    private val deviceFingerprint = DeviceFingerprint.getInstance(context)
    
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
    
    data class OTAResult(
        val websocketUrl: String?,
        val websocketToken: String?,
        val activationData: ActivationService.ActivationData?,
        val needActivation: Boolean
    )
    
    suspend fun fetchConfig(deviceId: String, clientId: String): OTAResult = 
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val (_, hmacKey, _) = deviceFingerprint.ensureDeviceIdentity()
            
            val payload = mapOf(
                "application" to mapOf(
                    "version" to "1.0.0",
                    "elf_sha256" to (hmacKey.ifEmpty { "unknown" })
                ),
                "board" to mapOf(
                    "type" to "android",
                    "name" to "xiaozhi-android",
                    "ip" to "127.0.0.1",
                    "mac" to deviceId
                )
            )
            
            val jsonPayload = gson.toJson(payload)
            Log.i(TAG, "=== OTA Request ===")
            Log.i(TAG, "URL: $OTA_URL")
            Log.i(TAG, "Device-Id: $deviceId")
            Log.i(TAG, "Client-Id: $clientId")
            Log.i(TAG, "Payload: $jsonPayload")
            
            val requestBody = jsonPayload.toRequestBody(
                "application/json; charset=utf-8".toMediaType()
            )
            
            val request = Request.Builder()
                .url(OTA_URL)
                .addHeader("Device-Id", deviceId)
                .addHeader("Client-Id", clientId)
                .addHeader("Content-Type", "application/json")
                .addHeader("User-Agent", "android/xiaozhi-android-1.0.0")
                .addHeader("Accept-Language", "zh-CN")
                .post(requestBody)
                .build()
            
            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""
            
            Log.i(TAG, "=== OTA Response ===")
            Log.i(TAG, "Status: ${response.code}")
            Log.i(TAG, "Headers: ${response.headers}")
            Log.i(TAG, "Body: $responseBody")
            
            when {
                !response.isSuccessful -> {
                    Log.e(TAG, "OTA request failed: ${response.code}")
                    throw Exception("OTA request failed: ${response.code}")
                }
                responseBody.isEmpty() -> {
                    Log.e(TAG, "OTA response empty")
                    throw Exception("OTA response empty")
                }
                else -> {
                    val json = gson.fromJson(responseBody, JsonObject::class.java)
                    
                    val websocketJson = json.getAsJsonObject("websocket")
                    val websocketUrl = websocketJson?.get("url")?.asString
                    val websocketToken = websocketJson?.get("token")?.asString ?: "test-token"
                    
                    Log.i(TAG, "WebSocket URL: $websocketUrl")
                    Log.i(TAG, "WebSocket Token: $websocketToken")
                    
                    val activationJson = json.getAsJsonObject("activation")
                    
                    if (activationJson != null) {
                        val challenge = activationJson.get("challenge")?.asString ?: ""
                        val code = activationJson.get("code")?.asString ?: ""
                        val message = activationJson.get("message")?.asString 
                            ?: "Enter code at xiaozhi.me"
                        
                        Log.i(TAG, "Activation required")
                        Log.i(TAG, "Code: $code")
                        Log.i(TAG, "Message: $message")
                        
                        val activationData = ActivationService.ActivationData(
                            challenge = challenge,
                            code = code,
                            message = message
                        )
                        
                        OTAResult(
                            websocketUrl = websocketUrl,
                            websocketToken = websocketToken,
                            activationData = activationData,
                            needActivation = true
                        )
                    } else {
                        Log.i(TAG, "No activation needed, device activated")
                        OTAResult(
                            websocketUrl = websocketUrl,
                            websocketToken = websocketToken,
                            activationData = null,
                            needActivation = false
                        )
                    }
                }
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "OTA config fetch failed: ${e.message}", e)
            throw e
        }
    }
}
