package com.meloberry.android.ui.player

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowWidthSizeClass
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.specs.tier1.AssertionReasonQuestionView
import com.meloberry.android.ui.specs.tier1.CalloutBlockView
import com.meloberry.android.ui.specs.tier1.FillBlankQuestionView
import com.meloberry.android.ui.specs.tier1.FlashcardQuestionView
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
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun StudyPlayerRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StudyPlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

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
        onBack = onBack,
        onSlideChanged = viewModel::onSlideChanged,
        onUserInteraction = viewModel::onUserInteraction,
        onRevealNextStage = viewModel::revealNextStage,
        onRevealAllStages = viewModel::revealAllStages,
        onRecordOutcome = viewModel::recordSlideOutcome,
        onCompleteSession = viewModel::completeSession,
        onDismissSummary = viewModel::dismissSummary,
        onRequestShareAnalysis = viewModel::requestShareAnalysis,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyPlayerScreen(
    uiState: StudyPlayerUiState,
    onBack: () -> Unit,
    onSlideChanged: (Int) -> Unit,
    onUserInteraction: () -> Unit,
    onRevealNextStage: (Int, List<Int>) -> Unit,
    onRevealAllStages: (Int, List<Int>) -> Unit,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    onCompleteSession: () -> Unit,
    onDismissSummary: () -> Unit,
    onRequestShareAnalysis: () -> Unit,
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showOutline by remember { mutableStateOf(false) }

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

    if (uiState.error != null) {
        Scaffold(
            modifier = modifier,
            containerColor = tokens.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(uiState.sessionTitle) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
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
                Text(uiState.error, color = tokens.bad, style = MaterialTheme.typography.bodyLarge)
            }
        }
        return
    }

    val slides = uiState.slides
    if (slides.isEmpty()) {
        Scaffold(
            modifier = modifier,
            containerColor = tokens.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(uiState.sessionTitle) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("This session has no slides yet.", color = tokens.muted)
            }
        }
        return
    }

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
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            CompletionSummaryView(
                report = report,
                onShareAnalysis = onRequestShareAnalysis,
                onDone = onBack,
                onKeepReviewing = onDismissSummary,
                modifier = Modifier.padding(innerPadding)
            )
        }
        return
    }

    val progressFraction = (pagerState.currentPage + 1).toFloat() / slides.size.toFloat()
    val isWideTablet = currentWindowAdaptiveInfo()
        .windowSizeClass.windowWidthSizeClass == WindowWidthSizeClass.EXPANDED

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
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = tokens.surface,
                            titleContentColor = tokens.text
                        ),
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Library")
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    uiState.sessionTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Slide ${pagerState.currentPage + 1} of ${slides.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.muted
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = { showOutline = !showOutline }) {
                                Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Slide outline")
                            }
                        }
                    )
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = tokens.accent,
                        trackColor = tokens.border
                    )
                }
            },
            bottomBar = {
                Surface(color = tokens.surface, tonalElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                }
                            },
                            enabled = pagerState.currentPage > 0
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Prev")
                        }

                        if (pagerState.currentPage == slides.lastIndex) {
                            Button(onClick = onCompleteSession) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Finish")
                            }
                        } else {
                            Button(onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(slides.lastIndex))
                                }
                            }) {
                                Text("Next")
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideTablet && showOutline) {
                    SlideOutlineContent(
                        slides = slides,
                        currentIndex = pagerState.currentPage,
                        onSelectSlide = { idx ->
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        modifier = Modifier
                            .width(260.dp)
                            .fillMaxHeight()
                            .background(tokens.surface)
                    )
                    VerticalDivider(color = tokens.border)
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { pageIndex ->
                    val slide = slides[pageIndex]
                    val revealedStep = uiState.revealedStageBySlide[pageIndex] ?: 0
                    SlidePageBody(
                        slide = slide,
                        allSlides = slides,
                        resolvedAssetPaths = uiState.resolvedAssetPaths,
                        revealedStageStep = revealedStep,
                        onRevealNext = { stages -> onRevealNextStage(pageIndex, stages) },
                        onRevealAll = { stages -> onRevealAllStages(pageIndex, stages) },
                        onRecordOutcome = onRecordOutcome,
                        onJumpToSlide = { target ->
                            if (target in slides.indices) {
                                scope.launch { pagerState.animateScrollToPage(target) }
                            }
                        }
                    )
                }
            }
        }

        if (!isWideTablet && showOutline) {
            ModalBottomSheet(
                onDismissRequest = { showOutline = false },
                containerColor = tokens.surface
            ) {
                SlideOutlineContent(
                    slides = slides,
                    currentIndex = pagerState.currentPage,
                    onSelectSlide = { idx ->
                        showOutline = false
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                )
            }
        }
    }
}

@Composable
private fun SlideOutlineContent(
    slides: List<PlayableSlide>,
    currentIndex: Int,
    onSelectSlide: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    Column(modifier = modifier.padding(12.dp)) {
        Text(
            "Session Outline",
            style = MaterialTheme.typography.titleMedium,
            color = tokens.text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(slides, key = { it.slideIndex }) { slide ->
                val selected = slide.slideIndex == currentIndex
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSlide(slide.slideIndex) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) tokens.accentSoft else tokens.surface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${slide.slideIndex + 1}.",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) tokens.accent else tokens.muted,
                            modifier = Modifier.width(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                slide.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when (slide) {
                                is PlayableSlide.ArticleSlide -> "Article · ${slide.blocks.size} blocks"
                                is PlayableSlide.QuestionSlide -> slide.question.questionType
                                is PlayableSlide.CaseStudySlide -> "Case Study · ${slide.questions.size} q"
                            }
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.muted
                            )
                        }
                    }
                }
            }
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
    onJumpToSlide: (Int) -> Unit
) {
    val tokens = LocalMeloberryColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (slide) {
            is PlayableSlide.ArticleSlide -> {
                Text(slide.title, style = MaterialTheme.typography.headlineMedium, color = tokens.text)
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
                        Button(onClick = { onRevealNext(slide.stageIndices) }) {
                            Text("Reveal Next Step (${revealedStageStep + 1}/${slide.stageIndices.size})")
                        }
                        TextButton(onClick = { onRevealAll(slide.stageIndices) }) {
                            Text("Show All")
                        }
                    }
                }
            }
            is PlayableSlide.QuestionSlide -> {
                QuestionSlideDispatcher(
                    slide = slide,
                    question = slide.question,
                    resolvedAssetPaths = resolvedAssetPaths,
                    onRecordOutcome = onRecordOutcome
                )
            }
            is PlayableSlide.CaseStudySlide -> {
                CaseStudyView(
                    slide = slide,
                    allSlides = allSlides,
                    resolvedAssetPaths = resolvedAssetPaths,
                    onJumpToSlide = onJumpToSlide,
                    onRecordOutcome = onRecordOutcome
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = tokens.surface),
                border = BorderStroke(1.dp, tokens.border),
                shape = RoundedCornerShape(14.dp)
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
    onRecordOutcome: (SlideTelemetryRecord) -> Unit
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
        "relabel", "relabelimage" -> RelabelQuestionView(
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = tokens.surface),
                border = BorderStroke(1.dp, tokens.border),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = tokens.accentSoft, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            question.questionType,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accent
                        )
                    }
                    Text(
                        "Interactive ${question.questionType} renderer unavailable.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.muted
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletionSummaryView(
    report: SessionAnalysisReportDto,
    onShareAnalysis: () -> Unit,
    onDone: () -> Unit,
    onKeepReviewing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val summary = report.summary
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tokens.ok, modifier = Modifier.height(56.dp))
        Text("Session Complete", style = MaterialTheme.typography.headlineMedium, color = tokens.text)
        Text(
            "Completed — saved locally & pending Desktop sync",
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.muted
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = tokens.surface),
            border = BorderStroke(1.dp, tokens.border)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryStatRow("Active Study Time", "${(report.totalDurationMs / 1000L)}s")
                SummaryStatRow(
                    "Graded Accuracy",
                    if (summary.gradedTotal > 0) "${summary.gradedCorrectFinal}/${summary.gradedTotal} (${summary.gradedAccuracyPercent.toInt()}%)" else "—"
                )
                SummaryStatRow("Flashcards Rated", "${summary.flashcardTotal}")
                SummaryStatRow("Articles Viewed", "${summary.articleSlidesViewed}")
                SummaryStatRow("Weak Items Flagged", "${report.weakItemIds.size}")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onShareAnalysis) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share .analysis.json")
            }
            Button(onClick = onDone) {
                Text("Back to Library")
            }
        }
        TextButton(onClick = onKeepReviewing) {
            Text("Keep Reviewing Slides")
        }
    }
}

@Composable
private fun SummaryStatRow(label: String, value: String) {
    val tokens = LocalMeloberryColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
        Text(value, style = MaterialTheme.typography.titleMedium, color = tokens.text)
    }
}
