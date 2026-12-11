package com.reamix.remote.ui.mixer

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reamix.remote.data.model.BridgeState
import com.reamix.remote.data.model.InstalledFxItem
import com.reamix.remote.data.model.InstalledFxPage
import com.reamix.remote.data.model.PluginNameSanitizer
import com.reamix.remote.data.model.StudioPresetColors
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.consoleEdgePadding
import com.reamix.remote.ui.theme.recessedGlassBezel
import java.util.Locale

/**
 * Analog Studio Rack Installed Plugin (FX) Browser:
 * - Automatically enumerates every installed VST3, VST, CLAP, AU, JSFX, and LV2 plugin on the REAPER PC
 *   via `ReaMix_Bridge.lua` v2.7 (`LIST_INSTALLED_FX`).
 * - Instant debounced search bar, dynamic format chips + Favorites & Recent tabs, colored format badges,
 *   vendor subtitles, one-tap loading, pagination, and Stock REAPER + manual fallback when offline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstalledPluginBrowserSheet(
    trackName: String,
    bridgeState: BridgeState,
    installedFxPage: InstalledFxPage?,
    installedFxItems: List<InstalledFxItem>,
    searchQuery: String,
    selectedFormatFilter: String,
    isLoading: Boolean,
    errorMessage: String?,
    favoritePlugins: List<String>,
    recentPlugins: List<InstalledFxItem>,
    hapticEnabled: Boolean,
    onDismiss: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFormatFilter: (String) -> Unit,
    onRefreshCatalog: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectPlugin: (ident: String, displayName: String, format: String, vendor: String) -> Unit,
    onToggleFavorite: (pluginKey: String) -> Unit,
    onOpenBridgeGuide: () -> Unit
) {
    val view = LocalView.current
    val trimmedQuery = searchQuery.trim()
    val favoritesSet = remember(favoritePlugins) {
        favoritePlugins.map { it.lowercase(Locale.US) }.toHashSet()
    }

    fun tapHaptic(action: () -> Unit) {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        action()
    }

    val dynamicFormats = remember(installedFxPage?.formats) {
        val reported = installedFxPage?.formats.orEmpty()
        if (reported.isNotEmpty()) reported else listOf("VST3", "VST", "JS", "CLAP", "AU")
    }

    val displayedItems: List<InstalledFxItem> = remember(
        selectedFormatFilter,
        installedFxItems,
        favoritePlugins,
        recentPlugins,
        trimmedQuery
    ) {
        when (selectedFormatFilter.uppercase(Locale.US)) {
            "FAVORITES" -> {
                val knownByIdent = (installedFxItems + recentPlugins)
                    .associateBy { it.id.lowercase(Locale.US) }
                val knownByName = (installedFxItems + recentPlugins)
                    .associateBy { it.name.lowercase(Locale.US) }
                favoritePlugins.map { fav ->
                    val lc = fav.lowercase(Locale.US)
                    knownByIdent[lc] ?: knownByName[lc] ?: run {
                        val cleaned = PluginNameSanitizer.parsePluginMeta(fav)
                        InstalledFxItem(
                            id = fav,
                            name = cleaned.displayName.ifBlank { fav },
                            vendor = cleaned.vendor,
                            format = cleaned.format ?: inferFormatFromIdent(fav)
                        )
                    }
                }.filter { item ->
                    trimmedQuery.isEmpty() ||
                        item.name.contains(trimmedQuery, ignoreCase = true) ||
                        item.vendor.contains(trimmedQuery, ignoreCase = true)
                }
            }
            "RECENT" -> {
                recentPlugins.filter { item ->
                    trimmedQuery.isEmpty() ||
                        item.name.contains(trimmedQuery, ignoreCase = true) ||
                        item.vendor.contains(trimmedQuery, ignoreCase = true)
                }
            }
            else -> installedFxItems
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        ImmersiveWindowEffect()
        Surface(
            color = StudioColors.Background,
            contentColor = StudioColors.TextPrimary,
            modifier = Modifier
                .fillMaxSize()
                .consoleEdgePadding(includeIme = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Brushed-Aluminum Rack Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .brushedAluminumSurface(cornerRadius = 7.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RackHexScrew(size = 7.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Extension,
                        contentDescription = null,
                        tint = StudioColors.PlayActive,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "INSTALLED PLUGIN RACK",
                            color = StudioColors.LedAmber,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Target: $trackName",
                            color = StudioColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { tapHaptic(onRefreshCatalog) },
                        enabled = !isLoading,
                        modifier = Modifier.size(36.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = StudioColors.SelectedAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Installed Plugin Catalog",
                                tint = StudioColors.SelectedAccent
                            )
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Plugin Browser",
                            tint = StudioColors.TextPrimary
                        )
                    }
                    RackHexScrew(size = 7.dp)
                }

                // 2. Recessed Search Input Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .recessedGlassBezel(cornerRadius = 7.dp, borderColor = StudioColors.Border)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search Plugins",
                        tint = StudioColors.LedAmber,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search plugins by name, vendor, or format (e.g. Pro-Q, FabFilter, ReaComp)...",
                                color = StudioColors.TextMuted,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = StudioColors.TextPrimary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            ),
                            cursorBrush = SolidColor(StudioColors.LedAmber),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear Search",
                            tint = StudioColors.TextSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onSearchQueryChange("") }
                        )
                    }
                }

                // 3. Filter Chip Row: All, Favorites, Recent, + Dynamic PC Formats (VST3, VST, CLAP, JS, AU...)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterRackChip(
                        label = "All",
                        selected = selectedFormatFilter.equals("ALL", ignoreCase = true),
                        accentColor = StudioColors.SelectedAccent,
                        onClick = { tapHaptic { onSelectFormatFilter("ALL") } }
                    )
                    FilterRackChip(
                        label = "Favorites (${favoritePlugins.size})",
                        selected = selectedFormatFilter.equals("FAVORITES", ignoreCase = true),
                        accentColor = StudioColors.SoloActive,
                        onClick = { tapHaptic { onSelectFormatFilter("FAVORITES") } }
                    )
                    FilterRackChip(
                        label = "Recent (${recentPlugins.size})",
                        selected = selectedFormatFilter.equals("RECENT", ignoreCase = true),
                        accentColor = StudioColors.PlayActive,
                        onClick = { tapHaptic { onSelectFormatFilter("RECENT") } }
                    )
                    dynamicFormats.forEach { fmt ->
                        FilterRackChip(
                            label = fmt,
                            selected = selectedFormatFilter.equals(fmt, ignoreCase = true),
                            accentColor = formatBadgeColor(fmt),
                            onClick = { tapHaptic { onSelectFormatFilter(fmt) } }
                        )
                    }
                }

                // 4. Bridge Offline / Outdated Warning Banner
                if (!bridgeState.isOnline || bridgeState.isOutdated) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioColors.SoloActive.copy(alpha = 0.14f))
                            .border(1.dp, StudioColors.SoloActive.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                            .clickable(onClick = onOpenBridgeGuide)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = StudioColors.SoloActive,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (!bridgeState.isOnline) {
                                "ReaMix_Bridge.lua is offline. Tap to set up v2.8 for full automatic plugin discovery."
                            } else {
                                "Bridge v${bridgeState.version ?: "legacy"} detected. Update ReaMix_Bridge.lua to v2.8 to auto-scan installed plugins."
                            },
                            color = StudioColors.SoloActive,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 5. Count & Telemetry Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val countSummary = when (selectedFormatFilter.uppercase(Locale.US)) {
                        "FAVORITES" -> "${displayedItems.size} favorite plugins"
                        "RECENT" -> "${displayedItems.size} recently loaded plugins"
                        else -> {
                            val page = installedFxPage
                            if (page != null) {
                                if (trimmedQuery.isNotEmpty() || !selectedFormatFilter.equals("ALL", ignoreCase = true)) {
                                    "Showing ${displayedItems.size} of ${page.total} matching (${page.catalogTotal} total)"
                                } else {
                                    "Showing ${displayedItems.size} of ${page.catalogTotal} installed plugins"
                                }
                            } else if (isLoading) {
                                "Scanning installed plugins in REAPER..."
                            } else {
                                "Stock REAPER & manual quick-load"
                            }
                        }
                    }
                    Text(
                        text = countSummary,
                        color = StudioColors.TextSecondary,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )

                    if (trimmedQuery.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.PlayActive.copy(alpha = 0.18f))
                                .border(1.dp, StudioColors.PlayActive.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                                .clickable {
                                    tapHaptic {
                                        onSelectPlugin(trimmedQuery, trimmedQuery, inferFormatFromIdent(trimmedQuery), "")
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = StudioColors.PlayActive,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Load \"$trimmedQuery\"",
                                color = StudioColors.PlayActive,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (errorMessage != null && selectedFormatFilter !in listOf("FAVORITES", "RECENT")) {
                    Text(
                        text = errorMessage,
                        color = StudioColors.MuteActive,
                        fontSize = 11.5.sp
                    )
                }

                // 6. Scrollable Catalog Rows + Fallback Stock REAPER Chips
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (displayedItems.isEmpty() && !isLoading) {
                        item(key = "empty_and_stock") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .brushedAluminumSurface(cornerRadius = 8.dp)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = when {
                                        selectedFormatFilter == "FAVORITES" ->
                                            "No favorite plugins yet. Tap the Star icon on any plugin row to pin it here."
                                        selectedFormatFilter == "RECENT" ->
                                            "No recently loaded plugins yet. Plugins you load will appear here automatically."
                                        trimmedQuery.isNotEmpty() ->
                                            "No installed plugins matched \"$trimmedQuery\". Tap \"Load \\\"$trimmedQuery\\\"\" above to try loading by partial name."
                                        else ->
                                            "Quick-Load Stock REAPER Plugins:"
                                    },
                                    color = StudioColors.TextSecondary,
                                    fontSize = 12.sp
                                )

                                if (selectedFormatFilter !in listOf("FAVORITES", "RECENT")) {
                                    HorizontalDivider(color = StudioColors.Border)
                                    Text(
                                        text = "STOCK REAPER FX",
                                        color = StudioColors.LedAmber,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StudioPresetColors.STOCK_REAPER_FX.forEach { fxName ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(StudioColors.PlayActive.copy(alpha = 0.14f))
                                                    .border(1.dp, StudioColors.PlayActive.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        tapHaptic {
                                                            onSelectPlugin(fxName, fxName, "VST", "Cockos")
                                                            onDismiss()
                                                        }
                                                    }
                                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = fxName,
                                                    color = StudioColors.TextPrimary,
                                                    fontSize = 11.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = displayedItems,
                            key = { "${selectedFormatFilter}_${it.id}_${it.name}" }
                        ) { item ->
                            val isFav = favoritesSet.contains(item.id.lowercase(Locale.US)) ||
                                favoritesSet.contains(item.name.lowercase(Locale.US))
                            InstalledPluginRackRow(
                                item = item,
                                isFavorite = isFav,
                                isRecentTab = selectedFormatFilter == "RECENT",
                                onClick = {
                                    tapHaptic {
                                        onSelectPlugin(item.id, item.name, item.format, item.vendor)
                                        onDismiss()
                                    }
                                },
                                onToggleFavorite = {
                                    tapHaptic {
                                        val key = if (favoritesSet.contains(item.name.lowercase(Locale.US)) &&
                                            !favoritesSet.contains(item.id.lowercase(Locale.US))
                                        ) {
                                            item.name
                                        } else {
                                            item.id
                                        }
                                        onToggleFavorite(key)
                                    }
                                }
                            )
                        }

                        if (selectedFormatFilter !in listOf("FAVORITES", "RECENT") &&
                            installedFxPage?.hasMore == true
                        ) {
                            item(key = "load_more_fx") {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = if (isLoading) {
                                            "Loading more plugins..."
                                        } else {
                                            "Load More Plugins (${displayedItems.size} / ${installedFxPage.total})"
                                        },
                                        color = StudioColors.SelectedAccent,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledPluginRackRow(
    item: InstalledFxItem,
    isFavorite: Boolean,
    isRecentTab: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val badgeColor = formatBadgeColor(item.format)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .brushedAluminumSurface(
                cornerRadius = 7.dp,
                topColor = Color(0xFF282C33),
                midColor = StudioColors.ElevatedSurface,
                bottomColor = StudioColors.ChannelStrip
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Colored Format Badge Pill
        Box(
            modifier = Modifier
                .width(46.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(badgeColor.copy(alpha = 0.18f))
                .border(1.dp, badgeColor.copy(alpha = 0.68f), RoundedCornerShape(4.dp))
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = item.format.uppercase(Locale.US).take(5),
                color = badgeColor,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = StudioColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.vendor.isNotBlank()) {
                Text(
                    text = item.vendor,
                    color = StudioColors.TextSecondary,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isRecentTab) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = StudioColors.TextMuted,
                modifier = Modifier.size(15.dp)
            )
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                tint = if (isFavorite) StudioColors.SoloActive else StudioColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FilterRackChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (selected) accentColor.copy(alpha = 0.22f) else StudioColors.ElevatedSurface
            )
            .border(
                width = if (selected) 1.3.dp else 1.dp,
                color = if (selected) accentColor else StudioColors.Border,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accentColor else StudioColors.TextSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

private fun formatBadgeColor(format: String): Color = when (format.uppercase(Locale.US)) {
    "VST3", "VST3I" -> Color(0xFF29B6F6) // Cyan
    "VST", "VSTI" -> Color(0xFFFFB300)   // Amber
    "JS", "JSFX" -> Color(0xFF00E676)    // Emerald Green
    "CLAP", "CLAPI" -> Color(0xFFCE93D8) // Purple
    "AU", "AUI" -> Color(0xFFFF7043)     // Coral
    "LV2", "LV2I" -> Color(0xFF64FFDA)   // Mint
    else -> StudioColors.TextSecondary
}

private fun inferFormatFromIdent(ident: String): String {
    val upper = ident.uppercase(Locale.US)
    return when {
        upper.startsWith("VST3") -> "VST3"
        upper.startsWith("VST") -> "VST"
        upper.startsWith("CLAP") -> "CLAP"
        upper.startsWith("JS:") -> "JS"
        upper.startsWith("AU") -> "AU"
        upper.startsWith("LV2") -> "LV2"
        else -> "FX"
    }
}
