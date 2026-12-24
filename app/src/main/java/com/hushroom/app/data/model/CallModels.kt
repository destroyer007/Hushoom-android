package com.hushroom.app.data.model

import com.google.gson.annotations.SerializedName

enum class CallStatus {
    IDLE,
    INITIATING,
    RINGING_OUTGOING,
    RINGING_INCOMING,
    CONNECTING,
    CONNECTED,
    ENDING,
    ENDED,
    FAILED
}

enum class ParticipantStatus {
    INVITED,
    DELIVERED,
    RINGING,
    ACCEPTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DECLINED,
    MISSED,
    LEFT,
    FAILED
}

enum class AudioRoute {
    EARPIECE,
    SPEAKER,
    BLUETOOTH
}

data class CallParticipant(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val status: ParticipantStatus = ParticipantStatus.INVITED,
    val isSpeaking: Boolean = false,
    val isMuted: Boolean = false,
    val audioLevel: Float = 0f
)

data class CallSession(
    val callId: String,
    val roomName: String = callId,
    val targetId: String, // UserId (1-on-1) or GroupId (Group)
    val title: String,
    val isGroup: Boolean,
    val callerId: String,
    val callerName: String,
    val status: CallStatus,
    val participants: List<CallParticipant> = emptyList(),
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isVideoCall: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val durationSeconds: Int = 0,
    val livekitUrl: String? = null,
    val token: String? = null
)

data class CallTokenRequest(
    @SerializedName("callId") val callId: String,
    @SerializedName("roomName") val roomName: String
)

data class CallTokenResponse(
    @SerializedName("token") val token: String,
    @SerializedName("livekitUrl") val livekitUrl: String,
    @SerializedName("roomName") val roomName: String
)

data class CallTokenApiResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("message") val message: String? = null,
    @SerializedName("data") val data: CallTokenResponse? = null,
    @SerializedName("token") val tokenDirect: String? = null,
    @SerializedName("livekitUrl") val livekitUrlDirect: String? = null
)
