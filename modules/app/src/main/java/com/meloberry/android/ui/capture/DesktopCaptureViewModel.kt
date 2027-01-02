package com.meloberry.android.ui.capture

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.meloberry.android.domain.model.CaptureQrData
import com.meloberry.android.domain.model.DesktopCaptureOutcome
import com.meloberry.android.domain.model.DesktopCaptureSnapshot
import com.meloberry.android.domain.repository.DesktopCaptureRepository
import com.meloberry.android.ui.common.UserMessage
import com.meloberry.android.ui.navigation.DesktopCaptureDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

@HiltViewModel
class DesktopCaptureViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: DesktopCaptureRepository
) : ViewModel() {

    private val route = savedStateHandle.toRoute<DesktopCaptureDestination>()
    private val qrData = CaptureQrData(
        host = route.host,
        tlsPort = route.tlsPort,
        ticketId = route.ticketId,
        certFingerprintSha256 = route.certFingerprintSha256
    )

    private val messageIdGen = AtomicLong(1L)
    private val _uiState = MutableStateFlow(DesktopCaptureUiState())
    val uiState: StateFlow<DesktopCaptureUiState> = _uiState.asStateFlow()

    init {
        refreshState()
    }

    fun refreshState() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            when (val outcome = repository.fetchState(qrData)) {
                is DesktopCaptureOutcome.Success -> applySnapshot(outcome.data)
                DesktopCaptureOutcome.Expired -> _uiState.update {
                    it.copy(isLoading = false, isBusy = false, showExpiredDialog = true)
                }
                is DesktopCaptureOutcome.TooLarge -> pushError(outcome.message)
                is DesktopCaptureOutcome.Failure -> pushError(outcome.message)
            }
        }
    }

    fun requestCameraCapture() {
        if (_uiState.value.isBusy || _uiState.value.isFull) return
        viewModelScope.launch {
            repository.createTempCameraTarget(qrData.ticketId)
                .onSuccess { target ->
                    _uiState.update { it.copy(pendingCameraUriString = target.contentUriString) }
                }
                .onFailure { err ->
                    pushError(err.message ?: "Could not open camera.")
                }
        }
    }

    fun onCameraCaptureLaunched() {
        _uiState.update { it.copy(pendingCameraUriString = null) }
    }

    fun onPhotoPicked(sourceUriString: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.compressPhotoUri(sourceUriString)
                .onSuccess { bytes ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingPreview = PendingCapturePreview(bytes)
                        )
                    }
                }
                .onFailure { err ->
                    pushError(err.message ?: "Could not read selected image.")
                }
        }
    }

    fun clearPendingPreview() {
        _uiState.update { it.copy(pendingPreview = null) }
    }

    fun sendPendingPhoto() {
        val current = _uiState.value
        val pending = current.pendingPreview ?: return
        if (current.isBusy) return
        if (current.isOverSizeLimit) {
            pushError("Total photo size exceeds 30 MB limit.")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            when (val outcome = repository.uploadPhoto(qrData, pending.jpegBytes)) {
                is DesktopCaptureOutcome.Success -> {
                    _uiState.update { it.copy(pendingPreview = null) }
                    applySnapshot(outcome.data)
                    pushMessage("Sent!")
                }
                DesktopCaptureOutcome.Expired -> _uiState.update {
                    it.copy(isBusy = false, showExpiredDialog = true)
                }
                is DesktopCaptureOutcome.TooLarge -> pushError(outcome.message)
                is DesktopCaptureOutcome.Failure -> pushError(outcome.message)
            }
        }
    }

    fun deletePhoto(attachmentId: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            when (val outcome = repository.deletePhoto(qrData, attachmentId)) {
                is DesktopCaptureOutcome.Success -> applySnapshot(outcome.data)
                DesktopCaptureOutcome.Expired -> _uiState.update {
                    it.copy(isBusy = false, showExpiredDialog = true)
                }
                is DesktopCaptureOutcome.TooLarge -> pushError(outcome.message)
                is DesktopCaptureOutcome.Failure -> pushError(outcome.message)
            }
        }
    }

    fun finishCapture() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.finishSession(qrData)
            _uiState.update { it.copy(isBusy = false, pendingPreview = null, isCompleted = true) }
        }
    }

    fun dismissExpiredDialog() {
        _uiState.update { it.copy(showExpiredDialog = false) }
    }

    fun onMessageShown(messageId: Long) {
        _uiState.update { state ->
            state.copy(messages = state.messages.filterNot { it.id == messageId })
        }
    }

    private fun applySnapshot(snapshot: DesktopCaptureSnapshot) {
        _uiState.update {
            it.copy(
                isLoading = false,
                isBusy = false,
                maxPhotos = snapshot.maxPhotos,
                totalSizeBytes = snapshot.totalSizeBytes,
                maxTotalSizeBytes = snapshot.maxTotalSizeBytes,
                photos = snapshot.photos,
                showExpiredDialog = it.showExpiredDialog || snapshot.isExpired
            )
        }
    }

    private fun pushError(message: String) {
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                isBusy = false,
                messages = state.messages + UserMessage(messageIdGen.getAndIncrement(), message, isError = true)
            )
        }
    }

    private fun pushMessage(message: String) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages + UserMessage(messageIdGen.getAndIncrement(), message, isError = false)
            )
        }
    }
}
