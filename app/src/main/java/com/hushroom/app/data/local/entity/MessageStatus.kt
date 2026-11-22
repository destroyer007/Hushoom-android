package com.hushroom.app.data.local.entity

enum class MessageStatus {
    PENDING,
    SENDING,
    WAITING_FOR_NETWORK,
    RETRY_SCHEDULED,
    SENT,
    DELIVERED,
    READ,
    FAILED
}
