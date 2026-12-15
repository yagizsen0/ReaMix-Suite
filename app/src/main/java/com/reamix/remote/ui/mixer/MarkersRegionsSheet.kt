package com.reamix.remote.ui.mixer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.ReaperMarker
import com.reamix.remote.data.model.ReaperRegion
import com.reamix.remote.data.model.StudioPresetColors
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import java.util.Locale

data class MarkerRegionEditTarget(
    val enumIndex: Int,
    val isRegion: Boolean,
    val id: Int,
    val startSeconds: Double,
    val endSeconds: Double,
    val name: String,
    val colorArgb: Long?
)

/**
 * Upgraded Markers & Regions Management Bottom Sheet (v2.2.0 / Bridge v2.9):
 * - Create named & colored Markers (At Playhead or Custom Time) + 1-tap Quick Add
 * - Create named & colored Regions from active Loop/Time Selection
 * - Edit (rename / recolor / reset default) & Delete any Marker or Region with Undo Snackbar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkersRegionsSheet(
    markers: List<ReaperMarker>,
    regions: List<ReaperRegion>,
    currentPositionSeconds: Double,
    hasLoopRange: Boolean = false,
    isBridgeOnline: Boolean = false,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onAddMarkerHere: () -> Unit,
    onAddMarkerDetails: (positionSeconds: Double?, name: String, hexColorOrDefault: String) -> Unit = { _, _, _ -> onAddMarkerHere() },
    onAddRegionFromLoop: (name: String, hexColorOrDefault: String) -> Unit = { _, _ -> },
    onEditMarkerOrRegion: (
        enumIndex: Int,
        isRegion: Boolean,
        id: Int,
        startSec: Double,
        endSec: Double,
        newName: String,
        hexColorOrDefault: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteMarkerOrRegion: (
        enumIndex: Int,
        isRegion: Boolean,
        id: Int,
        positionSeconds: Double,
        displayName: String
    ) -> Unit = { _, _, _, _, _ -> },
    onJumpToPosition: (Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAddMarkerDialog by remember { mutableStateOf(false) }
    var showAddRegionDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<MarkerRegionEditTarget?>(null) }

    val activeMarkerId = markers
        .lastOrNull { currentPositionSeconds >= (it.positionSeconds - 0.05) }
        ?.id

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioColors.ChannelStrip,
        contentColor = StudioColors.TextPrimary,
        dragHandle = null
    ) {
        ImmersiveWindowEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Brushed Rack Drawer Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .brushedAluminumSurface(cornerRadius = 7.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RackHexScrew(size = 6.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PROJECT NAVIGATION",
                        color = StudioColors.LedAmber,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Markers & Regions",
                        color = StudioColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // 1-Tap Quick Add Marker at Playhead
                OutlinedButton(
                    onClick = onAddMarkerHere,
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Quick Add", color = StudioColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (selectedTab == 0) {
                    Button(
                        onClick = { showAddMarkerDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.SelectedAccent,
                            contentColor = Color(0xFF001F24)
                        ),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddLocationAlt,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("+ Add Marker", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = { showAddRegionDialog = true },
                        enabled = hasLoopRange || isBridgeOnline,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.PlayActive,
                            contentColor = Color(0xFF001F12)
                        ),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("+ Region from Loop", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Markers & Regions",
                        tint = StudioColors.SelectedAccent
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = StudioColors.TextSecondary
                    )
                }
            }

            // Tabs: Markers | Regions
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = StudioColors.ElevatedSurface,
                contentColor = StudioColors.SelectedAccent,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = StudioColors.SelectedAccent
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Markers (${markers.size})",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        }
                    },
                    selectedContentColor = StudioColors.SelectedAccent,
                    unselectedContentColor = StudioColors.TextSecondary
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.LinearScale, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Regions (${regions.size})",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        }
                    },
                    selectedContentColor = StudioColors.SelectedAccent,
                    unselectedContentColor = StudioColors.TextSecondary
                )
            }

            // Tab List Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 380.dp)
            ) {
                if (selectedTab == 0) {
                    if (markers.isEmpty()) {
                        EmptyNavigationMessage(
                            message = "No markers in this REAPER project.\nTap \"+ Add Marker\" or \"Quick Add\" to drop a marker at the playhead."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(items = markers, key = { "m_${it.enumIndex}_${it.id}_${it.positionSeconds}" }) { marker ->
                                val isActive = marker.id == activeMarkerId
                                NavigationListItem(
                                    colorArgb = marker.colorArgb,
                                    idLabel = "M${marker.id}",
                                    name = marker.name,
                                    timeLabel = AudioMath.formatTransportTime(marker.positionSeconds),
                                    isActive = isActive,
                                    onClick = { onJumpToPosition(marker.positionSeconds) },
                                    onEdit = {
                                        editTarget = MarkerRegionEditTarget(
                                            enumIndex = marker.enumIndex,
                                            isRegion = false,
                                            id = marker.id,
                                            startSeconds = marker.positionSeconds,
                                            endSeconds = marker.positionSeconds,
                                            name = marker.name,
                                            colorArgb = marker.colorArgb
                                        )
                                    },
                                    onDelete = {
                                        onDeleteMarkerOrRegion(
                                            marker.enumIndex,
                                            false,
                                            marker.id,
                                            marker.positionSeconds,
                                            marker.name
                                        )
                                    }
                                )
                            }
                        }
                    }
                } else {
                    if (regions.isEmpty()) {
                        EmptyNavigationMessage(
                            message = "No regions in this REAPER project.\nSet a loop range in the Timeline and tap \"+ Region from Loop\"."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(items = regions, key = { "r_${it.enumIndex}_${it.id}_${it.startSeconds}" }) { region ->
                                val isActive = currentPositionSeconds >= region.startSeconds &&
                                    currentPositionSeconds <= region.endSeconds
                                val rangeText = "${AudioMath.formatTransportTime(region.startSeconds)} \u2013 ${AudioMath.formatTransportTime(region.endSeconds)}"
                                NavigationListItem(
                                    colorArgb = region.colorArgb,
                                    idLabel = "R${region.id}",
                                    name = region.name,
                                    timeLabel = rangeText,
                                    isActive = isActive,
                                    onClick = { onJumpToPosition(region.startSeconds) },
                                    onEdit = {
                                        editTarget = MarkerRegionEditTarget(
                                            enumIndex = region.enumIndex,
                                            isRegion = true,
                                            id = region.id,
                                            startSeconds = region.startSeconds,
                                            endSeconds = region.endSeconds,
                                            name = region.name,
                                            colorArgb = region.colorArgb
                                        )
                                    },
                                    onDelete = {
                                        onDeleteMarkerOrRegion(
                                            region.enumIndex,
                                            true,
                                            region.id,
                                            region.startSeconds,
                                            region.name
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showAddMarkerDialog) {
        AddMarkerDialog(
            currentPositionSeconds = currentPositionSeconds,
            onDismiss = { showAddMarkerDialog = false },
            onConfirm = { posOrNull, name, hexColor ->
                showAddMarkerDialog = false
                onAddMarkerDetails(posOrNull, name, hexColor)
            }
        )
    }

    if (showAddRegionDialog) {
        AddRegionFromLoopDialog(
            onDismiss = { showAddRegionDialog = false },
            onConfirm = { name, hexColor ->
                showAddRegionDialog = false
                onAddRegionFromLoop(name, hexColor)
            }
        )
    }

    editTarget?.let { target ->
        MarkerRegionEditDialog(
            target = target,
            onDismiss = { editTarget = null },
            onSave = { newName, hexColor ->
                editTarget = null
                onEditMarkerOrRegion(
                    target.enumIndex,
                    target.isRegion,
                    target.id,
                    target.startSeconds,
                    target.endSeconds,
                    newName,
                    hexColor
                )
            },
            onDelete = {
                editTarget = null
                onDeleteMarkerOrRegion(
                    target.enumIndex,
                    target.isRegion,
                    target.id,
                    target.startSeconds,
                    target.name
                )
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavigationListItem(
    colorArgb: Long?,
    idLabel: String,
    name: String,
    timeLabel: String,
    isActive: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val barColor = colorArgb?.let { Color(it) } ?: StudioColors.SoloActive
    val bgColor = if (isActive) StudioColors.SelectedAccent.copy(alpha = 0.14f) else StudioColors.ElevatedSurface
    val borderColor = if (isActive) StudioColors.SelectedAccent else StudioColors.Border

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onEdit
            )
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(48.dp)
                .background(barColor)
        )
        Spacer(modifier = Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.RecessedSlot)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text(
                text = idLabel,
                color = barColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = StudioColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = timeLabel,
                color = if (isActive) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit $name",
                tint = StudioColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete $name",
                tint = StudioColors.MuteActive.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddMarkerDialog(
    currentPositionSeconds: Double,
    onDismiss: () -> Unit,
    onConfirm: (positionSeconds: Double?, name: String, hexColorOrDefault: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var usePlayhead by remember { mutableStateOf(true) }
    var customTimeText by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", currentPositionSeconds))
    }
    var selectedHex by remember { mutableStateOf("DEFAULT") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        textContentColor = StudioColors.TextPrimary,
        title = {
            Text("Add Project Marker", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            ImmersiveWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Marker Name (Optional)") },
                    placeholder = { Text("e.g., Verse 1, Chorus, Solo") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.SelectedAccent,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MarkerPositionChip(
                        label = "At Playhead (${AudioMath.formatTransportTime(currentPositionSeconds)})",
                        selected = usePlayhead,
                        onClick = { usePlayhead = true },
                        modifier = Modifier.weight(1f)
                    )
                    MarkerPositionChip(
                        label = "Custom Time",
                        selected = !usePlayhead,
                        onClick = { usePlayhead = false },
                        modifier = Modifier.weight(0.7f)
                    )
                }

                if (!usePlayhead) {
                    OutlinedTextField(
                        value = customTimeText,
                        onValueChange = { customTimeText = it },
                        label = { Text("Position (seconds)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.SelectedAccent,
                            unfocusedBorderColor = StudioColors.Border,
                            focusedTextColor = StudioColors.TextPrimary,
                            unfocusedTextColor = StudioColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                MarkerColorSwatchPicker(
                    selectedHex = selectedHex,
                    onSelectHex = { selectedHex = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pos = if (usePlayhead) null else (customTimeText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: currentPositionSeconds)
                    onConfirm(pos, name.trim(), selectedHex)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.SelectedAccent,
                    contentColor = Color(0xFF001F24)
                )
            ) {
                Text("Add Marker", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun AddRegionFromLoopDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, hexColorOrDefault: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf("#43A047") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        textContentColor = StudioColors.TextPrimary,
        title = {
            Text("Add Region from Loop", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            ImmersiveWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Region Name") },
                    placeholder = { Text("e.g., Chorus, Bridge, Guitar Solo") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.PlayActive,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                MarkerColorSwatchPicker(
                    selectedHex = selectedHex,
                    onSelectHex = { selectedHex = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), selectedHex) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.PlayActive,
                    contentColor = Color(0xFF001F12)
                )
            ) {
                Text("Create Region", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioColors.TextSecondary)
            }
        }
    )
}

@Composable
fun MarkerRegionEditDialog(
    target: MarkerRegionEditTarget,
    onDismiss: () -> Unit,
    onSave: (newName: String, hexColorOrDefault: String) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember(target) { mutableStateOf(target.name) }
    var selectedHex by remember(target) {
        val initial = target.colorArgb?.let {
            String.format(Locale.US, "#%06X", (it and 0xFFFFFFL).toInt())
        } ?: "KEEP"
        mutableStateOf(initial)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        textContentColor = StudioColors.TextPrimary,
        title = {
            Text(
                text = if (target.isRegion) "Edit Region R${target.id}" else "Edit Marker M${target.id}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            ImmersiveWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (target.isRegion) {
                        "${AudioMath.formatTransportTime(target.startSeconds)} \u2013 ${AudioMath.formatTransportTime(target.endSeconds)}"
                    } else {
                        "Position: ${AudioMath.formatTransportTime(target.startSeconds)}"
                    },
                    color = StudioColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.SelectedAccent,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                MarkerColorSwatchPicker(
                    selectedHex = selectedHex,
                    onSelectHex = { selectedHex = it }
                )

                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        tint = StudioColors.MuteActive,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (target.isRegion) "Delete Region" else "Delete Marker",
                        color = StudioColors.MuteActive,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), selectedHex) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.SelectedAccent,
                    contentColor = Color(0xFF001F24)
                )
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun MarkerPositionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) StudioColors.SelectedAccent.copy(alpha = 0.2f) else StudioColors.ElevatedSurface)
            .border(1.dp, if (selected) StudioColors.SelectedAccent else StudioColors.Border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarkerColorSwatchPicker(
    selectedHex: String,
    onSelectHex: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "COLOR",
                color = StudioColors.TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (selectedHex == "DEFAULT") StudioColors.SelectedAccent.copy(alpha = 0.2f) else StudioColors.ElevatedSurface)
                    .border(
                        1.dp,
                        if (selectedHex == "DEFAULT") StudioColors.SelectedAccent else StudioColors.Border,
                        RoundedCornerShape(5.dp)
                    )
                    .clickable { onSelectHex("DEFAULT") }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Reset Default",
                    color = if (selectedHex == "DEFAULT") StudioColors.SelectedAccent else StudioColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioPresetColors.PRESETS.forEach { (hex, argb) ->
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else StudioColors.Border,
                            shape = CircleShape
                        )
                        .clickable { onSelectHex(hex) }
                )
            }
        }
    }
}

@Composable
private fun EmptyNavigationMessage(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.RecessedSlot)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = StudioColors.TextMuted,
            fontSize = 12.5.sp
        )
    }
}
