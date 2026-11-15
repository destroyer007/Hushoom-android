package com.hushroom.app.data.model

data class Contact(
    val id: String,
    val name: String,
    val phone: String,
    val avatarUrl: String? = null,
    val isRegistered: Boolean = false,
    val userId: String? = null,
    val username: String? = null,
    val isOnline: Boolean = false
)

data class ContactSelectionState(
    val selectedContacts: Set<Contact> = emptySet(),
    val isMultiSelectMode: Boolean = false
)
