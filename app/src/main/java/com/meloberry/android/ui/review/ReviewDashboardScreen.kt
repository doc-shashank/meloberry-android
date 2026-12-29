package com.meloberry.android.ui.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowWidthSizeClass
import com.meloberry.android.domain.model.AccuracyTrendPoint
import com.meloberry.android.domain.model.ExamTarget
import com.meloberry.android.domain.model.ForecastDayPoint
import com.meloberry.android.ui.theme.LocalMeloberryColors
import java.time.Duration
import java.time.Instant
import kotlin.math.max

@Composable
fun ReviewRoute(
    onLaunchSession: (String) -> Unit,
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
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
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

    Scaffold(
        modifier = modifier,
        containerColor = tokens.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Review & Analytics", style = MaterialTheme.typography.headlineMedium, color = tokens.text)
                    val syncLabel = uiState.syncedAtUtc?.let { ts ->
                        val mins = Duration.ofMillis((System.currentTimeMillis() - ts).coerceAtLeast(0)).toMinutes()
                        if (mins < 1) "Synced just now" else "Last synced ${mins}m ago"
                    } ?: "Offline — sync with Studio to update"
                    Text(syncLabel, style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                }
                if (uiState.isPaired) {
                    IconButton(onClick = onRefresh, enabled = !uiState.isBusy) {
                        Icon(Icons.Default.Sync, contentDescription = "Refresh dashboard", tint = tokens.accent)
                    }
                }
            }

            // Quick Action Banner
            val dueCount = uiState.dashboard?.kpis?.dueTodayCount ?: 0
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = tokens.accentSoft),
                border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Daily Study Queue", style = MaterialTheme.typography.titleMedium, color = tokens.accent)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onStartDailyReview,
                            enabled = !uiState.isBusy && uiState.isPaired
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Start Daily Review ($dueCount)")
                        }
                        OutlinedButton(
                            onClick = { showCramSheet = true },
                            enabled = !uiState.isBusy && uiState.isPaired
                        ) {
                            Text("Cram Session")
                        }
                    }
                }
            }

            val dash = uiState.dashboard
            val kpiContent: @Composable () -> Unit = {
                val kpis = dash?.kpis
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Due Today", "${kpis?.dueTodayCount ?: 0}", Modifier.weight(1f))
                        KpiCard("Overdue", "${kpis?.overdueCount ?: 0}", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Streak", "${kpis?.currentStreakDays ?: 0}d (best ${kpis?.bestStreakDays ?: 0}d)", Modifier.weight(1f))
                        KpiCard("Accuracy", "${kpis?.recentFinalAccuracyPercent?.toInt() ?: 0}% (1st ${kpis?.recentFirstTryAccuracyPercent?.toInt() ?: 0}%)", Modifier.weight(1f))
                    }
                    KpiCard("Active Leeches", "${kpis?.activeLeechCount ?: 0} · ${kpis?.totalTrackedCards ?: 0} tracked cards", Modifier.fillMaxWidth())
                }
            }

            val chartsContent: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ForecastBarChartCard(points = dash?.forecast14Days.orEmpty())
                    AccuracyTrendCard(points = dash?.accuracyTrend.orEmpty())
                }
            }

            if (isExpanded) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(modifier = Modifier.weight(1f)) { kpiContent() }
                    Column(modifier = Modifier.weight(1.2f)) { chartsContent() }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    kpiContent()
                    chartsContent()
                }
            }

            // Read/Write Exam Targets
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = tokens.surface),
                border = BorderStroke(1.dp, tokens.border)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Exam Targets", style = MaterialTheme.typography.titleMedium, color = tokens.text)
                            if (uiState.pendingExamMutationCount > 0) {
                                Text(
                                    "${uiState.pendingExamMutationCount} change(s) pending Desktop sync",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.warn
                                )
                            }
                        }
                        TextButton(onClick = { showAddExamDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text("Add")
                        }
                    }

                    if (uiState.mergedExamTargets.isEmpty()) {
                        Text("No exam targets configured yet.", style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(target.examName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = tokens.text)
                                        Text(
                                            "${target.workspaceId} · Cap ${target.dailyCap}/day" +
                                                (daysLeft?.let { " · ${it}d left" } ?: ""),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.muted
                                        )
                                    }
                                    IconButton(onClick = { editingExam = target }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit exam target", tint = tokens.muted)
                                    }
                                    IconButton(onClick = { onDeleteExamTarget(target.workspaceId) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete exam target", tint = tokens.bad)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Topic Mastery
            if (dash != null && dash.topicMastery.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Topic Mastery", style = MaterialTheme.typography.titleMedium, color = tokens.text)
                        dash.topicMastery.forEach { topic ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(topic.topicTitle, style = MaterialTheme.typography.bodyMedium, color = tokens.text)
                                    Text("${topic.masteryPercent.toInt()}% (${topic.masteredCount}/${topic.cardCount})", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                                }
                                LinearProgressIndicator(
                                    progress = { (topic.masteryPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                    color = tokens.ok,
                                    trackColor = tokens.border
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Leech Alerts
            if (dash != null && dash.weakCards.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = tokens.warn)
                            Text("Weak Items & Leeches", style = MaterialTheme.typography.titleMedium, color = tokens.text)
                        }
                        dash.weakCards.forEach { wc ->
                            var expanded by remember(wc.questionId) { mutableStateOf(false) }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expanded = !expanded },
                                shape = RoundedCornerShape(10.dp),
                                color = tokens.background,
                                border = BorderStroke(1.dp, if (wc.isLeech) tokens.warn.copy(alpha = 0.5f) else tokens.border)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "${wc.topicTitle ?: wc.questionKind} · ${wc.lapses} lapse(s)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.text
                                    )
                                    AnimatedVisibility(visible = expanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (wc.topDistractors.isNotEmpty()) {
                                                Text("Top distractors: ${wc.topDistractors.joinToString(", ")}", style = MaterialTheme.typography.labelMedium, color = tokens.bad)
                                            }
                                            if (wc.topMissedSubItems.isNotEmpty()) {
                                                Text("Missed sub-items: ${wc.topMissedSubItems.joinToString(", ")}", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCramSheet) {
        var limitText by remember { mutableStateOf("20") }
        var leechesOnly by remember { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { showCramSheet = false }, containerColor = tokens.surface) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Start Cram Session", style = MaterialTheme.typography.titleLarge, color = tokens.text)
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Card limit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = leechesOnly, onCheckedChange = { leechesOnly = it })
                    Text("Leeches only", color = tokens.text)
                }
                Button(
                    onClick = {
                        showCramSheet = false
                        onStartCram((limitText.toIntOrNull() ?: 20).coerceIn(1, 200), leechesOnly)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pull & Launch Cram Deck")
                }
                Spacer(modifier = Modifier.height(12.dp))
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
            title = { Text(if (existing == null) "Add Exam Target" else "Edit Exam Target") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wsId,
                        onValueChange = { wsId = it },
                        label = { Text("Workspace / Session ID") },
                        enabled = existing == null,
                        singleLine = true
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Exam Name") }, singleLine = true)
                    OutlinedTextField(value = dateUtc, onValueChange = { dateUtc = it }, label = { Text("Target Date (ISO UTC)") }, singleLine = true)
                    OutlinedTextField(value = cap, onValueChange = { cap = it.filter(Char::isDigit).take(3) }, label = { Text("Daily Cap") }, singleLine = true)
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
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddExamDialog = false
                    editingExam = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun KpiCard(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = LocalMeloberryColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = tokens.muted)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.text)
        }
    }
}

@Composable
private fun ForecastBarChartCard(points: List<ForecastDayPoint>) {
    val tokens = LocalMeloberryColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("14-Day Due Forecast", style = MaterialTheme.typography.titleMedium, color = tokens.text)
            if (points.isEmpty()) {
                Text("No forecast data yet.", style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
            } else {
                val maxDue = max(1, points.maxOf { it.dueCount })
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                ) {
                    val slotW = size.width / points.size
                    val barW = slotW * 0.62f
                    points.forEachIndexed { idx, pt ->
                        val ratio = pt.dueCount.toFloat() / maxDue.toFloat()
                        val barH = (size.height * ratio).coerceAtLeast(4f)
                        val x = idx * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = tokens.accent,
                            topLeft = Offset(x, size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccuracyTrendCard(points: List<AccuracyTrendPoint>) {
    val tokens = LocalMeloberryColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Accuracy Trend", style = MaterialTheme.typography.titleMedium, color = tokens.text)
            if (points.isEmpty()) {
                Text("Complete a study session to chart accuracy.", style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                ) {
                    val stepX = if (points.size <= 1) 0f else size.width / (points.size - 1)
                    val path = Path()
                    points.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val y = size.height - (pt.accuracyPercent.toFloat().coerceIn(0f, 100f) / 100f) * (size.height - 12f) - 6f
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        drawCircle(color = tokens.select, radius = 6f, center = Offset(x, y))
                    }
                    if (points.size > 1) {
                        drawPath(path = path, color = tokens.select, style = Stroke(width = 4f))
                    }
                }
            }
        }
    }
}
