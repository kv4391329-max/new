package com.example.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ProjectSummary
import com.example.dex.DeXEnvironmentState
import com.example.i18n.LocalStrings
import com.example.i18n.formatTimecode
import com.example.model.WorkspaceMode
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectHubScreen(
    projects: List<ProjectSummary>,
    lastProjectId: String?,
    dexEnv: DeXEnvironmentState,
    workspaceMode: WorkspaceMode,
    isDeXActive: Boolean,
    onToggleLanguage: () -> Unit,
    onSetWorkspaceMode: (WorkspaceMode) -> Unit,
    onNewProjectClick: () -> Unit,
    onRestoreLastSession: () -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    val s = LocalStrings.current
    var renameTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    var renameText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Studio Hero Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isDeXActive) 180.dp else 210.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero_1795847688506),
                    contentDescription = s.appTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    StudioObsidian.copy(alpha = 0.35f),
                                    StudioObsidian.copy(alpha = 0.78f),
                                    StudioObsidian
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Utility Row: Mode Badge + Language Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (isDeXActive) StudioCyan.copy(alpha = 0.16f) else StudioPanelElevated.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (isDeXActive) StudioCyan else StudioBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDeXActive) Icons.Default.DesktopWindows else Icons.Default.Smartphone,
                                        contentDescription = null,
                                        tint = if (isDeXActive) StudioCyan else StudioTextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isDeXActive) s.dexBadge else s.mobileBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDeXActive) StudioCyan else StudioTextPrimary
                                    )
                                }
                            }
                            if (dexEnv.hasHardwareKeyboard) {
                                Icon(
                                    Icons.Outlined.Keyboard,
                                    contentDescription = "Hardware Keyboard",
                                    tint = StudioEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            var modeMenuOpen by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(
                                    onClick = { modeMenuOpen = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = when (workspaceMode) {
                                            WorkspaceMode.AUTO -> s.modeAuto
                                            WorkspaceMode.MOBILE -> s.modeMobile
                                            WorkspaceMode.DEX -> s.modeDex
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioTextPrimary
                                    )
                                    Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(expanded = modeMenuOpen, onDismissRequest = { modeMenuOpen = false }) {
                                    DropdownMenuItem(text = { Text(s.modeAuto) }, onClick = { onSetWorkspaceMode(WorkspaceMode.AUTO); modeMenuOpen = false })
                                    DropdownMenuItem(text = { Text(s.modeMobile) }, onClick = { onSetWorkspaceMode(WorkspaceMode.MOBILE); modeMenuOpen = false })
                                    DropdownMenuItem(text = { Text(s.modeDex) }, onClick = { onSetWorkspaceMode(WorkspaceMode.DEX); modeMenuOpen = false })
                                }
                            }

                            FilledTonalButton(
                                onClick = onToggleLanguage,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp).testTag("language_toggle_button")
                            ) {
                                Icon(Icons.Default.Language, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(s.switchLanguage, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    // Title + Primary Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.appTitle,
                                style = MaterialTheme.typography.displaySmall,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = s.studioSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudioTextSecondary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = onNewProjectClick,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color(0xFF002026)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("new_project_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(s.newProject, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Restore Session Banner
            if (lastProjectId != null && projects.any { it.id == lastProjectId }) {
                val lastProj = projects.first { it.id == lastProjectId }
                Surface(
                    onClick = onRestoreLastSession,
                    color = StudioPanelElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("restore_session_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(StudioCyan.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.History, null, tint = StudioCyan)
                            }
                            Column {
                                Text(s.restoreSession, style = MaterialTheme.typography.titleSmall, color = StudioCyan)
                                Text(
                                    "${lastProj.name} • ${lastProj.resolutionLabel} • ${lastProj.fps} FPS",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioTextSecondary
                                )
                            }
                        }
                        Icon(Icons.Default.PlayArrow, null, tint = StudioCyan)
                    }
                }
            }

            // Section Title
            Text(
                text = s.recentProjects,
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            if (projects.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.widthIn(max = 420.dp)
                    ) {
                        Icon(
                            Icons.Outlined.MovieFilter,
                            contentDescription = null,
                            tint = StudioCyan.copy(alpha = 0.7f),
                            modifier = Modifier.size(64.dp)
                        )
                        Text(s.noProjectsTitle, style = MaterialTheme.typography.headlineSmall, color = StudioTextPrimary)
                        Text(
                            s.noProjectsHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onNewProjectClick,
                            border = BorderStroke(1.dp, StudioCyan),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Add, null, tint = StudioCyan)
                            Spacer(Modifier.width(8.dp))
                            Text(s.createProject, color = StudioCyan)
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = if (isDeXActive) GridCells.Adaptive(minSize = 300.dp) else GridCells.Fixed(1),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(projects, key = { it.id }) { proj ->
                        ProjectCard(
                            summary = proj,
                            onOpen = { onOpenProject(proj.id) },
                            onRename = {
                                renameTarget = proj
                                renameText = proj.name
                            },
                            onDuplicate = { onDuplicateProject(proj.id) },
                            onDelete = { onDeleteProject(proj.id) }
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(s.rename) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text(s.projectName) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProject(target.id, renameText)
                    renameTarget = null
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun ProjectCard(
    summary: ProjectSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val s = LocalStrings.current
    var menuOpen by remember { mutableStateOf(false) }
    val dateStr = remember(summary.updatedAtMs) {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(summary.updatedAtMs))
    }

    Surface(
        onClick = onOpen,
        color = StudioPanelDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${summary.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.linearGradient(listOf(TrackVideoColor, StudioPanelElevated))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = StudioCyan)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${summary.resolutionLabel} • ${summary.fps} FPS • ${formatTimecode(summary.durationUs, summary.fps)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioCyan
                    )
                    Text(
                        text = "$dateStr • ${summary.clipCount} clips",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextMuted
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Actions", tint = StudioTextSecondary)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                        text = { Text(s.rename) },
                        onClick = { menuOpen = false; onRename() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                        text = { Text(s.duplicate) },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = StudioPlayheadRed) },
                        text = { Text(s.delete, color = StudioPlayheadRed) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}
