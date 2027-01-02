package com.meloberry.android.ui.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowWidthSizeClass
import com.meloberry.android.R
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.ui.components.MbyAppearanceSheet
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyIconActionButton
import com.meloberry.android.ui.components.MbyStudyCard
import com.meloberry.android.ui.components.MbyTopBar
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.specs.tier1.AssertionReasonQuestionView
import com.meloberry.android.ui.specs.tier1.CalloutBlockView
import com.meloberry.android.ui.specs.tier1.FillBlankQuestionView
import com.meloberry.android.ui.specs.tier1.FlashcardQuestionView
import com.meloberry.android.ui.specs.tier1.FreeRecallQuestionView
import com.meloberry.android.ui.specs.tier1.ImageBlockView
import com.meloberry.android.ui.specs.tier1.LinkBlockView
import com.meloberry.android.ui.specs.tier1.McqQuestionView
import com.meloberry.android.ui.specs.tier1.NumericQuestionView
import com.meloberry.android.ui.specs.tier1.RevealBlockView
import com.meloberry.android.ui.specs.tier1.SpotErrorQuestionView
import com.meloberry.android.ui.specs.tier1.TableBlockView
import com.meloberry.android.ui.specs.tier1.TextBlockView
import com.meloberry.android.ui.specs.tier2.CaseStudyView
import com.meloberry.android.ui.specs.tier2.ClassifyQuestionView
import com.meloberry.android.ui.specs.tier2.DiagramExploreBlockView
import com.meloberry.android.ui.specs.tier2.DiffQuestionView
import com.meloberry.android.ui.specs.tier2.MatchQuestionView
import com.meloberry.android.ui.specs.tier2.MechanismQuestionView
import com.meloberry.android.ui.specs.tier2.RelabelQuestionView
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion
import com.meloberry.android.ui.theme.MeloberryShapeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun StudyPlayerRoute(
    themeMode: ThemeMode,
    readerScale: ReaderScale,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectReaderScale: (ReaderScale) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StudyPlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var elapsedActiveMs by remember { mutableLongStateOf(0L) }
    var pendingGalleryQuestionId by remember { mutableStateOf<String?>(null) }
    var pendingCameraPermissionQuestionId by remember { mutableStateOf<String?>(null) }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val qId = pendingGalleryQuestionId
        pendingGalleryQuestionId = null
        if (qId != null && uri != null) {
            viewModel.onGalleryPhotoPicked(qId, uri.toString())
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        viewModel.onCameraCaptureCompleted(success)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        val qId = pendingCameraPermissionQuestionId
        pendingCameraPermissionQuestionId = null
        if (granted && qId != null) {
            viewModel.requestCameraCaptureForQuestion(qId)
        }
    }

    LaunchedEffect(uiState.pendingCameraCapture) {
        val pending = uiState.pendingCameraCapture
        if (pending != null) {
            takePictureLauncher.launch(Uri.parse(pending.contentUriString))
        }
    }

    val handleRequestCameraPhoto: (String) -> Unit = { questionId ->
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            viewModel.requestCameraCaptureForQuestion(questionId)
        } else {
            pendingCameraPermissionQuestionId = questionId
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val handleRequestGalleryPhoto: (String) -> Unit = { questionId ->
        pendingGalleryQuestionId = questionId
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    LaunchedEffect(uiState.isLoading, uiState.completedReport) {
        if (!uiState.isLoading && uiState.completedReport == null && uiState.slides.isNotEmpty()) {
            while (true) {
                elapsedActiveMs = viewModel.getActiveElapsedMs()
                delay(1_000L)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppPaused()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.pendingShareFilePath) {
        val filePath = uiState.pendingShareFilePath
        if (filePath != null) {
            runCatching {
                val file = File(filePath)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TITLE, file.name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share Session Analysis"))
            }
            viewModel.onShareHandled()
        }
    }

    StudyPlayerScreen(
        uiState = uiState,
        themeMode = themeMode,
        readerScale = readerScale,
        elapsedActiveMs = elapsedActiveMs,
        onSelectTheme = onSelectTheme,
        onSelectReaderScale = onSelectReaderScale,
        onBack = onBack,
        onSlideChanged = viewModel::onSlideChanged,
        onUserInteraction = viewModel::onUserInteraction,
        onRevealNextStage = viewModel::revealNextStage,
        onRevealAllStages = viewModel::revealAllStages,
        onRecordOutcome = viewModel::recordSlideOutcome,
        onFreeRecallDraftChanged = viewModel::updateFreeRecallDraft,
        onRequestCameraPhoto = handleRequestCameraPhoto,
        onRequestGalleryPhoto = handleRequestGalleryPhoto,
        onRemoveAnswerPhoto = viewModel::removeAnswerPhoto,
        onCompleteSession = viewModel::completeSession,
        onDismissSummary = viewModel::dismissSummary,
        onDismissResumeBanner = viewModel::dismissResumeBanner,
        onRequestShareAnalysis = viewModel::requestShareAnalysis,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyPlayerScreen(
    uiState: StudyPlayerUiState,
    themeMode: ThemeMode,
    readerScale: ReaderScale,
    elapsedActiveMs: Long,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectReaderScale: (ReaderScale) -> Unit,
    onBack: () -> Unit,
    onSlideChanged: (Int) -> Unit,
    onUserInteraction: () -> Unit,
    onRevealNextStage: (Int, List<Int>) -> Unit,
    onRevealAllStages: (Int, List<Int>) -> Unit,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    onFreeRecallDraftChanged: (String, FreeRecallDraft) -> Unit = { _, _ -> },
    onRequestCameraPhoto: (String) -> Unit = {},
    onRequestGalleryPhoto: (String) -> Unit = {},
    onRemoveAnswerPhoto: (String, String) -> Unit = { _, _ -> },
    onCompleteSession: () -> Unit,
    onDismissSummary: () -> Unit,
    onDismissResumeBanner: () -> Unit,
    onRequestShareAnalysis: () -> Unit,
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showNavigator by remember { mutableStateOf(false) }
    var navigatorInitialTab by remember { mutableStateOf(SlideNavigatorTab.Outline) }
    var showReaderSettings by remember { mutableStateOf(false) }
    var wideReading by rememberSaveable { mutableStateOf(false) }

    val currentMessage = uiState.userMessages.firstOrNull()
    LaunchedEffect(currentMessage?.id) {
        if (currentMessage != null) {
            snackbarHostState.showSnackbar(currentMessage.text)
            onMessageShown(currentMessage.id)
        }
    }

    if (uiState.isLoading) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(tokens.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = tokens.accent)
        }
        return
    }

    if (uiState.error != null || uiState.slides.isEmpty()) {
        Scaffold(
            modifier = modifier,
            containerColor = tokens.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                MbyTopBar(
                    title = uiState.sessionTitle.ifBlank { "Study Session" },
                    navigationIcon = {
                        MbyIconActionButton(
                            painter = painterResource(R.drawable.ic_mby_back),
                            contentDescription = "Back",
                            onClick = onBack
                        )
                    }
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = uiState.error ?: "This session has no slides yet.",
                    color = if (uiState.error != null) tokens.bad else tokens.muted,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        return
    }

    val slides = uiState.slides
    val pagerState = rememberPagerState(
        initialPage = uiState.initialSlideIndex.coerceIn(0, slides.lastIndex),
        pageCount = { slides.size }
    )

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            onSlideChanged(page)
        }
    }

    val report = uiState.completedReport
    if (report != null) {
        Scaffold(
            modifier = modifier,
            containerColor = tokens.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                MbyTopBar(
                    title = uiState.sessionTitle,
                    subtitle = "Completed",
                    navigationIcon = {
                        MbyIconActionButton(
                            painter = painterResource(R.drawable.ic_mby_back),
                            contentDescription = "Back to Library",
                            onClick = onBack
                        )
                    }
                )
            }
        ) { innerPadding ->
            CompletionSummaryView(
                report = report,
                slides = slides,
                slideStatuses = uiState.slideStatuses,
                onShareAnalysis = onRequestShareAnalysis,
                onDone = onBack,
                onKeepReviewing = onDismissSummary,
                onJumpToSlide = { target ->
                    onDismissSummary()
                    if (target in slides.indices) {
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
        return
    }

    val widthClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val isMediumOrWider = widthClass != WindowWidthSizeClass.COMPACT
    val isWideTablet = widthClass == WindowWidthSizeClass.EXPANDED
    val progressFraction = (pagerState.currentPage + 1).toFloat() / slides.size.toFloat()
    val currentSlide = slides[pagerState.currentPage.coerceIn(0, slides.lastIndex)]
    val readingMaxWidth = if (isWideTablet && wideReading) 1040.dp else 760.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onUserInteraction()
                    }
                }
            }
    ) {
        Scaffold(
            containerColor = tokens.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                MbyTopBar(
                    title = uiState.sessionTitle,
                    bottomProgressFraction = progressFraction,
                    navigationIcon = {
                        MbyIconActionButton(
                            painter = painterResource(R.drawable.ic_mby_back),
                            contentDescription = "Back to Library",
                            onClick = onBack
                        )
                    },
                    titleContent = {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    navigatorInitialTab = SlideNavigatorTab.Outline
                                    showNavigator = !showNavigator
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = uiState.sessionTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = currentSlide.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Switch slide",
                                    tint = tokens.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        // Compact tabular study timer badge (.mby-idle-cue)
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = tokens.background,
                            border = BorderStroke(1.dp, tokens.border)
                        ) {
                            Text(
                                text = formatCompactTimer(elapsedActiveMs),
                                style = textStyles.tabularBadge,
                                color = tokens.muted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }

                        MbyIconActionButton(
                            painter = painterResource(R.drawable.ic_mby_sliders),
                            contentDescription = "Reader & Theme Settings",
                            onClick = { showReaderSettings = true },
                            active = showReaderSettings
                        )

                        if (isWideTablet) {
                            MbyIconActionButton(
                                painter = painterResource(R.drawable.ic_mby_outline),
                                contentDescription = "Toggle Slide Outline",
                                onClick = {
                                    navigatorInitialTab = SlideNavigatorTab.Outline
                                    showNavigator = !showNavigator
                                },
                                active = showNavigator
                            )
                        }
                    }
                )
            },
            bottomBar = {
                PlayerBottomDock(
                    currentIndex = pagerState.currentPage,
                    totalSlides = slides.size,
                    slideStatuses = uiState.slideStatuses,
                    showInlineStrip = isMediumOrWider,
                    onPrevious = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                        }
                    },
                    onNext = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(slides.lastIndex))
                        }
                    },
                    onFinish = onCompleteSession,
                    onSelectSlide = { idx ->
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    },
                    onOpenSlideGrid = {
                        navigatorInitialTab = SlideNavigatorTab.Grid
                        showNavigator = true
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWideTablet && showNavigator) {
                        SlideOutlineAndGridContent(
                            slides = slides,
                            currentIndex = pagerState.currentPage,
                            slideStatuses = uiState.slideStatuses,
                            onSelectSlide = { idx ->
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            },
                            initialTab = navigatorInitialTab,
                            modifier = Modifier
                                .width(280.dp)
                                .fillMaxHeight()
                                .background(tokens.surface)
                        )
                        VerticalDivider(thickness = 1.dp, color = tokens.border)
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) { pageIndex ->
                        val slide = slides[pageIndex]
                        val revealedStep = uiState.revealedStageBySlide[pageIndex] ?: 0
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            SlidePageBody(
                                slide = slide,
                                allSlides = slides,
                                resolvedAssetPaths = uiState.resolvedAssetPaths,
                                revealedStageStep = revealedStep,
                                onRevealNext = { stages -> onRevealNextStage(pageIndex, stages) },
                                onRevealAll = { stages -> onRevealAllStages(pageIndex, stages) },
                                onRecordOutcome = onRecordOutcome,
                                freeRecallDrafts = uiState.freeRecallDrafts,
                                onFreeRecallDraftChanged = onFreeRecallDraftChanged,
                                onRequestCameraPhoto = onRequestCameraPhoto,
                                onRequestGalleryPhoto = onRequestGalleryPhoto,
                                onRemoveAnswerPhoto = onRemoveAnswerPhoto,
                                onJumpToSlide = { target ->
                                    if (target in slides.indices) {
                                        scope.launch { pagerState.animateScrollToPage(target) }
                                    }
                                },
                                modifier = Modifier.widthIn(max = readingMaxWidth)
                            )
                        }
                    }
                }

                // Floating resume toast pill (.mby-resume-banner)
                AnimatedVisibility(
                    visible = uiState.showResumeBanner,
                    enter = fadeIn(MeloberryMotion.standardTween()) + slideInVertically { it / 2 },
                    exit = fadeOut(MeloberryMotion.fastTween()) + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp, start = 16.dp, end = 16.dp)
                ) {
                    Surface(
                        shape = MeloberryShapeTokens.Pill,
                        color = tokens.surface,
                        border = BorderStroke(1.dp, tokens.accentBorder),
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Resumed at Slide ${uiState.initialSlideIndex + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.text
                            )
                            Text(
                                text = "Start over",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        onDismissResumeBanner()
                                        scope.launch { pagerState.animateScrollToPage(0) }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss resume notice",
                                tint = tokens.muted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(onClick = onDismissResumeBanner)
                            )
                        }
                    }
                }
            }
        }

        if (!isWideTablet && showNavigator) {
            ModalBottomSheet(
                onDismissRequest = { showNavigator = false },
                containerColor = tokens.surface,
                shape = MeloberryShapeTokens.Sheet
            ) {
                SlideOutlineAndGridContent(
                    slides = slides,
                    currentIndex = pagerState.currentPage,
                    slideStatuses = uiState.slideStatuses,
                    onSelectSlide = { idx ->
                        showNavigator = false
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    },
                    initialTab = navigatorInitialTab,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                )
            }
        }

        if (showReaderSettings) {
            MbyAppearanceSheet(
                themeMode = themeMode,
                readerScale = readerScale,
                onSelectTheme = onSelectTheme,
                onSelectReaderScale = onSelectReaderScale,
                onDismiss = { showReaderSettings = false },
                showWideToggle = isWideTablet,
                wideReading = wideReading,
                onToggleWideReading = { wideReading = it }
            )
        }
    }
}

@Composable
private fun SlidePageBody(
    slide: PlayableSlide,
    allSlides: List<PlayableSlide>,
    resolvedAssetPaths: Map<String, String>,
    revealedStageStep: Int,
    onRevealNext: (List<Int>) -> Unit,
    onRevealAll: (List<Int>) -> Unit,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    freeRecallDrafts: Map<String, FreeRecallDraft>,
    onFreeRecallDraftChanged: (String, FreeRecallDraft) -> Unit,
    onRequestCameraPhoto: (String) -> Unit,
    onRequestGalleryPhoto: (String) -> Unit,
    onRemoveAnswerPhoto: (String, String) -> Unit,
    onJumpToSlide: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (slide) {
            is PlayableSlide.ArticleSlide -> {
                MbyStudyCard(typeLabel = "Article") {
                    Text(
                        text = slide.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.text
                    )
                    val maxStageValue = slide.stageIndices.getOrNull(
                        revealedStageStep.coerceIn(0, (slide.stageIndices.size - 1).coerceAtLeast(0))
                    ) ?: Int.MAX_VALUE
                    val visibleBlocks = slide.blocks.filter { it.stageIndex <= maxStageValue }
                    visibleBlocks.forEach { block ->
                        ArticleBlockDispatcher(
                            block = block,
                            resolvedAssetPaths = resolvedAssetPaths,
                            allSlides = allSlides,
                            onJumpToSlide = onJumpToSlide
                        )
                    }
                    if (slide.links.isNotEmpty() && revealedStageStep >= slide.stageIndices.lastIndex.coerceAtLeast(0)) {
                        LinkBlockView(cards = slide.links, allSlides = allSlides, onJumpToSlide = onJumpToSlide)
                    }
                    if (slide.stageIndices.size > 1 && revealedStageStep < slide.stageIndices.lastIndex) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MbyButton(
                                onClick = { onRevealNext(slide.stageIndices) },
                                variant = MbyButtonVariant.Primary
                            ) {
                                Text(
                                    "Reveal Next (${revealedStageStep + 1}/${slide.stageIndices.size})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            MbyButton(
                                onClick = { onRevealAll(slide.stageIndices) },
                                variant = MbyButtonVariant.Secondary
                            ) {
                                Text("Show All", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            is PlayableSlide.QuestionSlide -> {
                QuestionSlideDispatcher(
                    slide = slide,
                    question = slide.question,
                    resolvedAssetPaths = resolvedAssetPaths,
                    onRecordOutcome = onRecordOutcome,
                    freeRecallDrafts = freeRecallDrafts,
                    onFreeRecallDraftChanged = onFreeRecallDraftChanged,
                    onRequestCameraPhoto = onRequestCameraPhoto,
                    onRequestGalleryPhoto = onRequestGalleryPhoto,
                    onRemoveAnswerPhoto = onRemoveAnswerPhoto
                )
            }
            is PlayableSlide.CaseStudySlide -> {
                CaseStudyView(
                    slide = slide,
                    allSlides = allSlides,
                    resolvedAssetPaths = resolvedAssetPaths,
                    onJumpToSlide = onJumpToSlide,
                    onRecordOutcome = onRecordOutcome,
                    freeRecallDrafts = freeRecallDrafts,
                    onFreeRecallDraftChanged = onFreeRecallDraftChanged,
                    onRequestCameraPhoto = onRequestCameraPhoto,
                    onRequestGalleryPhoto = onRequestGalleryPhoto,
                    onRemoveAnswerPhoto = onRemoveAnswerPhoto
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun normalizeSpecKind(raw: String): String =
    raw.trim().replace("-", "").replace("_", "").lowercase()

@Composable
fun ArticleBlockDispatcher(
    block: ArticleBlockPackageDto,
    resolvedAssetPaths: Map<String, String>,
    allSlides: List<PlayableSlide>,
    onJumpToSlide: (Int) -> Unit
) {
    when (normalizeSpecKind(block.kind)) {
        "text", "markdown" -> TextBlockView(block = block)
        "image", "figure" -> ImageBlockView(block = block, resolvedAssetPaths = resolvedAssetPaths)
        "callout" -> CalloutBlockView(block = block)
        "table" -> TableBlockView(block = block)
        "reveal" -> RevealBlockView(block = block)
        "diagramexplore", "diagram" -> DiagramExploreBlockView(block = block, resolvedAssetPaths = resolvedAssetPaths)
        "link" -> {
            val single = listOf(
                ArticleLinkCardDto(
                    id = block.refKey ?: block.id,
                    title = block.title.orEmpty(),
                    text = block.textContent.orEmpty(),
                    imagePath = block.imagePath
                )
            )
            LinkBlockView(cards = single, allSlides = allSlides, onJumpToSlide = onJumpToSlide)
        }
        else -> {
            val tokens = LocalMeloberryColors.current
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = tokens.background,
                border = BorderStroke(1.dp, tokens.border),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!block.title.isNullOrBlank()) {
                        Text(block.title, style = MaterialTheme.typography.titleMedium, color = tokens.text)
                    }
                    if (!block.textContent.isNullOrBlank()) {
                        MeloberryMarkdownText(markdown = block.textContent)
                    } else {
                        Text(
                            "[${block.kind}] renderer unavailable.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.muted
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QuestionSlideDispatcher(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    freeRecallDrafts: Map<String, FreeRecallDraft> = emptyMap(),
    onFreeRecallDraftChanged: (String, FreeRecallDraft) -> Unit = { _, _ -> },
    onRequestCameraPhoto: (String) -> Unit = {},
    onRequestGalleryPhoto: (String) -> Unit = {},
    onRemoveAnswerPhoto: (String, String) -> Unit = { _, _ -> }
) {
    when (normalizeSpecKind(question.questionType)) {
        "mcq", "multiplechoice" -> McqQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "flashcard" -> FlashcardQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "freerecall" -> FreeRecallQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            draft = freeRecallDrafts[question.id] ?: FreeRecallDraft(),
            onDraftChanged = { draft -> onFreeRecallDraftChanged(question.id, draft) },
            onRequestCameraPhoto = { onRequestCameraPhoto(question.id) },
            onRequestGalleryPhoto = { onRequestGalleryPhoto(question.id) },
            onRemovePhoto = { path -> onRemoveAnswerPhoto(question.id, path) },
            onRecordOutcome = onRecordOutcome
        )
        "fillblank", "fillintheblank" -> FillBlankQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "assertionreason" -> AssertionReasonQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "numeric" -> NumericQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "spoterror", "spottheerror" -> SpotErrorQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "relabel" -> RelabelQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "classify" -> ClassifyQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "match" -> MatchQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "mechanism" -> MechanismQuestionView(
            slide = slide,
            question = question,
            resolvedAssetPaths = resolvedAssetPaths,
            onRecordOutcome = onRecordOutcome
        )
        "diff", "differentiation" -> DiffQuestionView(
            slide = slide,
            question = question,
            onRecordOutcome = onRecordOutcome
        )
        else -> {
            val tokens = LocalMeloberryColors.current
            MbyStudyCard(typeLabel = question.questionType) {
                Text(
                    "Interactive ${question.questionType} renderer unavailable.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.muted
                )
            }
        }
    }
}
