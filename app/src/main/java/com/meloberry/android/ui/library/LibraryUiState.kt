package com.meloberry.android.ui.library

import com.meloberry.android.domain.model.LibraryFilter
import com.meloberry.android.domain.model.LibraryPackageCard
import com.meloberry.android.ui.common.UserMessage

data class LibraryUiState(
    val searchQuery: String = "",
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val items: List<LibraryPackageCard> = emptyList(),
    val isImporting: Boolean = false,
    val userMessages: List<UserMessage> = emptyList()
)
