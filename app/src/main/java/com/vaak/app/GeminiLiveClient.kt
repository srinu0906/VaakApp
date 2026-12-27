package com.vaak.app

import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiLiveClient(
    private val apiKey: String,
    private val model: String = "gemini-live-1",
    private val onStatusChange: (String) -> Unit,
    private val onAudioChunk: (ByteArray) -> Unit,
    private val onError: (String) -> Unit
) {
    private val httpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null
    @Volatile private var isOpen = false

    fun connect(mode: SessionMode, targetLanguage: String, userName: String) {
        disconnect()
        onStatusChange("Connecting...")

        val url = "wss://generativelanguage.googleapis.com/v1beta/models/" +
            "$model:BidiGenerateContent?key=${apiKey.trim()}"

        val request = Request.Builder().url(url).build()

        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isOpen = true
                sendSetupMessage(webSocket, mode, targetLanguage, userName)
                onStatusChange("Connected — Speak now")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                isOpen = false
                onStatusChange("Closing...")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isOpen = false
                onStatusChange("Disconnected")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isOpen = false
                val detail = response?.message?.takeIf { it.isNotBlank() } ?: t.message ?: "Connection failed"
                onError(detail)
                onStatusChange("Error")
            }
        })
    }

    fun sendPcmChunk(pcmBytes: ByteArray) {
        val ws = webSocket ?: return
        if (!isOpen || pcmBytes.isEmpty()) return

        val encoded = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
        val audioBlob = JSONObject()
            .put("mimeType", "audio/pcm;rate=16000")
            .put("data", encoded)

        val realtimeInput = JSONObject()
            .put("audio", audioBlob)

        val message = JSONObject()
            .put("realtimeInput", realtimeInput)

        ws.send(message.toString())
    }

    fun disconnect() {
        isOpen = false
        webSocket?.close(1000, "Session ended")
        webSocket = null
    }

    private fun sendSetupMessage(
        ws: WebSocket,
        mode: SessionMode,
        targetLanguage: String,
        userName: String
    ) {
        val learnerName = userName.ifBlank { "the learner" }
        val modeInstructions = when (mode) {
            SessionMode.LEARN ->
                "Act as a patient language tutor for $learnerName learning $targetLanguage. " +
                    "Speak clearly at a moderate pace, briefly correct pronunciation or grammar mistakes, " +
                    "and give short example phrases."
            SessionMode.PRACTICE ->
                "Act as a friendly native conversation partner speaking $targetLanguage with $learnerName. " +
                    "Keep the dialogue natural and engaging, interrupting only if meaning is lost."
        }

        val systemInstruction = JSONObject()
            .put(
                "parts",
                JSONArray().put(JSONObject().put("text", modeInstructions))
            )

        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))

        val setup = JSONObject()
            .put("model", "models/$model")
            .put("generationConfig", generationConfig)
            .put("systemInstruction", systemInstruction)

        val payload = JSONObject().put("setup", setup)
        ws.send(payload.toString())
    }

    private fun handleServerMessage(rawJson: String) {
        runCatching {
            val root = JSONObject(rawJson)
            val serverContent = root.optJSONObject("serverContent") ?: return
            val modelTurn = serverContent.optJSONObject("modelTurn") ?: return
            val parts = modelTurn.optJSONArray("parts") ?: return

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData") ?: continue
                val mimeType = inlineData.optString("mimeType")
                if (mimeType.startsWith("audio/pcm")) {
                    val base64Data = inlineData.optString("data")
                    if (base64Data.isNotEmpty()) {
                        val pcmBytes = Base64.decode(base64Data, Base64.DEFAULT)
                        onAudioChunk(pcmBytes)
                    }
                }
            }
        }.onFailure { err ->
            onError(err.message ?: "Failed to parse audio response")
        }
    }
}