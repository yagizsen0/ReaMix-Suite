package com.reamix.remote.ui.mixer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface

/**
 * Markers & Regions Navigation Bottom Sheet with two tabs (Markers / Regions),
 * live playback position highlighting, timestamp readouts (MM:SS.mmm), and "+ Add Marker Here".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkersRegionsSheet(
    markers: List<ReaperMarker>,
    regions: List<ReaperRegion>,
    currentPositionSeconds: Double,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onAddMarkerHere: () -> Unit,
    onJumpToPosition: (Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    // Highlight the most recently passed marker during playback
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

                Button(
                    onClick = onAddMarkerHere,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.SelectedAccent,
                        contentColor = Color(0xFF001F24)
                    ),
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Add Marker Here", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
                            message = "No markers in this REAPER project.\nTap \"Add Marker Here\" to drop a marker at the current playhead."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(items = markers, key = { "m_${it.id}_${it.positionSeconds}" }) { marker ->
                                val isActive = marker.id == activeMarkerId
                                NavigationListItem(
                                    colorArgb = marker.colorArgb,
                                    idLabel = "M${marker.id}",
                                    name = marker.name,
                                    timeLabel = AudioMath.formatTransportTime(marker.positionSeconds),
                                    isActive = isActive,
                                    onClick = { onJumpToPosition(marker.positionSeconds) }
                                )
                            }
                        }
                    }
                } else {
                    if (regions.isEmpty()) {
                        EmptyNavigationMessage(
                            message = "No regions in this REAPER project.\nCreate regions in REAPER to jump directly to song sections."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(items = regions, key = { "r_${it.id}_${it.startSeconds}" }) { region ->
                                val isActive = currentPositionSeconds >= region.startSeconds &&
                                    currentPositionSeconds <= region.endSeconds
                                val rangeText = "${AudioMath.formatTransportTime(region.startSeconds)} \u2013 ${AudioMath.formatTransportTime(region.endSeconds)}"
                                NavigationListItem(
                                    colorArgb = region.colorArgb,
                                    idLabel = "R${region.id}",
                                    name = region.name,
                                    timeLabel = rangeText,
                                    isActive = isActive,
                                    onClick = { onJumpToPosition(region.startSeconds) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun NavigationListItem(
    colorArgb: Long?,
    idLabel: String,
    name: String,
    timeLabel: String,
    isActive: Boolean,
    onClick: () -> Unit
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
            .clickable(onClick = onClick)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left REAPER Color Indicator Bar
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(48.dp)
                .background(barColor)
        )
        Spacer(modifier = Modifier.width(10.dp))

        // ID Badge
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.RecessedSlot)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text(
                text = idLabel,
                color = if (isActive) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = if (isActive) StudioColors.SelectedAccent else StudioColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = timeLabel,
                color = StudioColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        if (isActive) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioColors.PlayActive.copy(alpha = 0.2f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "NOW",
                    color = StudioColors.PlayActive,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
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
            .height(160.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = StudioColors.TextMuted,
            fontSize = 12.5.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
