package com.zerocost.voip.telecom

import android.telecom.Connection
import android.telecom.DisconnectCause

class MyConnection : Connection() {
    
    companion object {
        var activeConnection: MyConnection? = null
        var listener: CallListener? = null
    }

    interface CallListener {
        fun onAnswered()
        fun onRejected()
        fun onDisconnected()
        fun onMuted(isMuted: Boolean)
    }

    override fun onAnswer() {
        super.onAnswer()
        setActive()
        activeConnection = this
        listener?.onAnswered()
    }

    override fun onReject() {
        super.onReject()
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
        listener?.onRejected()
        activeConnection = null
        destroy()
    }

    override fun onDisconnect() {
        super.onDisconnect()
        setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
        listener?.onDisconnected()
        activeConnection = null
        destroy()
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(state: android.telecom.CallAudioState?) {
        super.onCallAudioStateChanged(state)
        val isMuted = state?.isMuted ?: false
        listener?.onMuted(isMuted)
    }
}
