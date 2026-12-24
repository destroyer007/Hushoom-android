package com.hushroom.app.utils

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.util.Log
import android.widget.Toast
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.model.AudioRoute
import com.hushroom.app.data.model.CallParticipant
import com.hushroom.app.data.model.CallSession
import com.hushroom.app.data.model.CallStatus
import com.hushroom.app.data.model.CallTokenRequest
import com.hushroom.app.data.model.ParticipantStatus
import com.hushroom.app.data.remote.HushroomApiService
import com.hushroom.app.data.remote.SocketService
import com.hushroom.app.service.CallForegroundService
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import io.livekit.android.LiveKit
import io.livekit.android.RoomOptions
import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.VideoPreset169
import io.livekit.android.room.track.VideoCodec
import io.livekit.android.room.participant.VideoTrackPublishDefaults
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class AudioCallManager(
    private val context: Context,
    private val socketService: SocketService,
    private val apiService: HushroomApiService,
    private val sessionManager: SessionManager
) {
    private val TAG = "AudioCallManager"
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    private val _callSession = MutableStateFlow<CallSession?>(null)
    val callSession: StateFlow<CallSession?> = _callSession.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private var livekitRoom: Room? = null
    private var timerJob: Job? = null
    private val audioRouteManager = AudioRouteManager(context)

    private var outgoingToneGenerator: ToneGenerator? = null
    private var incomingRingtone: Ringtone? = null
    private var ringtoneJob: Job? = null

    private val participantDisconnectJobs = mutableMapOf<String, Job>()
    private var roomDisconnectJob: Job? = null
    private var connectJob: Job? = null

    init {
        listenToSignaling()
    }

    private fun startOutgoingRingTone() {
        ringtoneJob?.cancel()
        ringtoneJob = scope.launch(Dispatchers.IO) {
            try {
                synchronized(this@AudioCallManager) {
                    stopRingtoneInternal()
                }
                val currentStatus = _callSession.value?.status
                if (!isActive || currentStatus == CallStatus.ENDED || currentStatus == CallStatus.FAILED) return@launch

                val toneGen = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
                synchronized(this@AudioCallManager) {
                    outgoingToneGenerator = toneGen
                }
                if (isActive && _callSession.value?.status != CallStatus.ENDED && _callSession.value?.status != CallStatus.FAILED) {
                    try {
                        toneGen.startTone(ToneGenerator.TONE_SUP_RINGTONE)
                    } catch (e: Throwable) {
                        Log.w(TAG, "Error starting outgoing tone", e)
                    }
                } else {
                    synchronized(this@AudioCallManager) {
                        stopRingtoneInternal()
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error playing outgoing ring tone", e)
            }
        }
    }

    private fun startIncomingRingTone() {
        ringtoneJob?.cancel()
        ringtoneJob = scope.launch(Dispatchers.IO) {
            try {
                synchronized(this@AudioCallManager) {
                    stopRingtoneInternal()
                }
                val currentStatus = _callSession.value?.status
                if (!isActive || currentStatus == CallStatus.ENDED || currentStatus == CallStatus.FAILED) return@launch

                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                synchronized(this@AudioCallManager) {
                    incomingRingtone = ringtone
                }
                if (isActive && _callSession.value?.status != CallStatus.ENDED && _callSession.value?.status != CallStatus.FAILED) {
                    try {
                        ringtone?.play()
                    } catch (e: Throwable) {
                        Log.w(TAG, "Error starting ringtone play", e)
                    }
                } else {
                    synchronized(this@AudioCallManager) {
                        stopRingtoneInternal()
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error playing incoming ringtone", e)
            }
        }
    }

    private fun stopRingtone() {
        ringtoneJob?.cancel()
        scope.launch(Dispatchers.IO) {
            synchronized(this@AudioCallManager) {
                stopRingtoneInternal()
            }
        }
    }

    private fun stopRingtoneInternal() {
        val toneGen = outgoingToneGenerator
        outgoingToneGenerator = null
        if (toneGen != null) {
            try {
                toneGen.stopTone()
            } catch (e: Throwable) {
                Log.w(TAG, "Error stopping tone generator", e)
            }
            try {
                toneGen.release()
            } catch (e: Throwable) {
                Log.w(TAG, "Error releasing tone generator", e)
            }
        }

        val ringtone = incomingRingtone
        incomingRingtone = null
        if (ringtone != null) {
            try {
                ringtone.stop()
            } catch (e: Throwable) {
                Log.w(TAG, "Error stopping ringtone", e)
            }
        }
    }

    private fun listenToSignaling() {
        scope.launch {
            socketService.incomingCallFlow.collect { incoming ->
                if (_callSession.value == null || _callSession.value?.status == CallStatus.ENDED) {
                    val resolvedTargetId = if (!incoming.isGroup) incoming.callerId else incoming.targetId
                    val currentUserId = sessionManager.currentUser?.id ?: ""
                    val currentUserName = sessionManager.currentUser?.name ?: sessionManager.currentUser?.username ?: "Me"

                    val initialParticipants = mutableListOf(
                        CallParticipant(
                            id = incoming.callerId,
                            name = incoming.callerName,
                            status = ParticipantStatus.RINGING
                        )
                    )
                    if (currentUserId.isNotEmpty() && currentUserId != incoming.callerId) {
                        initialParticipants.add(
                            CallParticipant(
                                id = currentUserId,
                                name = currentUserName,
                                status = ParticipantStatus.RINGING
                            )
                        )
                    }

                    val displayTitle = if (!incoming.isGroup && incoming.callerName.isNotBlank()) {
                        incoming.callerName
                    } else {
                        incoming.title
                    }

                    _callSession.value = CallSession(
                        callId = incoming.callId,
                        roomName = incoming.callId,
                        targetId = resolvedTargetId,
                        title = displayTitle,
                        isGroup = incoming.isGroup,
                        callerId = incoming.callerId,
                        callerName = incoming.callerName,
                        status = CallStatus.RINGING_INCOMING,
                        participants = initialParticipants.distinctBy { it.id },
                        isVideoCall = incoming.isVideoCall,
                        isCameraEnabled = incoming.isVideoCall,
                        isSpeakerOn = incoming.isVideoCall,
                        audioRoute = if (incoming.isVideoCall) AudioRoute.SPEAKER else AudioRoute.EARPIECE
                    )
                    socketService.emitCallDelivered(incoming.callId, incoming.callerId)
                    socketService.emitCallRinging(incoming.callId, incoming.callerId)
                    startIncomingRingTone()
                }
            }
        }

        scope.launch {
            socketService.callDeliveredFlow.collect { delivered ->
                val current = _callSession.value
                if (current != null && current.callId == delivered.callId) {
                    updateParticipantStatus(delivered.userId, ParticipantStatus.DELIVERED)
                }
            }
        }

        scope.launch {
            socketService.callRingingFlow.collect { ringing ->
                val current = _callSession.value
                if (current != null && current.callId == ringing.callId) {
                    _callSession.value = current.copy(status = CallStatus.RINGING_OUTGOING)
                    updateParticipantStatus(ringing.userId, ParticipantStatus.RINGING)
                }
            }
        }

        scope.launch {
            socketService.callAcceptedFlow.collect { accepted ->
                val current = _callSession.value
                if (current != null && current.callId == accepted.callId) {
                    stopRingtone()
                    updateParticipantStatus(accepted.userId, ParticipantStatus.ACCEPTED)
                    if (current.status != CallStatus.CONNECTING && current.status != CallStatus.CONNECTED) {
                        _callSession.value = current.copy(status = CallStatus.CONNECTING)
                        connectToLiveKitRoom(current.callId, current.roomName)
                    }
                }
            }
        }

        scope.launch {
            socketService.participantStatusFlow.collect { pStatus ->
                val current = _callSession.value
                if (current != null && current.callId == pStatus.callId) {
                    val pEnumStatus = try {
                        ParticipantStatus.valueOf(pStatus.status)
                    } catch (_: Exception) {
                        ParticipantStatus.CONNECTED
                    }
                    updateParticipantStatus(pStatus.userId, pEnumStatus)
                }
            }
        }

        scope.launch {
            socketService.callEndedFlow.collect { ended ->
                val current = _callSession.value
                if (current != null && current.callId == ended.callId) {
                    if (!current.isGroup || ended.userId == current.callerId) {
                        endCall()
                    } else {
                        updateParticipantStatus(ended.userId, ParticipantStatus.LEFT)
                    }
                }
            }
        }
    }

    val activeRoom: Room? get() = livekitRoom

    fun startCall(targetId: String, title: String, isGroup: Boolean, isVideoCall: Boolean = false) {
        val currentUserId = sessionManager.currentUser?.id ?: ""
        val currentUserName = sessionManager.currentUser?.name ?: sessionManager.currentUser?.username ?: "Me"
        val callId = UUID.randomUUID().toString()

        val initialParticipants = mutableListOf(
            CallParticipant(id = currentUserId, name = currentUserName, status = ParticipantStatus.CONNECTED)
        )
        if (!isGroup && targetId.isNotEmpty()) {
            initialParticipants.add(
                CallParticipant(id = targetId, name = title, status = ParticipantStatus.INVITED)
            )
        }

        val newSession = CallSession(
            callId = callId,
            roomName = callId,
            targetId = targetId,
            title = title,
            isGroup = isGroup,
            callerId = currentUserId,
            callerName = currentUserName,
            status = CallStatus.INITIATING,
            participants = initialParticipants,
            isVideoCall = isVideoCall,
            isCameraEnabled = isVideoCall,
            isSpeakerOn = isVideoCall,
            audioRoute = if (isVideoCall) AudioRoute.SPEAKER else AudioRoute.EARPIECE
        )

        _callSession.value = newSession
        socketService.emitCallInitiated(callId, targetId, isGroup, title, isVideoCall)

        if (isGroup) {
            _callSession.value = newSession.copy(status = CallStatus.CONNECTING)
            connectToLiveKitRoom(callId, callId)
        } else {
            startOutgoingRingTone()
            _callSession.value = newSession.copy(status = CallStatus.RINGING_OUTGOING)
        }
    }

    fun acceptCall() {
        stopRingtone()
        val current = _callSession.value ?: return
        val currentUserId = sessionManager.currentUser?.id ?: ""
        val currentUserName = sessionManager.currentUser?.name ?: sessionManager.currentUser?.username ?: "Me"

        val updatedParticipants = current.participants.toMutableList()
        val existingIndex = updatedParticipants.indexOfFirst { it.id == currentUserId }
        val meParticipant = CallParticipant(
            id = currentUserId,
            name = currentUserName,
            status = ParticipantStatus.CONNECTING
        )
        if (existingIndex >= 0) {
            updatedParticipants[existingIndex] = meParticipant
        } else {
            updatedParticipants.add(meParticipant)
        }

        _callSession.value = current.copy(
            status = CallStatus.CONNECTING,
            participants = updatedParticipants.distinctBy { it.id },
            isCameraEnabled = current.isVideoCall || current.isCameraEnabled,
            isSpeakerOn = current.isVideoCall || current.isSpeakerOn,
            audioRoute = if (current.isVideoCall || current.isCameraEnabled) AudioRoute.SPEAKER else current.audioRoute
        )

        socketService.emitCallAccepted(current.callId, current.targetId, current.callerId)
        connectToLiveKitRoom(current.callId, current.roomName)
    }

    fun rejectCall() {
        stopRingtone()
        val current = _callSession.value ?: return
        socketService.emitCallRejected(current.callId, current.targetId, current.callerId)
        endCall()
    }

    fun endCall() {
        val current = _callSession.value ?: return
        if (current.status == CallStatus.ENDED) return

        connectJob?.cancel()
        connectJob = null

        participantDisconnectJobs.values.forEach { it.cancel() }
        participantDisconnectJobs.clear()
        roomDisconnectJob?.cancel()
        roomDisconnectJob = null

        stopRingtone()
        socketService.emitCallEnded(current.callId, current.targetId, current.callerId)
        socketService.emitParticipantStatus(current.callId, ParticipantStatus.LEFT.name)
        disconnectLiveKitRoom()
        CallForegroundService.stop(context)
        audioRouteManager.resetAudioMode()
        timerJob?.cancel()
        _callSession.value = current.copy(status = CallStatus.ENDED)
        scope.launch {
            delay(1000)
            if (_callSession.value?.status == CallStatus.ENDED) {
                _callSession.value = null
            }
        }
    }

    fun toggleMute() {
        val current = _callSession.value ?: return
        val nextState = !current.isMuted
        _callSession.value = current.copy(isMuted = nextState)
        scope.launch {
            livekitRoom?.localParticipant?.setMicrophoneEnabled(!nextState)
        }
        CallForegroundService.start(context, current.title, nextState)
    }

    fun toggleSpeaker() {
        val current = _callSession.value ?: return
        val nextState = !current.isSpeakerOn
        val newRoute = if (nextState) AudioRoute.SPEAKER else AudioRoute.EARPIECE
        _callSession.value = current.copy(isSpeakerOn = nextState, audioRoute = newRoute)
        audioRouteManager.setAudioRoute(newRoute)
    }

    fun toggleCamera() {
        val current = _callSession.value ?: return
        val nextState = !current.isCameraEnabled
        _callSession.value = current.copy(isCameraEnabled = nextState, isVideoCall = true)
        scope.launch {
            try {
                livekitRoom?.localParticipant?.setCameraEnabled(nextState)
                if (nextState) {
                    val room = livekitRoom
                    if (room != null) {
                        var track = room.localParticipant.videoTrackPublications
                            .mapNotNull { it.second as? VideoTrack }
                            .firstOrNull()
                        if (track == null) {
                            delay(150)
                            track = room.localParticipant.videoTrackPublications
                                .mapNotNull { it.second as? VideoTrack }
                                .firstOrNull()
                        }
                        _localVideoTrack.value = track
                    }
                } else {
                    _localVideoTrack.value = null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error toggling camera", e)
            }
        }
    }

    private fun syncVideoTracks(room: Room) {
        val localTrack = room.localParticipant.videoTrackPublications
            .mapNotNull { it.second as? VideoTrack }
            .firstOrNull()
        _localVideoTrack.value = localTrack

        val remoteTrack = room.remoteParticipants.values
            .flatMap { it.videoTrackPublications }
            .mapNotNull { it.second as? VideoTrack }
            .firstOrNull()
        _remoteVideoTrack.value = remoteTrack
    }

    private fun connectToLiveKitRoom(callId: String, roomName: String) {
        val currentStatus = _callSession.value?.status
        if (currentStatus == CallStatus.CONNECTED && livekitRoom != null) {
            Log.d(TAG, "Already connected to LiveKit room $roomName")
            return
        }
        if (connectJob?.isActive == true) {
            Log.d(TAG, "LiveKit room connection already in progress for $roomName")
            return
        }

        connectJob = scope.launch(Dispatchers.IO) {
            try {
                audioRouteManager.setCallAudioMode()
                val desiredRoute = _callSession.value?.audioRoute ?: AudioRoute.EARPIECE
                audioRouteManager.setAudioRoute(desiredRoute)

                val response = try {
                    apiService.getCallToken(CallTokenRequest(callId, roomName))
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.w(TAG, "Backend LiveKit token fetch failed; attempting fallback url", e)
                    null
                }

                val body = response?.body()
                val tokenData = body?.data
                val token = tokenData?.token ?: body?.tokenDirect
                var rawUrl = tokenData?.livekitUrl
                    ?: body?.livekitUrlDirect
                    ?: sessionManager.baseUrl.replace(":8000", ":7880")
                val baseHost = sessionManager.baseUrl.toHttpUrlOrNull()?.host
                if (!baseHost.isNullOrEmpty() && (rawUrl.contains("localhost") || rawUrl.contains("127.0.0.1"))) {
                    rawUrl = rawUrl.replace("localhost", baseHost).replace("127.0.0.1", baseHost)
                }
                val livekitUrl = rawUrl
                    .replace("http://", "ws://")
                    .replace("https://", "wss://")

                if (token.isNullOrBlank()) {
                    Log.e(TAG, "No valid token received for LiveKit room $roomName")
                    scope.launch(Dispatchers.Main) {
                        _callSession.value = _callSession.value?.copy(status = CallStatus.FAILED)
                    }
                    return@launch
                }

                if (_callSession.value?.status == CallStatus.ENDED || _callSession.value?.status == CallStatus.FAILED) return@launch

                if (livekitRoom != null) {
                    disconnectLiveKitRoom()
                }
                val roomOptions = RoomOptions(
                    adaptiveStream = true,
                    dynacast = true,
                    videoTrackCaptureDefaults = LocalVideoTrackOptions(
                        position = CameraPosition.FRONT,
                        captureParams = VideoPreset169.H720.capture
                    ),
                    videoTrackPublishDefaults = VideoTrackPublishDefaults(
                        videoEncoding = VideoPreset169.H720.encoding,
                        simulcast = true,
                        videoCodec = VideoCodec.H264.codecName
                    )
                )
                val room = LiveKit.create(context, options = roomOptions)
                livekitRoom = room

                if (_callSession.value?.status == CallStatus.ENDED || _callSession.value?.status == CallStatus.FAILED) {
                    room.disconnect()
                    room.release()
                    return@launch
                }

                listenToLiveKitRoomEvents(room)

                room.connect(livekitUrl, token)
                room.localParticipant.setMicrophoneEnabled(!(_callSession.value?.isMuted ?: false))
                if (_callSession.value?.isVideoCall == true || _callSession.value?.isCameraEnabled == true) {
                    try {
                        room.localParticipant.setCameraEnabled(true)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error enabling camera in LiveKit room", e)
                    }
                }
                syncVideoTracks(room)

                scope.launch(Dispatchers.Main) {
                    val current = _callSession.value
                    if (current != null && current.status != CallStatus.ENDED && current.status != CallStatus.FAILED) {
                        val activeRoute = current.audioRoute
                        _callSession.value = current.copy(
                            status = CallStatus.CONNECTED,
                            livekitUrl = livekitUrl,
                            token = token
                        )
                        val currentUserId = sessionManager.currentUser?.id ?: ""
                        updateParticipantStatus(currentUserId, ParticipantStatus.CONNECTED)
                        socketService.emitParticipantStatus(callId, ParticipantStatus.CONNECTED.name)
                        audioRouteManager.setAudioRoute(activeRoute)
                        CallForegroundService.start(context, current.title, current.isMuted)
                        startTimer()
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e(TAG, "Error connecting to LiveKit room", e)
                val errorMsg = if (e.message?.contains("invalid authorization token") == true || e.message?.contains("401") == true || e.cause?.message?.contains("401") == true) {
                    "LiveKit Auth Error: Backend LIVEKIT_API_SECRET does not match LiveKit Server secret."
                } else {
                    "Error connecting to video call server."
                }
                scope.launch(Dispatchers.Main) {
                    Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                    _callSession.value = _callSession.value?.copy(status = CallStatus.FAILED)
                }
            }
        }
    }

    private fun listenToLiveKitRoomEvents(room: Room) {
        scope.launch {
            room.events.collect { event ->
                when (event) {
                    is RoomEvent.TrackSubscribed -> {
                        val track = event.track
                        if (track is VideoTrack) {
                            _remoteVideoTrack.value = track
                        }
                        syncVideoTracks(room)
                    }
                    is RoomEvent.TrackUnsubscribed -> {
                        val track = event.track
                        if (track == _remoteVideoTrack.value) {
                            val remaining = room.remoteParticipants.values
                                .flatMap { it.videoTrackPublications }
                                .mapNotNull { it.second as? VideoTrack }
                                .firstOrNull { it != track }
                            _remoteVideoTrack.value = remaining
                        }
                        syncVideoTracks(room)
                    }
                    is RoomEvent.TrackPublished -> {
                        if (event.participant == room.localParticipant) {
                            val track = event.publication.track
                            if (track is VideoTrack) {
                                _localVideoTrack.value = track
                            } else {
                                scope.launch {
                                    delay(150)
                                    val resolved = event.publication.track as? VideoTrack
                                        ?: room.localParticipant.videoTrackPublications
                                            .mapNotNull { it.second as? VideoTrack }
                                            .firstOrNull()
                                    if (resolved != null) {
                                        _localVideoTrack.value = resolved
                                    }
                                }
                            }
                        } else {
                            syncVideoTracks(room)
                        }
                    }
                    is RoomEvent.TrackUnpublished -> {
                        if (event.participant == room.localParticipant) {
                            val track = event.publication.track
                            if (track == _localVideoTrack.value) {
                                val remaining = room.localParticipant.videoTrackPublications
                                    .mapNotNull { it.second as? VideoTrack }
                                    .firstOrNull { it != track }
                                _localVideoTrack.value = remaining
                            }
                        } else {
                            syncVideoTracks(room)
                        }
                    }
                    is RoomEvent.ParticipantConnected -> {
                        val pId = event.participant.identity?.value ?: ""
                        val pName = event.participant.name ?: pId
                        if (pId.isNotEmpty()) {
                            participantDisconnectJobs[pId]?.cancel()
                            participantDisconnectJobs.remove(pId)
                            addOrUpdateParticipant(pId, pName, ParticipantStatus.CONNECTED)
                        }
                        syncVideoTracks(room)
                    }
                    is RoomEvent.ParticipantDisconnected -> {
                        val pId = event.participant.identity?.value ?: ""
                        Log.d(TAG, "LiveKit participant disconnected: $pId")
                        if (pId.isNotEmpty()) {
                            handleParticipantDisconnectedWithGracePeriod(pId)
                        } else {
                            val current = _callSession.value
                            if (current != null && !current.isGroup) {
                                handleParticipantDisconnectedWithGracePeriod(current.targetId)
                            }
                        }
                        syncVideoTracks(room)
                    }
                    is RoomEvent.TrackMuted -> {
                        syncVideoTracks(room)
                    }
                    is RoomEvent.TrackUnmuted -> {
                        syncVideoTracks(room)
                    }
                    is RoomEvent.Reconnecting -> {
                        val currentUserId = sessionManager.currentUser?.id ?: ""
                        updateParticipantStatus(currentUserId, ParticipantStatus.RECONNECTING)
                    }
                    is RoomEvent.Reconnected -> {
                        val currentUserId = sessionManager.currentUser?.id ?: ""
                        updateParticipantStatus(currentUserId, ParticipantStatus.CONNECTED)
                        syncVideoTracks(room)
                    }
                    is RoomEvent.Disconnected -> {
                        Log.d(TAG, "LiveKit room disconnected event received")
                        handleRoomDisconnectedWithGracePeriod()
                    }
                    else -> {}
                }
            }
        }
    }

    private fun handleParticipantDisconnectedWithGracePeriod(userId: String) {
        val current = _callSession.value ?: return
        if (current.status == CallStatus.ENDED || current.status == CallStatus.FAILED) return

        updateParticipantStatus(userId, ParticipantStatus.RECONNECTING)

        participantDisconnectJobs[userId]?.cancel()
        participantDisconnectJobs[userId] = scope.launch {
            delay(10000)
            if (isActive) {
                Log.d(TAG, "Grace period expired for participant $userId, marking as LEFT")
                updateParticipantStatus(userId, ParticipantStatus.LEFT)
            }
        }
    }

    private fun handleRoomDisconnectedWithGracePeriod() {
        val current = _callSession.value ?: return
        if (current.status == CallStatus.ENDED || current.status == CallStatus.FAILED) return

        roomDisconnectJob?.cancel()
        roomDisconnectJob = scope.launch {
            delay(8000)
            val currentStatus = _callSession.value?.status
            if (isActive && currentStatus != null && currentStatus != CallStatus.ENDED && currentStatus != CallStatus.FAILED) {
                Log.d(TAG, "Room disconnect grace period expired, ending call")
                endCall()
            }
        }
    }

    private fun disconnectLiveKitRoom() {
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        val roomToDisconnect = livekitRoom
        livekitRoom = null
        if (roomToDisconnect != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    roomToDisconnect.localParticipant.setMicrophoneEnabled(false)
                } catch (e: Throwable) {
                    Log.w(TAG, "Error disabling microphone on disconnect", e)
                }
                try {
                    roomToDisconnect.disconnect()
                } catch (e: Throwable) {
                    Log.e(TAG, "Error disconnecting LiveKit room", e)
                }
                try {
                    roomToDisconnect.release()
                } catch (e: Throwable) {
                    Log.w(TAG, "Error releasing LiveKit room", e)
                }
            }
        }
    }

    private fun addOrUpdateParticipant(userId: String, name: String, status: ParticipantStatus) {
        if (userId.isEmpty()) return
        val current = _callSession.value ?: return
        val currentUserId = sessionManager.currentUser?.id ?: ""
        val updated = current.participants.toMutableList()

        val index = updated.indexOfFirst {
            it.id == userId || (!current.isGroup && userId != currentUserId && it.id != currentUserId)
        }

        val participant = CallParticipant(
            id = userId,
            name = if (name.isNotEmpty()) name else (updated.getOrNull(index)?.name ?: "Participant"),
            status = status
        )
        if (index >= 0) {
            updated[index] = participant
        } else {
            updated.add(participant)
        }
        val distinctUpdated = updated.distinctBy { it.id }
        _callSession.value = current.copy(participants = distinctUpdated)
        checkAndHandleAutoEndCall(current, distinctUpdated)
    }

    private fun updateParticipantStatus(userId: String, status: ParticipantStatus) {
        if (userId.isEmpty()) return
        val current = _callSession.value ?: return
        val currentUserId = sessionManager.currentUser?.id ?: ""

        if (status == ParticipantStatus.CONNECTED || status == ParticipantStatus.ACCEPTED) {
            participantDisconnectJobs[userId]?.cancel()
            participantDisconnectJobs.remove(userId)
            roomDisconnectJob?.cancel()
            roomDisconnectJob = null
        }

        val updated = current.participants.toMutableList()
        val index = updated.indexOfFirst {
            it.id == userId || (!current.isGroup && userId != currentUserId && it.id != currentUserId)
        }

        if (index >= 0) {
            val existing = updated[index]
            val newStatus = if ((existing.status == ParticipantStatus.CONNECTED || existing.status == ParticipantStatus.CONNECTING) &&
                (status == ParticipantStatus.ACCEPTED || status == ParticipantStatus.RINGING || status == ParticipantStatus.DELIVERED || status == ParticipantStatus.INVITED)
            ) {
                existing.status
            } else {
                status
            }
            updated[index] = existing.copy(id = userId, status = newStatus)
        } else if (userId.isNotEmpty()) {
            updated.add(CallParticipant(id = userId, name = "Participant", status = status))
        }

        val distinctUpdated = updated.distinctBy { it.id }
        _callSession.value = current.copy(participants = distinctUpdated)
        checkAndHandleAutoEndCall(current, distinctUpdated)
    }

    private fun checkAndHandleAutoEndCall(current: CallSession, participants: List<CallParticipant>) {
        if (current.status == CallStatus.ENDED || current.status == CallStatus.FAILED) return

        val currentUserId = sessionManager.currentUser?.id ?: ""
        val otherParticipants = participants.filter { it.id != currentUserId }

        val hasPendingOrActiveOthers = otherParticipants.any {
            it.status == ParticipantStatus.CONNECTED ||
            it.status == ParticipantStatus.CONNECTING ||
            it.status == ParticipantStatus.RECONNECTING ||
            it.status == ParticipantStatus.ACCEPTED ||
            it.status == ParticipantStatus.RINGING ||
            it.status == ParticipantStatus.DELIVERED ||
            it.status == ParticipantStatus.INVITED
        }
        val hasEndedOthers = otherParticipants.any {
            it.status == ParticipantStatus.LEFT ||
            it.status == ParticipantStatus.DECLINED ||
            it.status == ParticipantStatus.FAILED ||
            it.status == ParticipantStatus.MISSED
        }

        if (!current.isGroup) {
            if (!hasPendingOrActiveOthers && hasEndedOthers) {
                Log.d(TAG, "Auto-ending 1-on-1 call because remote participant is disconnected")
                endCall()
            }
        } else {
            if (otherParticipants.isNotEmpty() && !hasPendingOrActiveOthers && hasEndedOthers) {
                Log.d(TAG, "Auto-ending group call because all other participants left/declined/failed")
                endCall()
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch(Dispatchers.Main) {
            while (isActive && _callSession.value?.status == CallStatus.CONNECTED) {
                delay(1000)
                _callSession.value?.let { current ->
                    _callSession.value = current.copy(durationSeconds = current.durationSeconds + 1)
                }
            }
        }
    }
}
