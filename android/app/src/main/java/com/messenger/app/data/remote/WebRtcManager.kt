package com.messenger.app.data.remote

import android.content.Context
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * WebRTC manager — голос/видео звонки как в Telegram.
 * Сигналинг через SocketManager (call:offer/answer/ice/hangup), STUN Google.
 * Видео рендер можно добавить через SurfaceViewRenderer.
 */
class WebRtcManager(private val ctx: Context, private val socket: SocketManager) {
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var callId: Int = 0
    private var remoteId: Int = 0
    var isMuted = false
    var isVideoEnabled = false

    init {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx).createInitializationOptions())
        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(JavaAudioDeviceModule.builder(ctx).createAudioDeviceModule())
            .createPeerConnectionFactory()
    }

    fun initCall(targetId: Int, callId: Int, isVideo: Boolean = false) {
        this.callId = callId; this.remoteId = targetId; this.isVideoEnabled = isVideo
        createPeerConnection()
    }

    private fun createPeerConnection() {
        val iceServers = listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer())
        pc = factory?.createPeerConnection(iceServers, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) { socket.callIce(remoteId, c.sdp, c.sdpMid, c.sdpMLineIndex, callId) }
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onConnectionChange(p0: PeerConnection.PeerConnectionState?) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
        })
        // аудио
        val audioSource = factory?.createAudioSource(MediaConstraints())
        val audioTrack = factory?.createAudioTrack("audio0", audioSource)
        pc?.addTrack(audioTrack)
        if (isVideoEnabled) {
            val cam = Camera2Enumerator(ctx)
            val capturer = cam.createCapturer(cam.deviceNames.firstOrNull() ?: return, null)
            val videoSource = factory?.createVideoSource(capturer.isScreencast)
            val videoTrack = factory?.createVideoTrack("video0", videoSource)
            pc?.addTrack(videoTrack)
            capturer.startCapture(640,480,30)
        }
    }

    fun createOffer(onSdp: (String)->Unit){
        pc?.createOffer(object : SdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?){
                if(desc==null) return
                pc?.setLocalDescription(this, desc)
                onSdp(desc.description)
                socket.callOffer(remoteId, desc.description, callId)
            }
            override fun onSetSuccess(){}
            override fun onCreateFailure(p0:String?){}
            override fun onSetFailure(p0:String?){}
        }, MediaConstraints())
    }
    fun handleOffer(sdp:String, onAnswer: (String)->Unit){
        pc?.setRemoteDescription(object : SdpObserver() {
            override fun onCreateSuccess(p0:SessionDescription?){}
            override fun onSetSuccess(){ createAnswer(onAnswer) }
            override fun onCreateFailure(p0:String?){}
            override fun onSetFailure(p0:String?){}
        }, SessionDescription(SessionDescription.Type.OFFER, sdp))
    }
    private fun createAnswer(onSdp:(String)->Unit){
        pc?.createAnswer(object : SdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?){
                if(desc==null) return
                pc?.setLocalDescription(this, desc)
                onSdp(desc.description)
                socket.callAnswer(remoteId, desc.description, callId)
            }
            override fun onSetSuccess(){}; override fun onCreateFailure(p0:String?){}; override fun onSetFailure(p0:String?){}
        }, MediaConstraints())
    }
    fun handleAnswer(sdp:String){
        pc?.setRemoteDescription(SdpObserverNoop(), SessionDescription(SessionDescription.Type.ANSWER, sdp))
    }
    fun handleIce(sdp:String, sdpMid:String?, idx:Int){
        pc?.addIceCandidate(IceCandidate(sdpMid, idx, sdp))
    }
    fun toggleMute(mute:Boolean){ isMuted=mute; }
    fun hangup(){ try{ socket.callHangup(remoteId, callId); pc?.close() } catch(e: Exception){}; pc=null }

    private open class SdpObserver: org.webrtc.SdpObserver{
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(msg: String?) {}
        override fun onSetFailure(msg: String?) {}
    }
    private class SdpObserverNoop: SdpObserver()
}
