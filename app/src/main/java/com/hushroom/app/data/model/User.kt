package com.hushroom.app.data.model

data class User(
    val id: String,
    val name: String,
    val handle: String,
    val avatarUrl: String,
    val isOnline: Boolean,
    val bio: String,
    val sparksCount: Int,
    val ephemeralAura: String
)
