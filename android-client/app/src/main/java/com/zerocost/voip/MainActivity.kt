package com.zerocost.voip

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.zerocost.voip.audio.LocalDspProcessor
import com.zerocost.voip.audio.VoicePreset
import com.zerocost.voip.fcm.MyFirebaseMessagingService
import com.zerocost.voip.fcm.MyFirebaseMessagingService.SmsMessage
import com.zerocost.voip.gemini.GeminiLiveClient
import com.zerocost.voip.telecom.ActiveCallService
import com.zerocost.voip.telecom.MyConnection
import com.zerocost.voip.telecom.MyConnectionService
import com.zerocost.voip.ui.CallScreen
import com.zerocost.voip.ui.SmsScreen
import com.zerocost.voip.ui.SettingsScreen
import com.zerocost.voip.webrtc.SignalingClient
import com.zerocost.voip.webrtc.WebRtcClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.webrtc.AudioTrack as WebRtcAudioTrack
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.SessionDescription

class MainActivity : ComponentActivity(), WebRtcClient.WebRtcListener, MyConnection.CallListener {

    private val tag = "MainActivity"
    private val permissionRequestCode = 123

    // Infrastructure Engines
    private lateinit var firestore: FirebaseFirestore
    private var webRtcClient: WebRtcClient? = null
    private var signalingClient: SignalingClient? = null
    private val dspProcessor = LocalDspProcessor()

    // Voice AI Client (Gemini Live API)
    private var geminiClient: GeminiLiveClient? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var isRecordingForAi = false
    private val geminiApiKey = "AIzaSyD_GsKk38dSFex_8DOKfOaDAd1BdRiF1dY"

    // UI state parameters
    private var activeScreen by mutableStateOf("call") // "call", "sms", or "settings"
    private var callState by mutableStateOf("DISCONNECTED") // DISCONNECTED, DIALING, CONNECTED, DISCONNECTING
    private var voicePreset by mutableStateOf(VoicePreset.NONE)
    private var pitchFactor by mutableStateOf(1.0f)
    private var isMuted by mutableStateOf(false)
    private var isAiPartnerMode by mutableStateOf(false)
    private var roomName by mutableStateOf("zero-cost-room-101")
    private val messagesList = mutableStateListOf<SmsMessage>()

    // Configurable state parameters (persisted in SharedPreferences)
    private var virtualNumber by mutableStateOf("+18885550199") // Virtual Twilio sandbox testing number
    private var serverUrl by mutableStateOf("http://10.0.2.2:3000") // e.g., local server URL
    private var targetPhoneNumber by mutableStateOf("") // e.g., verified personal number

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Load persisted configuration settings
        val prefs = getSharedPreferences("voip_app_prefs", Context.MODE_PRIVATE)
        virtualNumber = prefs.getString("virtual_number", "+18885550199") ?: "+18885550199"
        serverUrl = prefs.getString("server_url", "http://10.0.2.2:3000") ?: "http://10.0.2.2:3000"
        targetPhoneNumber = prefs.getString("target_phone_number", "") ?: ""
        
        // 1. Initialize Firebase services
        try {
            FirebaseApp.initializeApp(this)
            firestore = FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            Log.e(tag, "Firebase initialization skipped or failed: ${e.message}")
        }

        // 2. Register native telecom phone accounts
        registerPhoneAccount()

        // 3. Hook SMS messaging listener
        lifecycleScope.launch {
            MyFirebaseMessagingService.incomingSmsFlow.collectLatest { sms ->
                messagesList.add(sms)
            }
        }

        // 4. Set call listener hook
        MyConnection.listener = this

        // 5. Request necessary call/audio permissions
        checkAndRequestPermissions()

        setContent {
            Scaffold(
                bottomBar = {
                    NavigationBar(
                        containerColor = Color(0xFF0F172A),
                        tonalElevation = 8.dp
                    ) {
                        NavigationBarItem(
                            selected = activeScreen == "call",
                            onClick = { activeScreen = "call" },
                            icon = { Text("📞", fontSize = 20.sp) },
                            label = { Text("Calls", color = Color.White) }
                        )
                        NavigationBarItem(
                            selected = activeScreen == "sms",
                            onClick = { activeScreen = "sms" },
                            icon = { Text("💬", fontSize = 20.sp) },
                            label = { Text("SMS", color = Color.White) }
                        )
                        NavigationBarItem(
                            selected = activeScreen == "settings",
                            onClick = { activeScreen = "settings" },
                            icon = { Text("⚙️", fontSize = 20.sp) },
                            label = { Text("Settings", color = Color.White) }
                        )
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    when (activeScreen) {
                        "call" -> CallScreen(
                            roomName = roomName,
                            callState = callState,
                            voicePreset = voicePreset,
                            pitchFactor = pitchFactor,
                            isMuted = isMuted,
                            isAiPartnerMode = isAiPartnerMode,
                            onPresetChanged = { preset ->
                                voicePreset = preset
                                dspProcessor.setPreset(preset)
                            },
                            onPitchFactorChanged = { factor ->
                                pitchFactor = factor
                                dspProcessor.setPitch(factor)
                            },
                            onMuteToggle = { isMuted = !isMuted },
                            onAiToggle = { 
                                if (isAiPartnerMode) {
                                    stopGeminiLiveAgent()
                                } else {
                                    startGeminiLiveAgent()
                                }
                            },
                            onEndCall = { hangupCall() },
                            onInitiateCall = { initiateOutgoingCall() }
                        )
                        "sms" -> SmsScreen(
                            messagesList = messagesList,
                            virtualNumber = virtualNumber,
                            defaultRecipient = targetPhoneNumber,
                            onSendMessage = { recipient, body ->
                                // Local message append
                                messagesList.add(SmsMessage("ME to $recipient", body))
                                sendOutboundSms(recipient, body)
                            }
                        )
                        "settings" -> SettingsScreen(
                            virtualNumber = virtualNumber,
                            onVirtualNumberChange = { updateVirtualNumber(it) },
                            serverUrl = serverUrl,
                            onServerUrlChange = { updateServerUrl(it) },
                            targetPhoneNumber = targetPhoneNumber,
                            onTargetPhoneNumberChange = { updateTargetPhoneNumber(it) },
                            firestore = if (::firestore.isInitialized) firestore else null
                        )
                    }
                }
            }
        }
    }

    // ==========================================
    // Core WebRTC P2P Call Operations
    // ==========================================

    private fun initiateOutgoingCall() {
        if (isAiPartnerMode) {
            Toast.makeText(this, "Deactivate AI mode to perform direct peer calling", Toast.LENGTH_SHORT).show()
            return
        }

        callState = "DIALING"
        ActiveCallService.start(this, roomName)

        // Initialize Signaling and WebRTC clients
        signalingClient = SignalingClient(firestore, roomName)
        webRtcClient = WebRtcClient(this, this)

        // WebRTC start call session
        webRtcClient?.startCall { sdpOffer ->
            signalingClient?.sendSdpOffer(sdpOffer.description)
        }

        // Listen for peer responses (sdp answer & ICE candidates)
        signalingClient?.listenForSdpAndIce(
            onOfferReceived = { /* We sent the offer, ignore incoming offers */ },
            onAnswerReceived = { sdpAnswer ->
                webRtcClient?.handleAnswer(sdpAnswer)
                callState = "CONNECTED"
            },
            onIceCandidateReceived = { iceCandidate ->
                webRtcClient?.addRemoteIceCandidate(iceCandidate)
            }
        )
    }

    private fun hangupCall() {
        callState = "DISCONNECTED"
        ActiveCallService.stop(this)

        webRtcClient?.close()
        webRtcClient = null

        signalingClient?.clearSignaling()
        signalingClient = null

        MyConnection.activeConnection?.onDisconnect()
    }

    // WebRTC connection callbacks
    override fun onLocalIceCandidate(candidate: IceCandidate) {
        signalingClient?.sendLocalIceCandidate(candidate)
    }

    override fun onIceConnectionStateChanged(state: PeerConnection.IceConnectionState) {
        Log.d(tag, "WebRTC ICE state: $state")
        if (state == PeerConnection.IceConnectionState.DISCONNECTED || state == PeerConnection.IceConnectionState.FAILED) {
            runOnUiThread { hangupCall() }
        }
    }

    override fun onAudioTrackAdded(track: WebRtcAudioTrack) {
        Log.d(tag, "Remote audio track added, rendering streams...")
    }

    // ==========================================
    // Real-Time Gemini Live AI Agent Logic
    // ==========================================

    private fun startGeminiLiveAgent() {
        isAiPartnerMode = true
        callState = "CONNECTED"
        ActiveCallService.start(this, "Gemini AI conversational partner")

        geminiClient = GeminiLiveClient(geminiApiKey, object : GeminiLiveClient.GeminiLiveListener {
            override fun onConnected() {
                runOnUiThread { Toast.makeText(this@MainActivity, "Gemini Connected", Toast.LENGTH_SHORT).show() }
                startMultimodalAudioPipeline()
            }

            override fun onAudioChunkReceived(audioData: ByteArray) {
                // Modulate/Voice change AI speech using DSP processor
                val pcmShorts = ShortArray(audioData.size / 2)
                for (i in pcmShorts.indices) {
                    val low = audioData[i * 2].toInt() and 0xFF
                    val high = audioData[i * 2 + 1].toInt() shl 8
                    pcmShorts[i] = (low or high).toShort()
                }

                // Process AI response via pitch changer
                val modulatedShorts = dspProcessor.processAudio(pcmShorts, pcmShorts.size)
                
                // Write modified floats/shorts into local AudioTrack playback queue
                audioTrack?.write(modulatedShorts, 0, modulatedShorts.size)
            }

            override fun onTextReceived(text: String) {
                Log.d(tag, "Transcript: $text")
            }

            override fun onInterrupted() {
                // Clear playback queue instantly (Barge-in capability)
                audioTrack?.flush()
            }

            override fun onError(message: String) {
                runOnUiThread { Toast.makeText(this@MainActivity, "AI API Error: $message", Toast.LENGTH_LONG).show() }
            }

            override fun onClosed() {
                runOnUiThread { stopGeminiLiveAgent() }
            }
        })

        geminiClient?.connect()
    }

    private fun startMultimodalAudioPipeline() {
        val sampleRate = 16000
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        // 1. Setup raw microphone recorder thread
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC, sampleRate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize
        )

        // 2. Setup audio playback hardware thread using modern Builder API (API 26+)
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioRecord?.startRecording()
        audioTrack?.play()
        isRecordingForAi = true

        lifecycleScope.launch(Dispatchers.IO) {
            val recordBuffer = ShortArray(1024)
            while (isRecordingForAi) {
                val read = audioRecord?.read(recordBuffer, 0, recordBuffer.size) ?: 0
                if (read > 0 && !isMuted) {
                    // Apply voice effects to user's mic before sending to AI
                    val transformed = dspProcessor.processAudio(recordBuffer, read)
                    geminiClient?.sendAudioChunk(transformed, read)
                }
            }
        }
    }

    private fun stopGeminiLiveAgent() {
        isAiPartnerMode = false
        callState = "DISCONNECTED"
        ActiveCallService.stop(this)

        isRecordingForAi = false
        
        try {
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
            
            audioTrack?.stop()
            audioTrack?.release()
            audioTrack = null
        } catch (e: Exception) {
            Log.e(tag, "Failed to release voice hardware channels: ${e.message}")
        }

        geminiClient?.disconnect()
        geminiClient = null
    }

    // ==========================================
    // Outbound SMS Twilio Gateway Client
    // ==========================================

    private fun updateVirtualNumber(num: String) {
        virtualNumber = num
        getSharedPreferences("voip_app_prefs", Context.MODE_PRIVATE).edit().putString("virtual_number", num).apply()
    }

    private fun updateServerUrl(url: String) {
        serverUrl = url
        getSharedPreferences("voip_app_prefs", Context.MODE_PRIVATE).edit().putString("server_url", url).apply()
    }

    private fun updateTargetPhoneNumber(num: String) {
        targetPhoneNumber = num
        getSharedPreferences("voip_app_prefs", Context.MODE_PRIVATE).edit().putString("target_phone_number", num).apply()
    }

    private fun sendOutboundSms(to: String, body: String) {
        if (serverUrl.isBlank() || serverUrl == "REPLACE_WITH_YOUR_LOCALTUNNEL_URL") {
            Log.w(tag, "Outbound SMS not sent: Local serverUrl not configured in MainActivity.kt")
            runOnUiThread {
                Toast.makeText(this, "Please configure your serverUrl in Settings tab!", Toast.LENGTH_LONG).show()
            }
            return
        }

        if (to.isBlank() || to == "REPLACE_WITH_YOUR_VERIFIED_MOBILE_NUMBER") {
            Log.w(tag, "Outbound SMS not sent: Recipient number is blank")
            runOnUiThread {
                Toast.makeText(this, "Please enter a valid recipient number!", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val client = okhttp3.OkHttpClient()
        val formBody = okhttp3.FormBody.Builder()
            .add("to", to)
            .add("body", body)
            .build()

        val request = okhttp3.Request.Builder()
            .url("$serverUrl/sendSms")
            .header("bypass-tunnel-reminder", "true")
            .header("ngrok-skip-browser-warning", "true")
            .post(formBody)
            .build()

        Log.d(tag, "Dispatching Outbound SMS to: $to via: $serverUrl/sendSms")

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                Log.e(tag, "Failed to connect to local server for outbound SMS: ${e.message}")
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Server Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val resBody = response.body?.string() ?: ""
                Log.d(tag, "Outbound SMS response: $resBody")
                
                runOnUiThread {
                    if (response.isSuccessful) {
                        Toast.makeText(this@MainActivity, "SMS successfully dispatched to $to!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@MainActivity, "Twilio Error: $resBody", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }

    // ==========================================
    // Android native Telecom Registration
    // ==========================================

    private fun registerPhoneAccount() {
        val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        val componentName = ComponentName(this, MyConnectionService::class.java)
        val phoneAccountHandle = PhoneAccountHandle(componentName, "ZeroCostVoIPAccount")
        
        val phoneAccount = PhoneAccount.builder(phoneAccountHandle, "ZeroCostVoIP")
            .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
            .build()
            
        telecomManager.registerPhoneAccount(phoneAccount)
    }

    // ==========================================
    // CallListener hooks
    // ==========================================
    override fun onAnswered() {
        runOnUiThread { callState = "CONNECTED" }
    }

    override fun onRejected() {
        runOnUiThread { hangupCall() }
    }

    override fun onDisconnected() {
        runOnUiThread { hangupCall() }
    }

    override fun onMuted(isMuted: Boolean) {
        runOnUiThread { this.isMuted = isMuted }
    }

    // ==========================================
    // Permissions requests helper
    // ==========================================

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), permissionRequestCode)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        hangupCall()
        stopGeminiLiveAgent()
    }
}
