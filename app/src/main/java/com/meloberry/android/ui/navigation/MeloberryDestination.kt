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
