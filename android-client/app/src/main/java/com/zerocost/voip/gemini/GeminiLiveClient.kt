package com.zerocost.voip.gemini

import android.util.Base64
import android.util.Log
import okhttp3.*
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiLiveClient(
    private val apiKey: String,
    private val listener: GeminiLiveListener
) {
    private val tag = "GeminiLiveClient"
    private var webSocket: WebSocket? = null
    private val client = OkHttpClient.Builder()
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    interface GeminiLiveListener {
        fun onConnected()
        fun onAudioChunkReceived(audioData: ByteArray)
        fun onTextReceived(text: String)
        fun onInterrupted()
        fun onError(message: String)
        fun onClosed()
    }

    fun connect() {
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=$apiKey"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(tag, "Gemini Live API WebSocket Connected")
                sendInitialSetup()
                listener.onConnected()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseServerMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // The Bidi API primarily sends structured JSON text packages
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(tag, "Gemini Live API WebSocket Closing: $reason")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(tag, "Gemini Live API WebSocket Closed")
                listener.onClosed()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(tag, "Gemini Live API WebSocket Failure: ${t.message}")
                listener.onError(t.message ?: "Unknown socket error")
            }
        })
    }

    /**
     * Send setup parameters to initiate the multimodal session
     */
    private fun sendInitialSetup() {
        try {
            val setupJson = JSONObject().apply {
                put("setup", JSONObject().apply {
                    put("model", "models/gemini-1.5-flash-8b-exp-0827") // Lightweight low-latency multimodal live model
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().apply {
                            put("AUDIO")
                        })
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", "Puck") // Emotional voice: Puck, Charon, Aoede, Fenrir, Kore
                                })
                            })
                        })
                    })
                })
            }
            webSocket?.send(setupJson.toString())
            Log.d(tag, "Initial Setup payload dispatched to Gemini")
        } catch (e: Exception) {
            Log.e(tag, "Failed to build setup payload: ${e.message}")
        }
    }

    /**
     * Send a base64 encoded raw 16kHz 16-bit Mono PCM chunk to Gemini
     */
    fun sendAudioChunk(pcmData: ShortArray, size: Int) {
        // Convert ShortArray to ByteArray
        val byteBuffer = ByteArray(size * 2)
        for (i in 0 until size) {
            val sample = pcmData[i].toInt()
            byteBuffer[i * 2] = (sample and 0xFF).toByte()
            byteBuffer[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }

        val base64Data = Base64.encodeToString(byteBuffer, Base64.NO_WRAP)
        
        try {
            val inputJson = JSONObject().apply {
                put("realtimeInput", JSONObject().apply {
                    put("mediaChunks", JSONArray().apply {
                        put(JSONObject().apply {
                            put("mimeType", "audio/pcm;rate=16000")
                            put("data", base64Data)
                        })
                    })
                })
            }
            webSocket?.send(inputJson.toString())
        } catch (e: Exception) {
            Log.e(tag, "Failed to stream audio chunk: ${e.message}")
        }
    }

    /**
     * Signal barge-in interruption. Stops the agent's current output turn.
     */
    fun sendBargeInInterrupt() {
        try {
            val interruptJson = JSONObject().apply {
                put("clientContent", JSONObject().apply {
                    put("turns", JSONArray())
                    put("turnComplete", false)
                    put("interrupted", true)
                })
            }
            webSocket?.send(interruptJson.toString())
            Log.d(tag, "Barge-in Interrupt signal dispatched to Gemini")
            listener.onInterrupted()
        } catch (e: Exception) {
            Log.e(tag, "Failed to trigger interrupt: ${e.message}")
        }
    }

    private fun parseServerMessage(jsonText: String) {
        try {
            val root = JSONObject(jsonText)
            
            // Handle serverContent representing model voice generation
            if (root.has("serverContent")) {
                val serverContent = root.getJSONObject("serverContent")
                
                // Interruption check
                if (serverContent.optBoolean("interrupted", false)) {
                    listener.onInterrupted()
                    return
                }

                if (serverContent.has("modelTurn")) {
                    val modelTurn = serverContent.getJSONObject("modelTurn")
                    val parts = modelTurn.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val part = parts.getJSONObject(i)
                            
                            // Audio chunks
                            if (part.has("inlineData")) {
                                val inlineData = part.getJSONObject("inlineData")
                                val mimeType = inlineData.optString("mimeType", "")
                                if (mimeType.contains("audio")) {
                                    val base64Audio = inlineData.getString("data")
                                    val rawAudio = Base64.decode(base64Audio, Base64.DEFAULT)
                                    listener.onAudioChunkReceived(rawAudio)
                                }
                            }
                            
                            // Text transcripts if any
                            if (part.has("text")) {
                                listener.onTextReceived(part.getString("text"))
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Error parsing server WebSocket packet: ${e.message}")
        }
    }

    fun disconnect() {
        webSocket?.close(1000, "User terminated session")
        webSocket = null
        Log.d(tag, "WebSocket disconnected manually")
    }
}
