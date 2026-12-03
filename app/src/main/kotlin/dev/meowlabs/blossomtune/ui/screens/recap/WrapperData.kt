// WrapperData.kt
//
// Blossom Wrapper: the year's listening, reduced to what the screen and the
// share card both show. Pure data, no Android: the aggregation stays testable
// on the JVM, and the screen never invents a number the history doesn't hold.
//
// The year is year-to-date, not December-only: the Wrapper opens as soon as
// the year holds WrapperMinSongs different songs, and says so honestly before
// that. Minutes are the recorded listening time from the event table, never
// duration x play count.

package dev.meowlabs.blossomtune.ui.screens.recap

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import kotlin.math.roundToInt

/** Songs in the year before the Wrapper unlocks. Same bar as the monthly recap. */
const val WrapperMinSongs = RecapMinSongs

/** Everything the Wrapper screen and its share card show, worked out once. */
@Immutable
data class WrapperSummary(
    val year: Int,
    /** Recorded listening time, in whole minutes. */
    val totalMinutes: Long,
    val plays: Int,
    val songCount: Int,
    val artistCount: Int,
    val topSongs: List<RecapSong>,
    val topArtists: List<RecapArtist>,
    /** The genre the year's listening leans on most; null when iTunes could name none. */
    val topGenre: GenreShare?,
    /** Up to three biggest genres, for the genre slide's small tiles; empty when none could be named. */
    val topGenres: List<GenreShare>,
    val yearProgressPercent: Int,
    val unlocked: Boolean,
    /** How many more different songs the year needs before it unlocks. */
    val songsNeeded: Int,
) {
    val topSong: RecapSong? get() = topSongs.firstOrNull()
    val topArtist: RecapArtist? get() = topArtists.firstOrNull()
}

/** Day-of-year progress, 1..100. Same formula as RecapRepository.progressOf. */
internal fun yearProgressPercent(today: LocalDate): Int =
    (today.dayOfYear * 100f / today.lengthOfYear()).roundToInt().coerceIn(1, 100)

/** Build the Wrapper's numbers from one year's stats; never invents a genre. */
fun buildWrapperSummary(
    stats: ListeningStats,
    genres: List<GenreShare>?,
    today: LocalDate,
): WrapperSummary {
    val unlocked = stats.songCount >= WrapperMinSongs
    return WrapperSummary(
        year = stats.range.year,
        totalMinutes = (stats.totalMs / 60_000L).coerceAtLeast(0L),
        plays = stats.plays,
        songCount = stats.songCount,
        artistCount = stats.artistCount,
        topSongs = stats.topSongs.take(5),
        topArtists = stats.topArtists.take(5),
        topGenre = genres?.firstOrNull(),
        topGenres = genres?.take(3) ?: emptyList(),
        yearProgressPercent = yearProgressPercent(today),
        unlocked = unlocked,
        songsNeeded = (WrapperMinSongs - stats.songCount).coerceAtLeast(0),
    )
}
