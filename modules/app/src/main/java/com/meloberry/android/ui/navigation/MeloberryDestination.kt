package com.meloberry.android.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object LibraryDestination

@Serializable
data object ReviewDestination

@Serializable
data object SyncDestination

@Serializable
data class StudyPlayerDestination(val sessionKey: String)

@Serializable
data class DesktopCaptureDestination(
    val host: String,
    val tlsPort: Int,
    val ticketId: String,
    val certFingerprintSha256: String
)
