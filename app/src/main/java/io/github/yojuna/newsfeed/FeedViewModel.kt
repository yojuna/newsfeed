package io.github.yojuna.newsfeed

import android.app.Application
import android.util.Log
import android.util.Xml
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val snapshot: Snapshot = Snapshot(),
    val enabled: Set<String> = emptySet(),
    val read: Set<String> = emptySet(),
    val refreshing: Boolean = false,
)

private const val LOG_TAG = "Newsfeed"
private const val PER_SOURCE = 40
private const val MAX_AGE_MS = 7L * 24 * 3600 * 1000

class FeedViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) { store.load() }
            _state.value = UiState(snapshot, store.enabled, store.read)
            // Only the very first launch refreshes on its own; after that it is pull-to-refresh.
            if (snapshot.updatedAt == 0L) refresh()
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val old = _state.value.snapshot
            val sources = SOURCES.filter { it.id in _state.value.enabled }
            val results = sources.map { src ->
                async(Dispatchers.IO) { src to fetchFeed(src) { Xml.newPullParser() } }
            }.awaitAll()

            val now = System.currentTimeMillis()
            // Undated articles keep the time they were first seen, so they don't jump to the top each refresh.
            val firstSeen = old.items.associate { it.link to it.time }
            val status = mutableMapOf<String, String>()
            val failed = mutableSetOf<String>()
            val items = mutableListOf<Item>()
            for ((src, result) in results) {
                when (result) {
                    is FetchResult.Ok -> {
                        status[src.id] = "${result.articles.size} articles"
                        items += result.articles.take(PER_SOURCE).map {
                            Item(src.id, it.title, it.link, it.published ?: firstSeen[it.link] ?: now, it.published != null)
                        }
                    }
                    is FetchResult.Failed -> {
                        status[src.id] = result.reason
                        failed += src.id
                        // Keep what this source had last time rather than letting it vanish.
                        items += old.items.filter { it.sourceId == src.id }
                    }
                }
                Log.i(LOG_TAG, "${src.id}: ${status[src.id]}")
            }
            val merged = items
                .filter { now - it.time < MAX_AGE_MS }
                .distinctBy { it.link }
                .sortedByDescending { it.time }
            val snapshot = Snapshot(merged, status, failed, now)
            // Forget read marks for articles no longer in the list, so the set stays small.
            val links = merged.map { it.link }.toSet()
            val read = _state.value.read.filter { it in links }.toSet()
            withContext(Dispatchers.IO) {
                store.save(snapshot)
                store.read = read
            }
            Log.i(LOG_TAG, "refresh done: ${merged.size} articles, ${failed.size} sources failed")
            _state.update { it.copy(snapshot = snapshot, read = read, refreshing = false) }
        }
    }

    fun markRead(link: String) {
        val read = _state.value.read + link
        store.read = read
        _state.update { it.copy(read = read) }
    }

    fun setEnabled(id: String, on: Boolean) {
        val enabled = if (on) _state.value.enabled + id else _state.value.enabled - id
        store.enabled = enabled
        _state.update { it.copy(enabled = enabled) }
    }
}
