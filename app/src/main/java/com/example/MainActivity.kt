package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.dex.DeXDetector
import com.example.dex.ShortcutDispatcher
import com.example.i18n.AppStringsProvider
import com.example.i18n.LocalStrings
import com.example.ui.dialogs.ExportDialog
import com.example.ui.dialogs.KeyboardShortcutsDialog
import com.example.ui.dialogs.NewProjectDialog
import com.example.ui.screens.DeXEditorScreen
import com.example.ui.screens.MobileEditorScreen
import com.example.ui.screens.ProjectHubScreen
import com.example.ui.theme.KinoCutTheme
import com.example.viewmodel.EditorViewModel

class MainActivity : ComponentActivity() {
    private val vm: EditorViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val language by vm.language.collectAsState()
            val workspaceMode by vm.workspaceMode.collectAsState()
            val project by vm.project.collectAsState()
            val projects by vm.projectSummaries.collectAsState()
            val lastProjectId by vm.lastProjectId.collectAsState()
            val shortcuts by vm.shortcuts.collectAsState()
            val showNewDialog by vm.showNewProjectDialog.collectAsState()
            val showExportDialog by vm.showExportDialog.collectAsState()
            val showShortcutsDialog by vm.showShortcutsDialog.collectAsState()
            val exportState by vm.exportState.collectAsState()
            val statusBanner by vm.statusBanner.collectAsState()

            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            val windowSizeClass = calculateWindowSizeClass(this)
            val widthDp = configuration.screenWidthDp
            val dexEnv = remember(configuration, widthDp) {
                DeXDetector.detect(context, configuration, widthDp)
            }
            val isDeXActive = DeXDetector.shouldUseDeXWorkspace(workspaceMode, dexEnv) ||
                (workspaceMode == com.example.model.WorkspaceMode.AUTO && windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded)

            val strings = AppStringsProvider.get(language)
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(statusBanner) {
                val msg = statusBanner
                if (msg != null) {
                    snackbarHostState.showSnackbar(msg)
                    vm.clearStatusBanner()
                }
            }

            var focusedTextFieldCount by remember { mutableIntStateOf(0) }
            val reportFocus: (Boolean) -> Unit = remember {
                { focused ->
                    focusedTextFieldCount = (focusedTextFieldCount + if (focused) 1 else -1).coerceAtLeast(0)
                }
            }

            CompositionLocalProvider(
                LocalStrings provides strings,
                com.example.ui.theme.LocalTextFieldFocusReporter provides reportFocus
            ) {
                KinoCutTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusable()
                            .onPreviewKeyEvent { ev ->
                                if (project != null && !showNewDialog && !showExportDialog && !showShortcutsDialog) {
                                    val action = ShortcutDispatcher.matchShortcut(
                                        event = ev,
                                        bindings = shortcuts,
                                        isTextFieldFocused = focusedTextFieldCount > 0
                                    )
                                    if (action != null) {
                                        vm.dispatchShortcutAction(action)
                                        return@onPreviewKeyEvent true
                                    }
                                }
                                false
                            }
                    ) {
                        val activeProject = project
                        if (activeProject == null) {
                            ProjectHubScreen(
                                projects = projects,
                                lastProjectId = lastProjectId,
                                dexEnv = dexEnv,
                                workspaceMode = workspaceMode,
                                isDeXActive = isDeXActive,
                                onToggleLanguage = vm::toggleLanguage,
                                onSetWorkspaceMode = vm::setWorkspaceMode,
                                onNewProjectClick = { vm.setShowNewProjectDialog(true) },
                                onRestoreLastSession = { vm.restoreLastSession() },
                                onOpenProject = { vm.openProject(it) },
                                onRenameProject = vm::renameProject,
                                onDuplicateProject = vm::duplicateProject,
                                onDeleteProject = vm::deleteProject
                            )
                        } else if (isDeXActive) {
                            DeXEditorScreen(
                                vm = vm,
                                project = activeProject,
                                onBackToHub = vm::closeProjectToHub
                            )
                        } else {
                            MobileEditorScreen(
                                vm = vm,
                                project = activeProject,
                                onBackToHub = vm::closeProjectToHub
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    if (showNewDialog) {
                        NewProjectDialog(
                            onDismiss = { vm.setShowNewProjectDialog(false) },
                            onCreate = { settings -> vm.createAndOpenProject(settings) }
                        )
                    }

                    if (showExportDialog && project != null) {
                        ExportDialog(
                            project = project!!,
                            exportState = exportState,
                            estimateSizeBytes = { s -> vm.exportEngine.estimateFileSizeBytes(project!!, s) },
                            onStartExport = vm::startExport,
                            onCancelExport = vm::cancelExport,
                            onDismiss = {
                                vm.resetExportState()
                                vm.setShowExportDialog(false)
                            }
                        )
                    }

                    if (showShortcutsDialog) {
                        KeyboardShortcutsDialog(
                            bindings = shortcuts,
                            onUpdateBinding = vm::updateShortcut,
                            onResetDefaults = vm::resetShortcutsToDefault,
                            onDismiss = { vm.setShowShortcutsDialog(false) }
                        )
                    }
                }
            }
        }
    }
}
