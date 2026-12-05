package io.github.yojuna.newsfeed.ui

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.yojuna.newsfeed.FeedViewModel
import io.github.yojuna.newsfeed.Item
import io.github.yojuna.newsfeed.REGION_ORDER
import io.github.yojuna.newsfeed.Source
import io.github.yojuna.newsfeed.SourceType
import io.github.yojuna.newsfeed.UiState
import io.github.yojuna.newsfeed.openArticle

private val Dark = darkColorScheme(
    primary = Color(0xFFF2B84B),
    onPrimary = Color(0xFF3A2800),
    background = Color(0xFF12161F),
    surface = Color(0xFF12161F),
    surfaceVariant = Color(0xFF1F2533),
)
private val Light = lightColorScheme(
    primary = Color(0xFF8A5A00),
    onPrimary = Color.White,
    surfaceVariant = Color(0xFFF1ECE2),
)
private val Failed = Color(0xFFD0453B)

@Composable
fun App(vm: FeedViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showSources by rememberSaveable { mutableStateOf(false) }
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light) {
        if (showSources) {
            BackHandler { showSources = false }
            SourcesScreen(state, onBack = { showSources = false }, onToggle = vm::setEnabled)
        } else {
            FeedScreen(state, onRefresh = vm::refresh, onSources = { showSources = true }, onOpen = vm::markRead)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedScreen(state: UiState, onRefresh: () -> Unit, onSources: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    // Three filters, narrowing in turn: type (tabs), region, then a single source.
    var type by rememberSaveable { mutableStateOf<SourceType?>(null) }
    var region by rememberSaveable { mutableStateOf<String?>(null) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    val byId = remember(state.sources) { state.sources.associateBy { it.id } }

    val enabled = state.snapshot.items.filter { it.sourceId in state.enabled }
    val ofType = enabled.filter { type == null || byId[it.sourceId]?.type == type }
    val regions = ofType.mapNotNull { byId[it.sourceId]?.region }.distinct()
        .sortedBy { REGION_ORDER.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    val ofRegion = ofType.filter { region == null || byId[it.sourceId]?.region == region }
    val present = state.sources.filter { s -> ofRegion.any { it.sourceId == s.id } }
    val shown = ofRegion.filter { source == null || it.sourceId == source }

    val listState = rememberLazyListState()
    // Jump back to the newest article after each refresh or filter change.
    LaunchedEffect(state.snapshot.updatedAt, type, region, source) { listState.scrollToItem(0) }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Newsfeed") },
                    actions = {
                        IconButton(onClick = onRefresh, enabled = !state.refreshing) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                        IconButton(onClick = onSources) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Sources")
                        }
                    },
                )
                val tabs = listOf<SourceType?>(null) + SourceType.entries
                PrimaryTabRow(selectedTabIndex = tabs.indexOf(type)) {
                    tabs.forEach { t ->
                        Tab(
                            selected = type == t,
                            onClick = { type = t; region = null; source = null },
                            text = { Text(t?.label ?: "All") },
                        )
                    }
                }
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item { StatusLine(state, onSources) }
                if (regions.size > 1) {
                    item {
                        ChipRow(
                            options = regions.map { it to it },
                            selected = region,
                            allLabel = "All regions",
                            onSelect = { region = it; source = null },
                        )
                    }
                }
                item {
                    ChipRow(
                        options = present.map { it.id to it.name },
                        selected = source,
                        allLabel = "All sources",
                        onSelect = { source = it },
                    )
                }
                if (shown.isEmpty() && !state.refreshing) {
                    item {
                        Text(
                            "Nothing here yet. Pull down to refresh.",
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(shown, key = { it.link }) { item ->
                    ArticleRow(item, byId[item.sourceId], showType = type == null, read = item.link in state.read) {
                        onOpen(item.link)
                        openArticle(context, item.link)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}

/** A scrolling row of filter chips with an "all" chip first; tapping the selected chip clears it. */
@Composable
private fun ChipRow(
    options: List<Pair<String, String>>,
    selected: String?,
    allLabel: String,
    onSelect: (String?) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { FilterChip(selected == null, { onSelect(null) }, { Text(allLabel) }) }
        items(options, key = { it.first }) { (key, label) ->
            FilterChip(selected == key, { onSelect(if (selected == key) null else key) }, { Text(label) })
        }
    }
}

@Composable
private fun StatusLine(state: UiState, onSources: () -> Unit) {
    val s = state.snapshot
    val text = when {
        state.refreshing && s.updatedAt == 0L -> "Fetching feeds…"
        s.updatedAt == 0L -> "Not refreshed yet"
        else -> {
            val enabledFailed = s.failed.count { it in state.enabled }
            val age = ago(s.updatedAt)
            (if (age == "now") "Updated just now" else "Updated $age ago") +
                if (enabledFailed > 0) " · $enabledFailed source${if (enabledFailed > 1) "s" else ""} failed" else ""
        }
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSources).padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun ArticleRow(item: Item, source: Source?, showType: Boolean, read: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .alpha(if (read) 0.5f else 1f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                source?.name ?: item.sourceId,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            // On the All tab, mark what isn't news reporting.
            val tag = source?.type?.takeIf { showType && it != SourceType.NEWS }?.label
            Text(
                listOfNotNull(tag, ago(item.time)).joinToString(" · ", prefix = " · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            item.title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcesScreen(state: UiState, onBack: () -> Unit, onToggle: (String, Boolean) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sources") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            val regionRank = { r: String -> REGION_ORDER.indexOf(r).let { if (it < 0) Int.MAX_VALUE else it } }
            SourceType.entries.forEach { type ->
                val ofType = state.sources.filter { it.type == type }
                val onCount = ofType.count { it.id in state.enabled }
                item(key = "t-$type") {
                    Text(
                        "${type.label} · $onCount of ${ofType.size} on",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp),
                    )
                }
                ofType.groupBy { it.region }.toSortedMap(compareBy(regionRank).thenBy { it }).forEach { (region, sources) ->
                    item(key = "r-$type-$region") {
                        Text(
                            region,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp),
                        )
                    }
                    items(sources, key = { it.id }) { s ->
                        val on = s.id in state.enabled
                        val status = state.snapshot.status[s.id]
                        val failed = s.id in state.snapshot.failed
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(s.id, !on) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.bodyLarge)
                                val detail = listOfNotNull(s.note, status?.takeIf { on }).joinToString(" · ")
                                if (detail.isNotEmpty()) {
                                    Text(
                                        detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (failed && on) Failed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(checked = on, onCheckedChange = { onToggle(s.id, it) })
                        }
                    }
                }
            }
            item {
                Text(
                    "Changes apply on the next refresh.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

private fun ago(time: Long): String {
    val d = (System.currentTimeMillis() - time).coerceAtLeast(0)
    return when {
        d < DateUtils.MINUTE_IN_MILLIS -> "now"
        d < DateUtils.HOUR_IN_MILLIS -> "${d / DateUtils.MINUTE_IN_MILLIS}m"
        d < DateUtils.DAY_IN_MILLIS -> "${d / DateUtils.HOUR_IN_MILLIS}h"
        else -> "${d / DateUtils.DAY_IN_MILLIS}d"
    }
}
