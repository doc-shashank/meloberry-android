package com.meloberry.android.ui.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowWidthSizeClass
import com.meloberry.android.R
import com.meloberry.android.domain.model.AccuracyTrendPoint
import com.meloberry.android.domain.model.ExamTarget
import com.meloberry.android.domain.model.ForecastDayPoint
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyIconActionButton
import com.meloberry.android.ui.components.MbyPill
import com.meloberry.android.ui.components.MbyPillTone
import com.meloberry.android.ui.components.MbyProgressBar
import com.meloberry.android.ui.components.MbySurfaceCard
import com.meloberry.android.ui.components.MbyTextField
import com.meloberry.android.ui.components.MbyTopBar
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion
import com.meloberry.android.ui.theme.MeloberryShapeTokens
import java.time.Duration
import java.time.Instant
import kotlin.math.max

@Composable
fun ReviewRoute(
    onLaunchSession: (String) -> Unit,
    onOpenAppearance: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReviewViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.pendingLaunchSessionKey) {
        val sessionKey = uiState.pendingLaunchSessionKey
        if (sessionKey != null) {
            viewModel.onDeckLaunchHandled()
            onLaunchSession(sessionKey)
        }
    }

    ReviewDashboardScreen(
        uiState = uiState,
        onRefresh = viewModel::refreshFromDesktop,
        onStartDailyReview = { viewModel.startDeck(mode = "review", limit = 30) },
        onStartCram = { limit, leechesOnly ->
            viewModel.startDeck(mode = "cram", limit = limit, leechesOnly = leechesOnly)
        },
        onUpsertExamTarget = viewModel::upsertExamTarget,
        onDeleteExamTarget = viewModel::deleteExamTarget,
        onOpenAppearance = onOpenAppearance,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewDashboardScreen(
    uiState: ReviewUiState,
    onRefresh: () -> Unit,
    onStartDailyReview: () -> Unit,
    onStartCram: (limit: Int, leechesOnly: Boolean) -> Unit,
    onUpsertExamTarget: (workspaceId: String, examName: String, targetDateUtc: String, dailyCap: Int) -> Unit,
    onDeleteExamTarget: (String) -> Unit,
    onOpenAppearance: () -> Unit,
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showCramSheet by remember { mutableStateOf(false) }
    var editingExam by remember { mutableStateOf<ExamTarget?>(null) }
    var showAddExamDialog by remember { mutableStateOf(false) }

    val currentMessage = uiState.userMessages.firstOrNull()
    LaunchedEffect(currentMessage?.id) {
        if (currentMessage != null) {
            snackbarHostState.showSnackbar(currentMessage.text)
            onMessageShown(currentMessage.id)
        }
    }

    val isExpanded = currentWindowAdaptiveInfo()
        .windowSizeClass.windowWidthSizeClass == WindowWidthSizeClass.EXPANDED

    val syncLabel = uiState.syncedAtUtc?.let { ts ->
        val mins = Duration.ofMillis((System.currentTimeMillis() - ts).coerceAtLeast(0)).toMinutes()
        if (mins < 1) "Synced just now" else "Synced ${mins}m ago"
    } ?: "Offline · sync with Studio"

    Scaffold(
        modifier = modifier,
        containerColor = tokens.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            MbyTopBar(
                title = "Review & Analytics",
                subtitle = syncLabel,
                actions = {
                    if (uiState.isPaired) {
                        MbyIconActionButton(
                            painter = painterResource(R.drawable.ic_mby_refresh),
                            contentDescription = "Refresh dashboard",
                            onClick = onRefresh,
                            enabled = !uiState.isBusy
                        )
                    }
                    MbyIconActionButton(
                        painter = painterResource(R.drawable.ic_mby_settings),
                        contentDescription = "Appearance & Theme",
                        onClick = onOpenAppearance
                    )
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1120.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Daily Study Queue Hero Card (.home-action-btn.is-primary wash)
                val dueCount = uiState.dashboard?.kpis?.dueTodayCount ?: 0
                MbySurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    primaryWash = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Daily Study Queue",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.text
                                )
                                Text(
                                    text = if (uiState.isPaired) {
                                        "Spaced-repetition review & exam cramming"
                                    } else {
                                        "Pair with Meloberry Studio to pull daily decks"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.muted
                                )
                            }
                            MbyPill(
                                text = "$dueCount due",
                                tone = if (dueCount > 0) MbyPillTone.Accent else MbyPillTone.Ok
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MbyButton(
                                onClick = onStartDailyReview,
                                variant = MbyButtonVariant.Primary,
                                enabled = !uiState.isBusy && uiState.isPaired,
                                modifier = if (isExpanded) Modifier else Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text("Daily Review ($dueCount)", style = MaterialTheme.typography.labelLarge)
                            }
                            MbyButton(
                                onClick = { showCramSheet = true },
                                variant = MbyButtonVariant.Secondary,
                                enabled = !uiState.isBusy && uiState.isPaired,
                                modifier = if (isExpanded) Modifier else Modifier.weight(1f)
                            ) {
                                Text("Cram Session", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // 4-Metric Tabular KPI Strip (.an-kpi-strip)
                val dash = uiState.dashboard
                val kpis = dash?.kpis
                val overdue = kpis?.overdueCount ?: 0
                val streak = kpis?.currentStreakDays ?: 0
                val bestStreak = kpis?.bestStreakDays ?: 0
                val accuracy = kpis?.recentFinalAccuracyPercent?.toInt() ?: 0
                val firstTry = kpis?.recentFirstTryAccuracyPercent?.toInt() ?: 0
                val leeches = kpis?.activeLeechCount ?: 0
                val tracked = kpis?.totalTrackedCards ?: 0

                val accSubColor = when {
                    accuracy >= 80 -> tokens.ok
                    accuracy >= 60 -> tokens.warn
                    accuracy > 0 -> tokens.bad
                    else -> tokens.muted
                }

                if (isExpanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KpiMetricCard(
                            label = "Due Today",
                            value = "$dueCount",
                            subtext = if (overdue > 0) "$overdue overdue" else "All caught up",
                            subtextColor = if (overdue > 0) tokens.bad else tokens.ok,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            label = "Study Streak",
                            value = "${streak}d",
                            subtext = "Best ${bestStreak}d",
                            subtextColor = tokens.muted,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            label = "Accuracy",
                            value = "$accuracy%",
                            subtext = "1st try $firstTry%",
                            subtextColor = accSubColor,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            label = "Active Leeches",
                            value = "$leeches",
                            valueColor = if (leeches > 0) tokens.bad else tokens.text,
                            subtext = "$tracked tracked cards",
                            subtextColor = tokens.muted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiMetricCard(
                                label = "Due Today",
                                value = "$dueCount",
                                subtext = if (overdue > 0) "$overdue overdue" else "All caught up",
                                subtextColor = if (overdue > 0) tokens.bad else tokens.ok,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                label = "Study Streak",
                                value = "${streak}d",
                                subtext = "Best ${bestStreak}d",
                                subtextColor = tokens.muted,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiMetricCard(
                                label = "Accuracy",
                                value = "$accuracy%",
                                subtext = "1st try $firstTry%",
                                subtextColor = accSubColor,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                label = "Active Leeches",
                                value = "$leeches",
                                valueColor = if (leeches > 0) tokens.bad else tokens.text,
                                subtext = "$tracked tracked",
                                subtextColor = tokens.muted,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Charts & Topic Mastery (2-column split on tablets, stacked on phones)
                val chartsColumn: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ForecastBarChartCard(points = dash?.forecast14Days.orEmpty())
                        AccuracyTrendCard(points = dash?.accuracyTrend.orEmpty())
                    }
                }

                val topicMasteryPanel: @Composable () -> Unit = {
                    if (dash != null && dash.topicMastery.isNotEmpty()) {
                        MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Topic Knowledge Map",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.text
                                    )
                                    Text(
                                        text = "${dash.topicMastery.size} topics",
                                        style = textStyles.tabularBadge,
                                        color = tokens.muted
                                    )
                                }
                                dash.topicMastery.forEach { topic ->
                                    val pct = topic.masteryPercent.toInt().coerceIn(0, 100)
                                    val barColor = when {
                                        pct >= 80 -> tokens.ok
                                        pct >= 60 -> tokens.warn
                                        else -> tokens.bad
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = topic.topicTitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "$pct% (${topic.masteredCount}/${topic.cardCount})",
                                                style = textStyles.tabularBadge,
                                                color = tokens.muted
                                            )
                                        }
                                        MbyProgressBar(
                                            progress = pct / 100f,
                                            fillColor = barColor,
                                            height = 7.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isExpanded && dash != null && dash.topicMastery.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(modifier = Modifier.weight(1.25f)) { chartsColumn() }
                        Box(modifier = Modifier.weight(1f)) { topicMasteryPanel() }
                    }
                } else {
                    chartsColumn()
                    topicMasteryPanel()
                }

                // Exam Targets Panel
                MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Exam Targets",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.text
                                )
                                if (uiState.pendingExamMutationCount > 0) {
                                    Text(
                                        text = "${uiState.pendingExamMutationCount} change(s) pending Studio sync",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.warn
                                    )
                                }
                            }
                            MbyButton(
                                onClick = { showAddExamDialog = true },
                                variant = MbyButtonVariant.SoftAccent,
                                compact = true
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                Text("Add", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (uiState.mergedExamTargets.isEmpty()) {
                            Text(
                                text = "No exam targets configured yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.muted
                            )
                        } else {
                            uiState.mergedExamTargets.forEach { target ->
                                val daysLeft = runCatching {
                                    Duration.between(Instant.now(), Instant.parse(target.targetDateUtc)).toDays()
                                }.getOrNull()
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = tokens.background,
                                    border = BorderStroke(1.dp, tokens.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = target.examName,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.text
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${target.workspaceId} · ${target.dailyCap}/day",
                                                    style = textStyles.tabularBadge,
                                                    color = tokens.muted
                                                )
                                                if (daysLeft != null) {
                                                    MbyPill(
                                                        text = "${daysLeft}d left",
                                                        tone = if (daysLeft <= 7) MbyPillTone.Warn else MbyPillTone.Accent
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(onClick = { editingExam = target }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit exam target", tint = tokens.muted, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDeleteExamTarget(target.workspaceId) }) {
                                            Icon(painter = painterResource(R.drawable.ic_mby_trash), contentDescription = "Delete exam target", tint = tokens.bad, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Weak Items & Leeches Diagnostics
                if (dash != null && dash.weakCards.isNotEmpty()) {
                    MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = tokens.warn,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Weak Items & Leeches",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.text
                                    )
                                }
                                MbyPill(text = "${dash.weakCards.size}", tone = MbyPillTone.Warn)
                            }
                            dash.weakCards.forEach { wc ->
                                var expanded by remember(wc.questionId) { mutableStateOf(false) }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { expanded = !expanded },
                                    shape = RoundedCornerShape(10.dp),
                                    color = tokens.background,
                                    border = BorderStroke(1.dp, if (wc.isLeech) tokens.warnBorder else tokens.border)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = wc.topicTitle ?: wc.questionKind,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.text,
                                                modifier = Modifier.weight(1f)
                                            )
                                            MbyPill(
                                                text = "${wc.lapses} lapse(s)",
                                                tone = if (wc.isLeech) MbyPillTone.Bad else MbyPillTone.Warn
                                            )
                                        }
                                        AnimatedVisibility(
                                            visible = expanded,
                                            enter = fadeIn(MeloberryMotion.standardTween()) + expandVertically(MeloberryMotion.revealTween())
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (wc.topDistractors.isNotEmpty()) {
                                                    Text(
                                                        text = "Top distractors: ${wc.topDistractors.joinToString(", ")}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = tokens.bad
                                                    )
                                                }
                                                if (wc.topMissedSubItems.isNotEmpty()) {
                                                    Text(
                                                        text = "Missed sub-items: ${wc.topMissedSubItems.joinToString(", ")}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = tokens.muted
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showCramSheet) {
        var limitText by remember { mutableStateOf("20") }
        var leechesOnly by remember { mutableStateOf(false) }
        ModalBottomSheet(
            onDismissRequest = { showCramSheet = false },
            containerColor = tokens.surface,
            shape = MeloberryShapeTokens.Sheet
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Start Cram Session", style = MaterialTheme.typography.titleLarge, color = tokens.text)
                MbyTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter(Char::isDigit).take(3) },
                    label = "Card limit",
                    placeholder = "20"
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { leechesOnly = !leechesOnly }
                        .padding(vertical = 4.dp)
                ) {
                    Checkbox(
                        checked = leechesOnly,
                        onCheckedChange = { leechesOnly = it },
                        colors = CheckboxDefaults.colors(checkedColor = tokens.accent)
                    )
                    Text("Focus on leeches only", style = MaterialTheme.typography.bodyMedium, color = tokens.text)
                }
                MbyButton(
                    onClick = {
                        showCramSheet = false
                        onStartCram((limitText.toIntOrNull() ?: 20).coerceIn(1, 200), leechesOnly)
                    },
                    variant = MbyButtonVariant.Primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pull & Launch Cram Deck", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showAddExamDialog || editingExam != null) {
        val existing = editingExam
        var wsId by remember(existing) { mutableStateOf(existing?.workspaceId.orEmpty()) }
        var name by remember(existing) { mutableStateOf(existing?.examName.orEmpty()) }
        var dateUtc by remember(existing) { mutableStateOf(existing?.targetDateUtc ?: "2027-06-15T00:00:00Z") }
        var cap by remember(existing) { mutableStateOf((existing?.dailyCap ?: 40).toString()) }

        AlertDialog(
            onDismissRequest = {
                showAddExamDialog = false
                editingExam = null
            },
            containerColor = tokens.surface,
            shape = MeloberryShapeTokens.Dialog,
            title = {
                Text(
                    text = if (existing == null) "Add Exam Target" else "Edit Exam Target",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.text
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MbyTextField(
                        value = wsId,
                        onValueChange = { wsId = it },
                        label = "Workspace / Session ID",
                        enabled = existing == null
                    )
                    MbyTextField(value = name, onValueChange = { name = it }, label = "Exam Name")
                    MbyTextField(value = dateUtc, onValueChange = { dateUtc = it }, label = "Target Date (ISO UTC)")
                    MbyTextField(value = cap, onValueChange = { cap = it.filter(Char::isDigit).take(3) }, label = "Daily Cap")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpsertExamTarget(wsId, name, dateUtc, cap.toIntOrNull() ?: 40)
                        showAddExamDialog = false
                        editingExam = null
                    },
                    enabled = wsId.isNotBlank() && name.isNotBlank() && dateUtc.isNotBlank()
                ) {
                    Text("Save", color = tokens.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddExamDialog = false
                    editingExam = null
                }) {
                    Text("Cancel", color = tokens.muted)
                }
            }
        )
    }
}

@Composable
private fun KpiMetricCard(
    label: String,
    value: String,
    subtext: String,
    subtextColor: Color,
    modifier: Modifier = Modifier,
    valueColor: Color = LocalMeloberryColors.current.text
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    MbySurfaceCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = textStyles.kpiValue,
                color = valueColor,
                maxLines = 1
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = subtextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Desktop-parity 14-day review forecast bar chart (analytics-charts.js):
 * - Dashed baseline
 * - Accent rounded bars + muted zero-day ticks
 * - Tabular monospace counts above bars + X-axis labels ("Today", every 3rd day, final day)
 */
@Composable
private fun ForecastBarChartCard(points: List<ForecastDayPoint>) {
    val tokens = LocalMeloberryColors.current
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 9.5.sp,
        color = tokens.muted,
        fontFeatureSettings = "tnum"
    )

    MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "14-Day Due Forecast",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.text
                )
                val totalUpcoming = points.sumOf { it.dueCount }
                Text(
                    text = "$totalUpcoming upcoming",
                    style = LocalMeloberryTextStyles.current.tabularBadge,
                    color = tokens.muted
                )
            }
            if (points.isEmpty()) {
                Text("No upcoming reviews scheduled yet.", style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
            } else {
                val maxDue = max(1, points.maxOf { it.dueCount })
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                ) {
                    val padTop = 18.dp.toPx()
                    val padBottom = 22.dp.toPx()
                    val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                    val baselineY = padTop + chartH

                    // Dashed baseline
                    drawLine(
                        color = tokens.border,
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
                    )

                    val slotW = size.width / points.size
                    val barW = (slotW * 0.62f).coerceAtLeast(6.dp.toPx())

                    points.forEachIndexed { idx, pt ->
                        val valCount = pt.dueCount
                        val barH = if (valCount > 0) {
                            ((valCount.toFloat() / maxDue.toFloat()) * chartH).coerceAtLeast(4.dp.toPx())
                        } else {
                            2.dp.toPx()
                        }
                        val x = idx * slotW + (slotW - barW) / 2f
                        val y = baselineY - barH

                        drawRoundRect(
                            color = if (valCount > 0) tokens.accent.copy(alpha = 0.86f) else tokens.border.copy(alpha = 0.7f),
                            topLeft = Offset(x, y),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )

                        if (valCount > 0) {
                            val countLayout = textMeasurer.measure("$valCount", axisStyle)
                            val tx = (x + barW / 2f - countLayout.size.width / 2f)
                                .coerceIn(0f, (size.width - countLayout.size.width).coerceAtLeast(0f))
                            val ty = (y - countLayout.size.height - 2.dp.toPx()).coerceAtLeast(0f)
                            drawText(countLayout, topLeft = Offset(tx, ty))
                        }

                        val xLabel = when {
                            idx == 0 -> "Today"
                            idx % 3 == 0 || idx == points.lastIndex -> pt.dateIso.drop(5)
                            else -> ""
                        }
                        if (xLabel.isNotEmpty()) {
                            val lblLayout = textMeasurer.measure(xLabel, axisStyle)
                            val lx = (x + barW / 2f - lblLayout.size.width / 2f)
                                .coerceIn(0f, (size.width - lblLayout.size.width).coerceAtLeast(0f))
                            drawText(lblLayout, topLeft = Offset(lx, baselineY + 5.dp.toPx()))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Desktop-parity historical accuracy trend chart (analytics-charts.js):
 * - 100%, 50%, 0% dashed horizontal gridlines with left monospace labels
 * - Semantic green (tokens.ok) 2dp trend line
 * - Hollow surface-filled dots with tokens.ok stroke
 * - Start & end date labels
 */
@Composable
private fun AccuracyTrendCard(points: List<AccuracyTrendPoint>) {
    val tokens = LocalMeloberryColors.current
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 9.5.sp,
        color = tokens.muted,
        fontFeatureSettings = "tnum"
    )

    MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Accuracy Trend",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.text
                )
                points.lastOrNull()?.let { latest ->
                    Text(
                        text = "${latest.accuracyPercent.toInt()}% latest",
                        style = LocalMeloberryTextStyles.current.tabularBadge,
                        color = tokens.ok
                    )
                }
            }
            if (points.isEmpty()) {
                Text("Complete a study session to plot your accuracy trend.", style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                ) {
                    val padLeft = 34.dp.toPx()
                    val padRight = 10.dp.toPx()
                    val padTop = 10.dp.toPx()
                    val padBottom = 22.dp.toPx()
                    val plotW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                    val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))

                    // 100%, 50%, 0% dashed gridlines + labels
                    listOf(100 to 0f, 50 to 0.5f, 0 to 1f).forEach { (pctLabel, frac) ->
                        val gy = padTop + plotH * frac
                        drawLine(
                            color = tokens.border,
                            start = Offset(padLeft, gy),
                            end = Offset(size.width - padRight, gy),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash
                        )
                        val measured = textMeasurer.measure("$pctLabel%", axisStyle)
                        drawText(
                            measured,
                            topLeft = Offset(0f, (gy - measured.size.height / 2f).coerceAtLeast(0f))
                        )
                    }

                    val coords = points.mapIndexed { idx, pt ->
                        val pct = pt.accuracyPercent.toFloat().coerceIn(0f, 100f)
                        val x = if (points.size == 1) {
                            padLeft + plotW / 2f
                        } else {
                            padLeft + (idx.toFloat() / (points.size - 1).toFloat()) * plotW
                        }
                        val y = padTop + plotH - (pct / 100f) * plotH
                        Offset(x, y)
                    }

                    if (coords.size > 1) {
                        val path = Path().apply {
                            coords.forEachIndexed { idx, pt ->
                                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = tokens.ok,
                            style = Stroke(
                                width = 2.2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Hollow surface-filled dots with green stroke (.an-trend-dot)
                    val dotRadius = 4.dp.toPx()
                    coords.forEach { pt ->
                        drawCircle(color = tokens.surface, radius = dotRadius, center = pt)
                        drawCircle(
                            color = tokens.ok,
                            radius = dotRadius,
                            center = pt,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Start & end X-axis date labels
                    val firstLbl = points.first().dateIso.drop(5)
                    val firstMeasured = textMeasurer.measure(firstLbl, axisStyle)
                    drawText(firstMeasured, topLeft = Offset(padLeft, padTop + plotH + 6.dp.toPx()))

                    if (points.size > 1) {
                        val lastLbl = points.last().dateIso.drop(5)
                        val lastMeasured = textMeasurer.measure(lastLbl, axisStyle)
                        drawText(
                            lastMeasured,
                            topLeft = Offset(
                                (size.width - padRight - lastMeasured.size.width).coerceAtLeast(padLeft),
                                padTop + plotH + 6.dp.toPx()
                            )
                        )
                    }
                }
            }
        }
    }
}
