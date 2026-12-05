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
import io.github.yojuna.newsfeed.SOURCES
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

private val names = SOURCES.associate { it.id to it.name }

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
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val visible = state.snapshot.items.filter { it.sourceId in state.enabled }
    val shown = if (filter == null) visible else visible.filter { it.sourceId == filter }
    val listState = rememberLazyListState()
    // Jump back to the newest article after each refresh.
    LaunchedEffect(state.snapshot.updatedAt, filter) { listState.scrollToItem(0) }

    Scaffold(
        topBar = {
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
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item { StatusLine(state, onSources) }
                item {
                    val present = SOURCES.filter { s -> visible.any { it.sourceId == s.id } }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item { FilterChip(filter == null, { filter = null }, { Text("All") }) }
                        items(present, key = { it.id }) { s ->
                            FilterChip(filter == s.id, { filter = if (filter == s.id) null else s.id }, { Text(s.name) })
                        }
                    }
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
                    ArticleRow(item, read = item.link in state.read) {
                        onOpen(item.link)
                        openArticle(context, item.link)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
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
private fun ArticleRow(item: Item, read: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .alpha(if (read) 0.5f else 1f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                names[item.sourceId] ?: item.sourceId,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                " · ${ago(item.time)}",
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
            SOURCES.groupBy { it.group }.forEach { (group, sources) ->
                item(key = "g-$group") {
                    Text(
                        group,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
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
