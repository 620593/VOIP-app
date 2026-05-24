package com.zerocost.voip.webrtc

import android.content.Context
import android.util.Log
import org.webrtc.*

class WebRtcClient(
    private val context: Context,
    private val listener: WebRtcListener
) {
    private val tag = "WebRtcClient"

    interface WebRtcListener {
        fun onLocalIceCandidate(candidate: IceCandidate)
        fun onIceConnectionStateChanged(state: PeerConnection.IceConnectionState)
        fun onAudioTrackAdded(track: AudioTrack)
    }

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var localAudioTrack: AudioTrack? = null
    private var localAudioSource: AudioSource? = null

    init {
        initWebRtc()
    }

    private fun initWebRtc() {
        // 1. Initialize PeerConnectionFactory options
        val initializeOptions = PeerConnectionFactory.InitializationOptions.builder(context)
            .setEnableInternalTracer(true)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initializeOptions)

        // 2. Create factory
        val options = PeerConnectionFactory.Options()
        peerConnectionFactory = PeerConnectionFactory.builder()
            .setOptions(options)
            .createPeerConnectionFactory()

        // 3. Setup RTC Configuration with Google's free public STUN server
        val rtcConfig = PeerConnection.RTCConfiguration(
            listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        ).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        // 4. Create PeerConnection
        peerConnection = peerConnectionFactory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {
                Log.d(tag, "SignalingState changed: $state")
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(tag, "IceConnectionState changed: $state")
                state?.let { listener.onIceConnectionStateChanged(it) }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                Log.d(tag, "IceGatheringState changed: $state")
            }

            override fun onIceCandidate(candidate: IceCandidate?) {
                Log.d(tag, "New Local ICE Candidate gathered")
                candidate?.let { listener.onLocalIceCandidate(it) }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {
                Log.d(tag, "Stream added")
                if (stream != null && stream.audioTracks.isNotEmpty()) {
                    listener.onAudioTrackAdded(stream.audioTracks[0])
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {}

            override fun onDataChannel(channel: DataChannel?) {}

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                Log.d(tag, "Track added")
                val track = receiver?.track() as? AudioTrack
                if (track != null) {
                    listener.onAudioTrackAdded(track)
                }
            }
        })

        // 5. Initialize local audio tracks
        createLocalAudioTrack()
    }

    private fun createLocalAudioTrack() {
        val audioConstraints = MediaConstraints().apply {
            // Echo cancellation & noise reduction enabled for clear VoIP calls
            mandatory.add(MediaConstraints.KeyValuePair("echoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("noiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("highpassFilter", "true"))
        }
        localAudioSource = peerConnectionFactory?.createAudioSource(audioConstraints)
        localAudioTrack = peerConnectionFactory?.createAudioTrack("local_audio_track_id", localAudioSource)
        
        // Add track to PeerConnection
        peerConnection?.addTrack(localAudioTrack, listOf("local_stream_id"))
    }

    fun startCall(onOfferCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        }

        peerConnection?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                desc?.let {
                    peerConnection?.setLocalDescription(object : SdpObserver {
                        override fun onCreateSuccess(p0: SessionDescription?) {}
                        override fun onSetSuccess() {
                            Log.d(tag, "Local description set successfully for Offer")
                            onOfferCreated(desc)
                        }
                        override fun onCreateFailure(p0: String?) {}
                        override fun onSetFailure(p0: String?) {
                            Log.e(tag, "Failed to set local SDP Offer: $p0")
                        }
                    }, desc)
                }
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(p0: String?) {
                Log.e(tag, "Failed to create SDP Offer: $p0")
            }
            override fun onSetFailure(p0: String?) {}
        }, constraints)
    }

    fun handleIncomingCall(offer: SessionDescription, onAnswerCreated: (SessionDescription) -> Unit) {
        peerConnection?.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                Log.d(tag, "Remote SDP Offer set successfully, creating Answer")
                createAnswer(onAnswerCreated)
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(p0: String?) {
                Log.e(tag, "Failed to set remote SDP Offer: $p0")
            }
        }, offer)
    }

    private fun createAnswer(onAnswerCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        }

        peerConnection?.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                desc?.let {
                    peerConnection?.setLocalDescription(object : SdpObserver {
                        override fun onCreateSuccess(p0: SessionDescription?) {}
                        override fun onSetSuccess() {
                            Log.d(tag, "Local SDP Answer set successfully")
                            onAnswerCreated(desc)
                        }
                        override fun onCreateFailure(p0: String?) {}
                        override fun onSetFailure(p0: String?) {
                            Log.e(tag, "Failed to set local SDP Answer: $p0")
                        }
                    }, desc)
                }
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(p0: String?) {
                Log.e(tag, "Failed to create SDP Answer: $p0")
            }
            override fun onSetFailure(p0: String?) {}
        }, constraints)
    }

    fun handleAnswer(answer: SessionDescription) {
        peerConnection?.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                Log.d(tag, "Remote SDP Answer set successfully")
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(p0: String?) {
                Log.e(tag, "Failed to set remote SDP Answer: $p0")
            }
        }, answer)
    }

    fun addRemoteIceCandidate(candidate: IceCandidate) {
        peerConnection?.addIceCandidate(candidate)
        Log.d(tag, "Remote ICE Candidate injected")
    }

    fun close() {
        try {
            peerConnection?.close()
            localAudioSource?.dispose()
            peerConnectionFactory?.dispose()
            Log.d(tag, "WebRTC resources fully closed")
        } catch (e: Exception) {
            Log.e(tag, "Error closing WebRTC client: ${e.message}")
        }
    }
}
