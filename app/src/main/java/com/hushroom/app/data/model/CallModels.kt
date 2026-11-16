package com.hushroom.app.data.model

enum class CallStatus {
    IDLE,
    RINGING_OUTGOING,
    RINGING_INCOMING,
    CONNECTED,
    ENDED
}

data class CallParticipant(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val isSpeaking: Boolean = false,
    val isMuted: Boolean = false
)

data class CallSession(
    val callId: String,
    val targetId: String, // UserId (1-on-1) or MomentId/GroupId (Group)
    val title: String,
    val isGroup: Boolean,
    val callerId: String,
    val callerName: String,
    val status: CallStatus,
    val participants: List<CallParticipant> = emptyList(),
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val durationSeconds: Int = 0
)
