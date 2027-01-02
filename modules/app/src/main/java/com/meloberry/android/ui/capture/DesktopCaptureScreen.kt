package com.meloberry.android.ui.capture

import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.meloberry.android.domain.model.DesktopCapturePhoto
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyPill
import com.meloberry.android.ui.components.MbyPillTone
import com.meloberry.android.ui.components.MbySurfaceCard
import com.meloberry.android.ui.theme.LocalMeloberryColors
import java.util.Locale

@Composable
fun DesktopCaptureRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DesktopCaptureViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var lastCameraUriString by remember { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uriStr = lastCameraUriString
        lastCameraUriString = null
        if (success && uriStr != null) {
            viewModel.onPhotoPicked(uriStr)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onPhotoPicked(uri.toString())
        }
    }

    LaunchedEffect(uiState.pendingCameraUriString) {
        val target = uiState.pendingCameraUriString ?: return@LaunchedEffect
        lastCameraUriString = target
        viewModel.onCameraCaptureLaunched()
        takePictureLauncher.launch(Uri.parse(target))
    }

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) {
            onBack()
        }
    }

    DesktopCaptureScreen(
        uiState = uiState,
        onBack = onBack,
        onTakePhoto = viewModel::requestCameraCapture,
        onPickGallery = {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onSendPending = viewModel::sendPendingPhoto,
        onRetake = {
            viewModel.clearPendingPreview()
            viewModel.requestCameraCapture()
        },
        onDeletePhoto = viewModel::deletePhoto,
        onDone = viewModel::finishCapture,
        onDismissExpired = viewModel::dismissExpiredDialog,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier
    )
}

@Composable
fun DesktopCaptureScreen(
    uiState: DesktopCaptureUiState,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGallery: () -> Unit,
    onSendPending: () -> Unit,
    onRetake: () -> Unit,
    onDeletePhoto: (String) -> Unit,
    onDone: () -> Unit,
    onDismissExpired: () -> Unit,
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    val nextMsg = uiState.messages.firstOrNull()
    LaunchedEffect(nextMsg?.id) {
        if (nextMsg != null) {
            snackbarHostState.showSnackbar(nextMsg.text)
            onMessageShown(nextMsg.id)
        }
    }

    val totalMb = uiState.projectedTotalBytes / (1024.0 * 1024.0)
    val maxMb = (uiState.maxTotalSizeBytes / (1024L * 1024L)).toInt()
    val sizeText = String.format(Locale.US, "%.1f / %d MB", totalMb, maxMb)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = tokens.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 460.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Clean header: Back + Meloberry title + count pill + subtle total-size label
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.text
                            )
                        }
                        Text(
                            text = "Meloberry",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.text
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        MbyPill(
                            text = "${uiState.photos.size}/${uiState.maxPhotos} uploaded",
                            tone = MbyPillTone.Accent
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isOverSizeLimit) tokens.bad else tokens.muted,
                            fontWeight = if (uiState.isOverSizeLimit) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }

                // Main content area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        uiState.isLoading -> {
                            CircularProgressIndicator(color = tokens.accent)
                        }
                        uiState.pendingPreview != null -> {
                            MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = uiState.pendingPreview.jpegBytes,
                                        contentDescription = "Captured preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(280.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tokens.surface)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        MbyButton(
                                            onClick = onRetake,
                                            variant = MbyButtonVariant.Secondary,
                                            enabled = !uiState.isBusy,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Retake")
                                        }
                                        MbyButton(
                                            onClick = onSendPending,
                                            variant = MbyButtonVariant.Primary,
                                            enabled = !uiState.isBusy && !uiState.isOverSizeLimit,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (uiState.isBusy) "Sending..." else "Send")
                                        }
                                    }
                                }
                            }
                        }
                        uiState.photos.isEmpty() -> {
                            MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Take a photo of your handwritten answer or choose one from your gallery. It will appear live on your Desktop.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.muted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 28.dp)
                                )
                            }
                        }
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(uiState.photos, key = { it.attachmentId }) { photo ->
                                    CapturePhotoThumbTile(
                                        photo = photo,
                                        enabled = !uiState.isBusy,
                                        onDelete = { onDeletePhoto(photo.attachmentId) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Centered bottom action bar: Take Photo on top, Gallery + Done below
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MbyButton(
                        onClick = onTakePhoto,
                        variant = MbyButtonVariant.Primary,
                        enabled = !uiState.isBusy && !uiState.isFull,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Take Photo")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MbyButton(
                            onClick = onPickGallery,
                            variant = MbyButtonVariant.Secondary,
                            enabled = !uiState.isBusy && !uiState.isFull,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Gallery")
                        }
                        MbyButton(
                            onClick = onDone,
                            variant = MbyButtonVariant.Secondary,
                            enabled = !uiState.isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Done")
                        }
                    }
                }
            }
        }
    }

    if (uiState.showExpiredDialog) {
        AlertDialog(
            onDismissRequest = onDismissExpired,
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(tokens.bad.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = null,
                        tint = tokens.bad,
                        modifier = Modifier.size(24.dp)
                    )
                }
            },
            text = {
                Text(
                    text = "QR code has expired...\nPlease rerun the QR code.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                MbyButton(
                    onClick = onDismissExpired,
                    variant = MbyButtonVariant.Primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun CapturePhotoThumbTile(
    photo: DesktopCapturePhoto,
    enabled: Boolean,
    onDelete: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val imageBytes = remember(photo.dataUri) { decodeDataUriBytes(photo.dataUri) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.surface)
            .border(1.dp, tokens.border, RoundedCornerShape(12.dp))
    ) {
        if (imageBytes != null) {
            AsyncImage(
                model = imageBytes,
                contentDescription = "Uploaded answer photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Surface(
            onClick = onDelete,
            enabled = enabled,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(30.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Remove photo",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun decodeDataUriBytes(dataUri: String): ByteArray? {
    val comma = dataUri.indexOf(',')
    val b64 = if (comma >= 0) dataUri.substring(comma + 1) else dataUri
    return runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
}
