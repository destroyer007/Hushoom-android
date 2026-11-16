package com.hushroom.app.utils

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.os.Build
import android.util.Log
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.model.CallParticipant
import com.hushroom.app.data.model.CallSession
import com.hushroom.app.data.model.CallStatus
import com.hushroom.app.data.remote.SocketService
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
    private val sessionManager: SessionManager
) {
    private val TAG = "AudioCallManager"
    private val scope = CoroutineScope(Dispatchers.Default + Job())

    private val _callSession = MutableStateFlow<CallSession?>(null)
    val callSession: StateFlow<CallSession?> = _callSession.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var recordJob: Job? = null
    private var timerJob: Job? = null
    private var audioManager: AudioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val sampleRate = 16000
    private val channelConfigIn = AudioFormat.CHANNEL_IN_MONO
    private val channelConfigOut = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    init {
        listenToSignaling()
    }

    private var outgoingToneGenerator: ToneGenerator? = null
    private var incomingRingtone: Ringtone? = null

    private fun startOutgoingRingTone() {
        try {
            stopRingtone()
            outgoingToneGenerator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
            outgoingToneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE)
        } catch (e: Exception) {
            Log.e(TAG, "Error playing outgoing ring tone", e)
        }
    }

    private fun startIncomingRingTone() {
        try {
            stopRingtone()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            incomingRingtone = RingtoneManager.getRingtone(context, uri)
            incomingRingtone?.play()
        } catch (e: Exception) {
            Log.e(TAG, "Error playing incoming ringtone", e)
        }
    }

    private fun stopRingtone() {
        try {
            outgoingToneGenerator?.stopTone()
            outgoingToneGenerator?.release()
        } catch (_: Exception) {}
        outgoingToneGenerator = null

        try {
            incomingRingtone?.stop()
        } catch (_: Exception) {}
        incomingRingtone = null
    }

    private fun listenToSignaling() {
        scope.launch {
            socketService.incomingCallFlow.collect { incoming ->
                if (_callSession.value == null || _callSession.value?.status == CallStatus.ENDED) {
                    val resolvedTargetId = if (!incoming.isGroup) incoming.callerId else incoming.targetId
                    _callSession.value = CallSession(
                        callId = incoming.callId,
                        targetId = resolvedTargetId,
                        title = incoming.title,
                        isGroup = incoming.isGroup,
                        callerId = incoming.callerId,
                        callerName = incoming.callerName,
                        status = CallStatus.RINGING_INCOMING,
                        participants = listOf(
                            CallParticipant(
                                id = incoming.callerId,
                                name = incoming.callerName
                            )
                        )
                    )
                    startIncomingRingTone()
                }
            }
        }

        scope.launch {
            socketService.callAcceptedFlow.collect { accepted ->
                val current = _callSession.value
                if (current != null && current.callId == accepted.callId) {
                    stopRingtone()
                    val updatedParticipants = current.participants.toMutableList()
                    if (updatedParticipants.none { it.id == accepted.userId }) {
                        updatedParticipants.add(CallParticipant(id = accepted.userId, name = accepted.userName))
                    }
                    _callSession.value = current.copy(
                        status = CallStatus.CONNECTED,
                        participants = updatedParticipants
                    )
                    startAudioHardware()
                    startTimer()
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
                        // Remove participant from group call
                        val updated = current.participants.filterNot { it.id == ended.userId }
                        _callSession.value = current.copy(participants = updated)
                    }
                }
            }
        }

        scope.launch {
            socketService.audioChunkFlow.collect { (_, pcmBytes) ->
                val current = _callSession.value
                if (current != null && current.status == CallStatus.CONNECTED) {
                    audioTrack?.write(pcmBytes, 0, pcmBytes.size)
                }
            }
        }
    }

    fun startCall(targetId: String, title: String, isGroup: Boolean) {
        val currentUserId = sessionManager.currentUser?.id ?: ""
        val currentUserName = sessionManager.currentUser?.name ?: sessionManager.currentUser?.username ?: "Me"
        val callId = UUID.randomUUID().toString()

        val newSession = CallSession(
            callId = callId,
            targetId = targetId,
            title = title,
            isGroup = isGroup,
            callerId = currentUserId,
            callerName = currentUserName,
            status = CallStatus.RINGING_OUTGOING,
            participants = listOf(
                CallParticipant(id = currentUserId, name = currentUserName)
            )
        )

        _callSession.value = newSession
        startOutgoingRingTone()
        socketService.emitCallInitiated(callId, targetId, isGroup, title)
    }

    fun acceptCall() {
        stopRingtone()
        val current = _callSession.value ?: return
        val currentUserId = sessionManager.currentUser?.id ?: ""
        val currentUserName = sessionManager.currentUser?.name ?: sessionManager.currentUser?.username ?: "Me"

        val updatedParticipants = current.participants.toMutableList()
        if (updatedParticipants.none { it.id == currentUserId }) {
            updatedParticipants.add(CallParticipant(id = currentUserId, name = currentUserName))
        }

        _callSession.value = current.copy(
            status = CallStatus.CONNECTED,
            participants = updatedParticipants
        )

        socketService.emitCallAccepted(current.callId, current.targetId, current.callerId)
        startAudioHardware()
        startTimer()
    }

    fun rejectCall() {
        stopRingtone()
        val current = _callSession.value ?: return
        socketService.emitCallRejected(current.callId, current.targetId, current.callerId)
        endCall()
    }

    fun endCall() {
        stopRingtone()
        val current = _callSession.value
        if (current != null) {
            socketService.emitCallEnded(current.callId, current.targetId, current.callerId)
        }
        stopAudioHardware()
        timerJob?.cancel()
        _callSession.value = current?.copy(status = CallStatus.ENDED)
        scope.launch {
            delay(1000)
            _callSession.value = null
        }
    }

    fun toggleMute() {
        val current = _callSession.value ?: return
        val nextState = !current.isMuted
        _callSession.value = current.copy(isMuted = nextState)
    }

    fun toggleSpeaker() {
        val current = _callSession.value ?: return
        val nextState = !current.isSpeakerOn
        _callSession.value = current.copy(isSpeakerOn = nextState)
        try {
            audioManager.isSpeakerphoneOn = nextState
        } catch (e: Exception) {
            Log.e(TAG, "Error setting speakerphone", e)
        }
    }

    @Suppress("MissingPermission")
    private fun startAudioHardware() {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = _callSession.value?.isSpeakerOn ?: false

            val minRecBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, audioFormat)
            val minTrackBufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfigOut, audioFormat)

            audioTrack = AudioTrack.Builder()
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(audioFormat)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfigOut)
                        .build()
                )
                .setBufferSizeInBytes(minTrackBufferSize * 2)
                .build().apply {
                    play()
                }

            val bufferSize = minRecBufferSize.coerceAtLeast(640)
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                channelConfigIn,
                audioFormat,
                bufferSize
            )
            audioRecord = record

            if (AcousticEchoCanceler.isAvailable()) {
                try {
                    AcousticEchoCanceler.create(record.audioSessionId)?.enabled = true
                } catch (e: Exception) {
                    Log.e(TAG, "Error enabling AcousticEchoCanceler", e)
                }
            }
            if (AutomaticGainControl.isAvailable()) {
                try {
                    AutomaticGainControl.create(record.audioSessionId)?.enabled = true
                } catch (e: Exception) {
                    Log.e(TAG, "Error enabling AutomaticGainControl", e)
                }
            }

            record.startRecording()

            recordJob?.cancel()
            recordJob = scope.launch(Dispatchers.IO) {
                val buffer = ByteArray(640)
                while (isActive && _callSession.value?.status == CallStatus.CONNECTED) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                    if (read > 0) {
                        val session = _callSession.value
                        if (session != null && !session.isMuted) {
                            val chunkToSend = buffer.copyOf(read)
                            socketService.emitAudioChunk(session.callId, session.targetId, session.callerId, chunkToSend)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start audio hardware", e)
        }
    }

    private fun stopAudioHardware() {
        recordJob?.cancel()
        recordJob = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null

        try {
            audioManager.mode = AudioManager.MODE_NORMAL
            audioManager.isSpeakerphoneOn = false
        } catch (_: Exception) {}
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _callSession.value?.status == CallStatus.CONNECTED) {
                delay(1000)
                _callSession.value?.let { current ->
                    _callSession.value = current.copy(durationSeconds = current.durationSeconds + 1)
                }
            }
        }
    }
}
