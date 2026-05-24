package com.zerocost.voip.webrtc

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

class SignalingClient(private val db: FirebaseFirestore, private val callId: String) {

    private val tag = "SignalingClient"

    fun sendSdpOffer(sdpDescription: String) {
        val offerMap = hashMapOf("type" to "OFFER", "sdp" to sdpDescription)
        db.collection("calls").document(callId)
            .set(offerMap)
            .addOnSuccessListener { Log.d(tag, "SDP Offer written to Firestore") }
            .addOnFailureListener { e -> Log.e(tag, "Failed to write SDP Offer: ${e.message}") }
    }

    fun sendSdpAnswer(sdpDescription: String) {
        val answerMap = hashMapOf("type" to "ANSWER", "sdp" to sdpDescription)
        db.collection("calls").document(callId)
            .update(answerMap as Map<String, Any>)
            .addOnSuccessListener { Log.d(tag, "SDP Answer updated in Firestore") }
            .addOnFailureListener { e -> Log.e(tag, "Failed to update SDP Answer: ${e.message}") }
    }

    fun sendLocalIceCandidate(candidate: IceCandidate) {
        val candidateMap = hashMapOf(
            "sdpMid" to candidate.sdpMid,
            "sdpMLineIndex" to candidate.sdpMLineIndex,
            "candidate" to candidate.sdp
        )
        db.collection("calls").document(callId)
            .collection("iceCandidates")
            .add(candidateMap)
            .addOnSuccessListener { Log.d(tag, "Local ICE Candidate sent") }
            .addOnFailureListener { e -> Log.e(tag, "Failed to send local ICE candidate: ${e.message}") }
    }

    fun listenForSdpAndIce(
        onOfferReceived: (SessionDescription) -> Unit,
        onAnswerReceived: (SessionDescription) -> Unit,
        onIceCandidateReceived: (IceCandidate) -> Unit
    ) {
        // Listen to SDP document changes
        db.collection("calls").document(callId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(tag, "Error listening for SDP: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val type = snapshot.getString("type")
                val sdp = snapshot.getString("sdp")
                if (sdp != null) {
                    if (type == "OFFER") {
                        onOfferReceived(SessionDescription(SessionDescription.Type.OFFER, sdp))
                    } else if (type == "ANSWER") {
                        onAnswerReceived(SessionDescription(SessionDescription.Type.ANSWER, sdp))
                    }
                }
            }
        }

        // Listen for incoming remote ICE candidates
        db.collection("calls").document(callId).collection("iceCandidates")
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e(tag, "Error listening for ICE candidates: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshots != null) {
                    for (doc in snapshots.documentChanges) {
                        if (doc.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                            val data = doc.document.data
                            val sdpMid = data["sdpMid"] as? String
                            val sdpMLineIndex = (data["sdpMLineIndex"] as? Long)?.toInt()
                            val candidateStr = data["candidate"] as? String

                            if (sdpMid != null && sdpMLineIndex != null && candidateStr != null) {
                                onIceCandidateReceived(IceCandidate(sdpMid, sdpMLineIndex, candidateStr))
                            }
                        }
                    }
                }
            }
    }

    fun clearSignaling() {
        // Clean up Firestore documents when call ends to release resources
        db.collection("calls").document(callId)
            .collection("iceCandidates")
            .get()
            .addOnSuccessListener { querySnapshot ->
                val batch = db.batch()
                for (doc in querySnapshot) {
                    batch.delete(doc.reference)
                }
                batch.delete(db.collection("calls").document(callId))
                batch.commit()
                    .addOnSuccessListener { Log.d(tag, "Signaling database fully cleared for call: $callId") }
            }
            .addOnFailureListener { e -> Log.w(tag, "Failed to fully clear signaling database: ${e.message}") }
    }
}
