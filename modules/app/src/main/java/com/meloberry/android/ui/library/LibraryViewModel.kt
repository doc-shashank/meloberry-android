package com.meloberry.android.ui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.domain.model.LibraryFilter
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.repository.PackageRepository
import com.meloberry.android.domain.usecase.ObserveLibraryCardsUseCase
import com.meloberry.android.ui.common.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeLibraryCardsUseCase: ObserveLibraryCardsUseCase,
    private val packageRepository: PackageRepository
) : ViewModel() {

    companion object {
        private const val KEY_SEARCH_QUERY = "library_search_query"
        private const val KEY_ACTIVE_FILTER = "library_active_filter"
    }

    private val searchQuery: StateFlow<String> =
        savedStateHandle.getStateFlow(KEY_SEARCH_QUERY, "")

    private val activeFilter: StateFlow<LibraryFilter> =
        savedStateHandle.getStateFlow(KEY_ACTIVE_FILTER, LibraryFilter.ALL.name)
            .map { raw -> LibraryFilter.entries.firstOrNull { it.name == raw } ?: LibraryFilter.ALL }
            .stateIn(viewModelScope, SharingStarted.Eagerly, LibraryFilter.ALL)

    private val isImporting = MutableStateFlow(false)
    private val userMessages = MutableStateFlow<List<UserMessage>>(emptyList())

    val uiState: StateFlow<LibraryUiState> = combine(
        searchQuery,
        activeFilter,
        observeLibraryCardsUseCase(searchQuery, activeFilter),
        isImporting,
        userMessages
    ) { query, filter, cards, importing, messages ->
        LibraryUiState(
            searchQuery = query,
            activeFilter = filter,
            items = cards,
            isImporting = importing,
            userMessages = messages
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    fun setSearchQuery(query: String) {
        savedStateHandle[KEY_SEARCH_QUERY] = query
    }

    fun setFilter(filter: LibraryFilter) {
        savedStateHandle[KEY_ACTIVE_FILTER] = filter.name
    }

    fun onMessageShown(messageId: Long) {
        userMessages.update { list -> list.filterNot { it.id == messageId } }
    }

    fun importPackageUriString(uriString: String) {
        if (isImporting.value || uriString.isBlank()) return
        viewModelScope.launch {
            isImporting.value = true
            packageRepository.importFromUriString(uriString, PackageOrigin.LOCAL_IMPORT)
                .onSuccess { imported ->
                    val count = imported.sessions.size
                    val suffix = if (count == 1) "" else "s"
                    enqueueMessage(
                        UserMessage.info("Imported \"${imported.pkg.title}\" ($count session$suffix).")
                    )
                }
                .onFailure { err ->
                    enqueueMessage(UserMessage.error(err.message ?: "Could not import .mbypkg package."))
                }
            isImporting.value = false
        }
    }

    fun deletePackage(packageId: String) {
        viewModelScope.launch {
            packageRepository.deletePackage(packageId)
            enqueueMessage(UserMessage.info("Removed package from library."))
        }
    }

    private fun enqueueMessage(message: UserMessage) {
        userMessages.update { it + message }
    }
}
