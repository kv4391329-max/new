package com.example.ui.panels

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.i18n.LocalStrings
import com.example.i18n.formatTimecode
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun MediaBrowserPanel(
    project: VideoProject,
    hasSelectedClip: Boolean,
    onImportVisual: (List<Uri>) -> Unit,
    onImportAudio: (List<Uri>) -> Unit,
    onImportLut: (Uri) -> Unit,
    onImportFont: (Uri) -> Unit,
    onAddAssetToTimeline: (MediaAsset) -> Unit,
    onReplaceSelectedWithAsset: (MediaAsset) -> Unit,
    onRenameAsset: (String, String) -> Unit,
    onDuplicateAsset: (MediaAsset) -> Unit,
    onDeleteAsset: (String) -> Unit,
    onAddSolidMatte: () -> Unit,
    onAddAdjustmentLayer: () -> Unit,
    onAddEffectLayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    var selectedCategory by remember { mutableStateOf("All") }
    var renameAsset by remember { mutableStateOf<MediaAsset?>(null) }
    var renameText by remember { mutableStateOf("") }

    // Zero-permission Photo Picker (Play Policy Compliant)
    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) onImportVisual(uris)
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportAudio(uris)
    }

    val lutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportLut(uri)
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportFont(uri)
    }

    val filteredAssets = remember(project.assets, selectedCategory) {
        when (selectedCategory) {
            "Video" -> project.assets.filter { it.type == MediaType.VIDEO }
            "Photo" -> project.assets.filter { it.type == MediaType.PHOTO }
            "Audio" -> project.assets.filter { it.type == MediaType.AUDIO }
            else -> project.assets
        }
    }

    Column(
        modifier = modifier
            .background(StudioPanelDark)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Import Action Buttons
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilledTonalButton(
                    onClick = {
                        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp).testTag("import_visual_btn")
                ) {
                    Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(s.importVideoPhoto, style = MaterialTheme.typography.labelSmall)
                }
            }
            item {
                FilledTonalButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp).testTag("import_audio_btn")
                ) {
                    Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(s.importAudioMusic, style = MaterialTheme.typography.labelSmall)
                }
            }
            item {
                OutlinedButton(
                    onClick = { lutPicker.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.ColorLens, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.importLutCube, style = MaterialTheme.typography.labelSmall)
                }
            }
            item {
                OutlinedButton(
                    onClick = { fontPicker.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.FontDownload, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.importFont, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Layer / Matte Generators
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                AssistChip(
                    onClick = onAddSolidMatte,
                    label = { Text(s.addSolidClip, style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.Layers, null, modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.height(30.dp)
                )
            }
            item {
                AssistChip(
                    onClick = onAddAdjustmentLayer,
                    label = { Text(s.addAdjustmentLayer, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.height(30.dp)
                )
            }
            item {
                AssistChip(
                    onClick = onAddEffectLayer,
                    label = { Text(s.addEffectLayer, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.height(30.dp)
                )
            }
        }

        // Folder / Category Chips
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "All" to s.folderAll,
                "Video" to s.folderVideo,
                "Photo" to s.folderPhoto,
                "Audio" to s.folderAudio
            ).forEach { (key, label) ->
                FilterChip(
                    selected = selectedCategory == key,
                    onClick = { selectedCategory = key },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.height(28.dp)
                )
            }
        }

        if (filteredAssets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    s.emptyMediaHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredAssets, key = { it.id }) { asset ->
                    var menuOpen by remember { mutableStateOf(false) }
                    Surface(
                        color = StudioPanelElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, StudioBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StudioObsidian),
                                contentAlignment = Alignment.Center
                            ) {
                                if (asset.type == MediaType.PHOTO) {
                                    AsyncImage(
                                        model = asset.uriString,
                                        contentDescription = asset.name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        when (asset.type) {
                                            MediaType.VIDEO -> Icons.Default.Videocam
                                            MediaType.AUDIO -> Icons.Default.AudioFile
                                            else -> Icons.Default.Image
                                        },
                                        contentDescription = null,
                                        tint = StudioCyan
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    asset.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${formatTimecode(asset.durationUs, project.settings.fps)} • ${asset.width}×${asset.height}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextMuted
                                )
                            }
                            IconButton(
                                onClick = { onAddAssetToTimeline(asset) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.AddCircle, s.addToTimeline, tint = StudioCyan)
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.MoreVert, "More", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(text = { Text(s.addToTimeline) }, onClick = { menuOpen = false; onAddAssetToTimeline(asset) })
                                    if (hasSelectedClip) {
                                        DropdownMenuItem(text = { Text(s.replaceMedia) }, onClick = { menuOpen = false; onReplaceSelectedWithAsset(asset) })
                                    }
                                    DropdownMenuItem(text = { Text(s.rename) }, onClick = {
                                        menuOpen = false
                                        renameAsset = asset
                                        renameText = asset.name
                                    })
                                    DropdownMenuItem(text = { Text(s.duplicate) }, onClick = { menuOpen = false; onDuplicateAsset(asset) })
                                    DropdownMenuItem(text = { Text(s.delete, color = StudioPlayheadRed) }, onClick = { menuOpen = false; onDeleteAsset(asset.id) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameAsset?.let { target ->
        AlertDialog(
            onDismissRequest = { renameAsset = null },
            title = { Text(s.rename) },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = { onRenameAsset(target.id, renameText); renameAsset = null }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { renameAsset = null }) { Text(s.cancel) } }
        )
    }
}
