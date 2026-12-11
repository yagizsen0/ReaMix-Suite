package com.reamix.remote.ui.mixer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.StudioPresetColors
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.StudioColors
import java.util.Locale

object BridgeScriptHelper {
    const val ASSET_FILE_NAME = "ReaMix_Bridge.lua"

    fun loadBridgeScript(context: Context): String = runCatching {
        context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
    }.getOrElse {
        "-- Unable to load $ASSET_FILE_NAME from app assets."
    }

    fun copyBridgeScriptToClipboard(context: Context): Boolean {
        val script = loadBridgeScript(context)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(ASSET_FILE_NAME, script))
        return true
    }

    fun shareBridgeScript(context: Context) {
        val script = loadBridgeScript(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, ASSET_FILE_NAME)
            putExtra(Intent.EXTRA_TEXT, script)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Export $ASSET_FILE_NAME"))
    }
}

@Composable
private fun studioFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = StudioColors.SelectedAccent,
    unfocusedBorderColor = StudioColors.Border,
    focusedTextColor = StudioColors.TextPrimary,
    unfocusedTextColor = StudioColors.TextPrimary,
    focusedLabelColor = StudioColors.SelectedAccent,
    unfocusedLabelColor = StudioColors.TextSecondary,
    cursorColor = StudioColors.SelectedAccent
)

/**
 * Dialog for creating a new track at the end of the project with optional name and color swatch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddTrackDialog(
    isBridgeOnline: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, colorHex: String?) -> Unit
) {
    var trackName by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        textContentColor = StudioColors.TextPrimary,
        title = {
            ImmersiveWindowEffect()
            Text(
                text = "Add New Track",
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = trackName,
                    onValueChange = { trackName = it },
                    label = { Text("Track Name (Optional)") },
                    placeholder = { Text("e.g., Lead Vocal, Synth Pad") },
                    singleLine = true,
                    colors = studioFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "TRACK COLOR (OPTIONAL)",
                    color = StudioColors.TextSecondary,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Default / none swatch
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(StudioColors.ElevatedSurface)
                            .border(
                                width = if (selectedHex == null) 2.dp else 1.dp,
                                color = if (selectedHex == null) StudioColors.SelectedAccent else StudioColors.Border,
                                shape = CircleShape
                            )
                            .clickable { selectedHex = null },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "—",
                            color = StudioColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    StudioPresetColors.PRESETS.forEach { (hex, argb) ->
                        val isPicked = selectedHex == hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (isPicked) 2.5.dp else 1.dp,
                                    color = if (isPicked) Color.White else Color.Black.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .clickable { selectedHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPicked) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (!isBridgeOnline) {
                    Text(
                        text = "Basic WebRC Mode: Track will be created via native action 40702. Run ReaMix_Bridge.lua in REAPER to auto-apply custom names and colors.",
                        color = StudioColors.SoloActive,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(trackName, selectedHex) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.SelectedAccent,
                    contentColor = Color(0xFF001F24)
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Create", fontWeight = FontWeight.Bold)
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
fun DeleteTrackConfirmDialog(
    track: ReaperTrack,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        textContentColor = StudioColors.TextPrimary,
        title = {
            ImmersiveWindowEffect()
            Text(
                text = "Delete Track #${track.index}?",
                color = StudioColors.MuteActive,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Text(
                text = "Are you sure you want to delete Track #${track.index} (\"${track.name}\") from your REAPER project? You can undo this action from the transport bar.",
                color = StudioColors.TextPrimary,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.MuteActive,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Delete Track", fontWeight = FontWeight.Bold)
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
fun QuickRenameTrackDialog(
    track: ReaperTrack,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember(track.index) { mutableStateOf(track.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        title = {
            ImmersiveWindowEffect()
            Text("Rename Track #${track.index}", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Track Name") },
                singleLine = true,
                colors = studioFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(name) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.SelectedAccent,
                    contentColor = Color(0xFF001F24)
                ),
                shape = RoundedCornerShape(8.dp)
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

/**
 * Reusable Track Color picker section: 16 studio preset swatches + custom HSV/RGB picker +
 * Random Color + Reset to Default.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackColorPickerSection(
    currentColorArgb: Long?,
    isBridgeOnline: Boolean,
    onSelectHexColor: (String) -> Unit,
    onRandomColor: () -> Unit,
    onResetDefaultColor: () -> Unit
) {
    var showCustomPicker by remember { mutableStateOf(false) }

    // Derive initial HSV from currentColorArgb
    val initialHsv = remember(currentColorArgb) {
        val hsv = FloatArray(3)
        if (currentColorArgb != null) {
            android.graphics.Color.colorToHSV(currentColorArgb.toInt(), hsv)
        } else {
            hsv[0] = 190f
            hsv[1] = 0.85f
            hsv[2] = 0.90f
        }
        hsv
    }
    var hue by remember(currentColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(currentColorArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(currentColorArgb) { mutableFloatStateOf(initialHsv[2]) }

    val customColorInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
    val customHex = String.format(Locale.US, "#%06X", customColorInt and 0xFFFFFF)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 16 Studio Preset Swatches
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioPresetColors.PRESETS.forEach { (hex, argb) ->
                val isCurrent = currentColorArgb != null && (currentColorArgb and 0xFFFFFFL) == (argb and 0xFFFFFFL)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isCurrent) 2.5.dp else 1.dp,
                            color = if (isCurrent) Color.White else Color.Black.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .clickable { onSelectHexColor(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrent) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected color",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Action row: Custom RGB/HSV toggle + Random + Default
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { showCustomPicker = !showCustomPicker },
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (showCustomPicker) "Hide Custom" else "Custom RGB",
                    color = StudioColors.SelectedAccent,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = onRandomColor,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = null,
                    tint = StudioColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Random", color = StudioColors.TextPrimary, fontSize = 11.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = onResetDefaultColor,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.weight(0.95f)
            ) {
                Text("Default", color = StudioColors.TextSecondary, fontSize = 11.sp, maxLines = 1)
            }
        }

        // Custom HSV/RGB color picker panel
        if (showCustomPicker) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.ChannelStrip)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(customColorInt))
                                .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = customHex,
                            color = StudioColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = { onSelectHexColor(customHex) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.SelectedAccent,
                            contentColor = Color(0xFF001F24)
                        ),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text("Apply Color", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                ColorChannelSlider("HUE", hue, 0f..360f, Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))) {
                    hue = it
                }
                ColorChannelSlider("SAT", sat, 0f..1f, Color(customColorInt)) {
                    sat = it
                }
                ColorChannelSlider("VAL", value, 0.1f..1f, Color(customColorInt)) {
                    value = it
                }
            }
        }

        if (!isBridgeOnline) {
            Text(
                text = "Random & Default work natively. Exact swatch/RGB colors use ReaMix_Bridge.lua.",
                color = StudioColors.TextMuted,
                fontSize = 10.5.sp
            )
        }
    }
}

@Composable
private fun ColorChannelSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    tint: Color,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = StudioColors.TextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(34.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint,
                inactiveTrackColor = StudioColors.RecessedSlot
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun QuickColorDialog(
    track: ReaperTrack,
    isBridgeOnline: Boolean,
    onDismiss: () -> Unit,
    onSelectHexColor: (String) -> Unit,
    onRandomColor: () -> Unit,
    onResetDefaultColor: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        title = {
            ImmersiveWindowEffect()
            Text("Track #${track.index} Color", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                TrackColorPickerSection(
                    currentColorArgb = track.colorArgb,
                    isBridgeOnline = isBridgeOnline,
                    onSelectHexColor = {
                        onSelectHexColor(it)
                        onDismiss()
                    },
                    onRandomColor = {
                        onRandomColor()
                        onDismiss()
                    },
                    onResetDefaultColor = {
                        onResetDefaultColor()
                        onDismiss()
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = StudioColors.SelectedAccent)
            }
        }
    )
}

/**
 * Dialog for adding VST/VST3/CLAP/AU/JSFX plugins to a track with:
 * - Free-text search/plugin name input
 * - One-tap Stock REAPER FX chips
 * - Persistent user-editable Favorite Plugins list
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddPluginDialog(
    trackName: String,
    favoritePlugins: List<String>,
    isBridgeOnline: Boolean,
    onDismiss: () -> Unit,
    onAddPlugin: (String) -> Unit,
    onAddFavorite: (String) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onOpenBridgeGuide: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val isAlreadyFavorite = trimmed.isNotEmpty() && favoritePlugins.any { it.equals(trimmed, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        title = {
            ImmersiveWindowEffect()
            Column {
                Text("Add Plugin (FX)", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text(
                    text = "Target: $trackName",
                    color = StudioColors.TextSecondary,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isBridgeOnline) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.SoloActive.copy(alpha = 0.14f))
                            .border(1.dp, StudioColors.SoloActive.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenBridgeGuide)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ReaMix_Bridge.lua is required to load plugins. Tap here for 3-step setup.",
                            color = StudioColors.SoloActive,
                            fontSize = 11.5.sp
                        )
                    }
                }

                // Plugin name search/entry field + Save Favorite star button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Plugin Name (VST, VST3, CLAP, AU, JS)") },
                        placeholder = { Text("e.g., ReaEQ, Pro-Q 3, Serum") },
                        singleLine = true,
                        colors = studioFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = trimmed.isNotEmpty(),
                        onClick = {
                            if (isAlreadyFavorite) onRemoveFavorite(trimmed) else onAddFavorite(trimmed)
                        }
                    ) {
                        Icon(
                            imageVector = if (isAlreadyFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Toggle Favorite Plugin",
                            tint = if (isAlreadyFavorite) StudioColors.SoloActive else StudioColors.TextSecondary
                        )
                    }
                }

                // Stock REAPER FX Chips
                Text(
                    text = "STOCK REAPER FX",
                    color = StudioColors.TextSecondary,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioPresetColors.STOCK_REAPER_FX.forEach { fxName ->
                        PluginChip(
                            label = fxName,
                            accentColor = StudioColors.PlayActive,
                            onClick = {
                                onAddPlugin(fxName)
                                onDismiss()
                            }
                        )
                    }
                }

                HorizontalDivider(color = StudioColors.Border)

                // User-editable Favorite Plugins
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FAVORITE PLUGINS",
                        color = StudioColors.TextSecondary,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    if (trimmed.isNotEmpty() && !isAlreadyFavorite) {
                        Text(
                            text = "+ Save \"$trimmed\"",
                            color = StudioColors.SoloActive,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onAddFavorite(trimmed) }
                        )
                    }
                }

                if (favoritePlugins.isEmpty()) {
                    Text(
                        text = "Type a plugin name above and tap the Star icon to save favorites for instant one-tap loading.",
                        color = StudioColors.TextMuted,
                        fontSize = 11.5.sp
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        favoritePlugins.forEach { fav ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StudioColors.SoloActive.copy(alpha = 0.14f))
                                    .border(1.dp, StudioColors.SoloActive.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .clickable {
                                        onAddPlugin(fav)
                                        onDismiss()
                                    }
                                    .padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = fav,
                                    color = StudioColors.TextPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove favorite",
                                    tint = StudioColors.TextSecondary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveFavorite(fav) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = trimmed.isNotEmpty(),
                onClick = {
                    onAddPlugin(trimmed)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.SelectedAccent,
                    contentColor = Color(0xFF001F24)
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Plugin", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = StudioColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun PluginChip(
    label: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accentColor.copy(alpha = 0.14f))
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = StudioColors.TextPrimary,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * 3-step ReaMix_Bridge.lua Companion Script Setup Dialog with View, Copy, and Share/Export actions.
 */
@Composable
fun BridgeSetupDialog(
    isBridgeOnline: Boolean,
    onDismiss: () -> Unit,
    onCopiedMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showCodePreview by remember { mutableStateOf(false) }
    val scriptText = remember { BridgeScriptHelper.loadBridgeScript(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        title = {
            ImmersiveWindowEffect()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("ReaMix Bridge Script", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isBridgeOnline) StudioColors.Connected.copy(alpha = 0.2f)
                            else StudioColors.SoloActive.copy(alpha = 0.2f)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isBridgeOnline) "ACTIVE" else "INACTIVE",
                        color = if (isBridgeOnline) StudioColors.Connected else StudioColors.SoloActive,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ReaMix_Bridge.lua (v2.8) unlocks Universal Parametric EQ (ReaEQ + FabFilter Pro-Q 4/3, Kirchhoff, TDR Nova), Automatic Installed Plugin Browser, Track & Global Automation Modes, Audio/MIDI Track Input Selection, Arrangement Timeline, track renaming, exact OS-independent RGB track colors, and exact live BPM over your existing WebRC port.",
                    color = StudioColors.TextSecondary,
                    fontSize = 12.sp
                )

                BridgeStepItem("1", "Copy or export the updated ReaMix_Bridge.lua to your studio computer and save it in REAPER's Scripts folder (replacing any older version).")
                BridgeStepItem("2", "In REAPER, open Actions > Show action list... > New action... > Load ReaScript... and choose ReaMix_Bridge.lua.")
                BridgeStepItem("3", "Run \"Script: ReaMix_Bridge.lua\" (if updating from an older version, stop and restart the running instance). Status will automatically turn green.")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (BridgeScriptHelper.copyBridgeScriptToClipboard(context)) {
                                onCopiedMessage("Copied ReaMix_Bridge.lua to clipboard.")
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = StudioColors.SelectedAccent, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Lua", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { BridgeScriptHelper.shareBridgeScript(context) },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = StudioColors.SoloActive, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share / Export", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    }
                }

                Text(
                    text = if (showCodePreview) "Hide Script Source" else "View Script Source",
                    color = StudioColors.SelectedAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { showCodePreview = !showCodePreview }
                )

                if (showCodePreview) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioColors.RecessedSlot)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Text(
                            text = scriptText,
                            color = StudioColors.TextSecondary,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = StudioColors.SelectedAccent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun BridgeStepItem(num: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.SelectedAccent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = num,
                color = StudioColors.SelectedAccent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = StudioColors.TextPrimary,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
