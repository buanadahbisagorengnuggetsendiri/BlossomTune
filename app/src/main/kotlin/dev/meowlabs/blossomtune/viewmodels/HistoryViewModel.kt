// HistoryViewModel.kt

package dev.meowlabs.blossomtune.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.pages.HistoryPage
import dev.meowlabs.blossomtune.constants.HideVideoSongsKey
import dev.meowlabs.blossomtune.constants.HistorySource
import dev.meowlabs.blossomtune.db.MusicDatabase
import dev.meowlabs.blossomtune.db.entities.EventWithSong
import dev.meowlabs.blossomtune.utils.dataStore
import dev.meowlabs.blossomtune.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    val database: MusicDatabase,
) : ViewModel() {
    var historySource = MutableStateFlow(HistorySource.LOCAL)

    val historyPage = MutableStateFlow<HistoryPage?>(null)

    val events =
        context.dataStore.data
            .map { it[HideVideoSongsKey] ?: false }
            .distinctUntilChanged()
            .flatMapLatest { hideVideoSongs ->
                // all of it, not just the newest plays: the search, the totals and play all cover the whole history
                database
                    .events()
                    // one group per day, newest first, each headed by its own date
                    .map { events -> events.visibleHistory(hideVideoSongs) }
            // null until the first read, so a page can tell loading from never played
            }.flowOn(Dispatchers.Default).stateIn<Map<LocalDate, List<dev.meowlabs.blossomtune.db.entities.EventWithSong>>?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        fetchRemoteHistory()
    }

    fun fetchRemoteHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            YouTube.musicHistory().onSuccess {
                historyPage.value = it
            }.onFailure {
                reportException(it)
            }
        }
    }
}

/**
 * Plays grouped by day, newest first, one row per song per day. A play
 * whose song is gone is dropped, not crashed on: Room throws for a
 * non-null relation with no matching row, and Home collects recent plays
 * at launch, so one orphan play used to crash the launch.
 */
internal fun List<EventWithSong>.visibleHistory(
    hideVideoSongs: Boolean,
): Map<LocalDate, List<EventWithSong>> =
    filter { play -> play.song?.let { !hideVideoSongs || !it.song.isVideo } ?: false }
        .groupBy { it.event.timestamp.toLocalDate() }
        .toSortedMap(compareByDescending { it })
        .mapValues { entry -> entry.value.distinctBy { it.song?.id } }
