package dev.meowlabs.blossomtune.ui.recap

import dev.meowlabs.blossomtune.db.RecapEventRow
import dev.meowlabs.blossomtune.db.entities.ArtistEntity
import dev.meowlabs.blossomtune.db.entities.Song
import dev.meowlabs.blossomtune.db.entities.SongEntity
import dev.meowlabs.blossomtune.ui.screens.recap.GenreShare
import dev.meowlabs.blossomtune.ui.screens.recap.ListeningStats
import dev.meowlabs.blossomtune.ui.screens.recap.RecapArtist
import dev.meowlabs.blossomtune.ui.screens.recap.RecapRepository
import dev.meowlabs.blossomtune.ui.screens.recap.RecapSong
import dev.meowlabs.blossomtune.ui.screens.recap.StatsRange
import dev.meowlabs.blossomtune.ui.screens.recap.buildWrapperSummary
import dev.meowlabs.blossomtune.ui.screens.recap.WrapperSlide
import dev.meowlabs.blossomtune.ui.screens.recap.WrapperSummary
import dev.meowlabs.blossomtune.ui.screens.recap.buildWrapperSlides
import dev.meowlabs.blossomtune.ui.screens.recap.formatGrouped
import dev.meowlabs.blossomtune.ui.screens.recap.formatHoursMinutes
import dev.meowlabs.blossomtune.ui.screens.recap.yearProgressPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class WrapperAggregationTest {

    private fun song(id: String, title: String, artist: String): Song =
        Song(
            song = SongEntity(id = id, title = title),
            artists = listOf(ArtistEntity(id = "a-$id", name = artist)),
        )

    private fun eventAt(songId: String, at: LocalDateTime, playMs: Long): RecapEventRow =
        RecapEventRow(
            songId = songId,
            timestamp = at.toEpochSecond(ZoneOffset.UTC) * 1000L,
            playTime = playMs,
        )

    private fun aggregate(
        events: List<RecapEventRow>,
        songs: Map<String, Song>,
    ): ListeningStats = RecapRepository.aggregate(
        range = StatsRange(StatsRange.Kind.Year, 2026),
        events = events,
        songs = songs,
        playedBefore = emptySet(),
        previousTotalMs = null,
        previousIsPartial = false,
        today = LocalDate.of(2026, 12, 4),
    )

    private fun statsFor(
        year: Int,
        topSongs: List<RecapSong>,
        topArtists: List<RecapArtist>,
        totalMs: Long,
        plays: Int,
        songCount: Int,
        artistCount: Int,
    ): ListeningStats = ListeningStats(
        range = StatsRange(StatsRange.Kind.Year, year),
        totalMs = totalMs,
        plays = plays,
        songCount = songCount,
        artistCount = artistCount,
        albumCount = 0,
        topSongs = topSongs,
        topArtists = topArtists,
        weekdayMs = List(7) { 0L },
        hourMs = List(24) { 0L },
        bucketMs = List(12) { 0L },
    )

    private val today = LocalDate.of(2026, 12, 4)

    @Test
    fun yearRange_coversJan1ToDec31() {
        val range = StatsRange(StatsRange.Kind.Year, 2026)
        assertEquals(LocalDate.of(2026, 1, 1), range.start)
        assertEquals(LocalDate.of(2027, 1, 1), range.endExclusive)
        assertEquals("2026", range.label)
    }

    @Test
    fun aggregate_sumsGivenEventsAndOrdersTopSongs() {
        val songs = mapOf(
            "s1" to song("s1", "Satu", "A"),
            "s2" to song("s2", "Dua", "B"),
        )
        val events = listOf(
            eventAt("s1", LocalDateTime.of(2026, 6, 15, 10, 0), 200_000L),
            eventAt("s1", LocalDateTime.of(2026, 6, 15, 11, 0), 180_000L),
            eventAt("s2", LocalDateTime.of(2026, 6, 16, 9, 0), 200_000L),
        )
        val stats = aggregate(events, songs)
        assertEquals(3, stats.plays)
        assertEquals(580_000L, stats.totalMs)
        assertEquals(2, stats.songCount)
        assertEquals("Satu", stats.topSongs[0].title)
        assertEquals(2, stats.topSongs[0].plays)
        assertEquals("Dua", stats.topSongs[1].title)
    }

    @Test
    fun aggregate_unknownSongIdNotInTopSongs() {
        // aggregate trusts its input: the year filter lives in the DAO query,
        // not here. An event for a deleted song still counts in plays and
        // totalMs, but it can never appear in a top list the screen shows.
        val songs = mapOf("s1" to song("s1", "Satu", "A"))
        val events = listOf(
            eventAt("s1", LocalDateTime.of(2026, 3, 1, 9, 0), 100_000L),
            eventAt("gone", LocalDateTime.of(2026, 3, 1, 10, 0), 100_000L),
        )
        val stats = aggregate(events, songs)
        assertEquals(2, stats.plays)
        assertEquals(200_000L, stats.totalMs)
        assertEquals(1, stats.topSongs.size)
        assertEquals("Satu", stats.topSongs[0].title)
    }

    @Test
    fun aggregate_artistsMergedByName() {
        // one artist under two ids (a channel, a topic channel) is one artist
        val songs = mapOf(
            "s1" to song("s1", "Satu", "Sama"),
            "s2" to Song(
                song = SongEntity(id = "s2", title = "Dua"),
                artists = listOf(ArtistEntity(id = "other-id", name = "Sama")),
            ),
        )
        val events = listOf(
            eventAt("s1", LocalDateTime.of(2026, 5, 1, 9, 0), 100_000L),
            eventAt("s2", LocalDateTime.of(2026, 5, 2, 9, 0), 100_000L),
        )
        val stats = aggregate(events, songs)
        assertEquals(1, stats.artistCount)
        assertEquals(2, stats.topArtists.first().plays)
        assertEquals(200_000L, stats.topArtists.first().playTimeMs)
    }

    @Test
    fun aggregate_emptyInput() {
        val stats = aggregate(emptyList(), emptyMap())
        assertEquals(0, stats.plays)
        assertEquals(0L, stats.totalMs)
        assertEquals(0, stats.songCount)
        assertTrue(stats.topSongs.isEmpty())
        assertTrue(stats.topArtists.isEmpty())
    }

    @Test
    fun wrapperSummary_locksAtTenSongs() {
        val locked = buildWrapperSummary(
            statsFor(2026, emptyList(), emptyList(), 0L, 0, 9, 9),
            null,
            today,
        )
        assertFalse(locked.unlocked)
        assertEquals(1, locked.songsNeeded)
        val open = buildWrapperSummary(
            statsFor(2026, emptyList(), emptyList(), 600_000L, 10, 10, 10),
            null,
            today,
        )
        assertTrue(open.unlocked)
        assertEquals(0, open.songsNeeded)
        assertEquals(10L, open.totalMinutes)
    }

    @Test
    fun wrapperSummary_topFiveAndGenre() {
        val topSongs = (1..8).map { i ->
            RecapSong(
                id = "s$i",
                title = "Lagu $i",
                artistName = "A",
                artistThumbnailUrl = null,
                thumbnailUrl = null,
                playTimeMs = 1000L * i,
                plays = i,
            )
        }
        val topArtists = (1..7).map { i ->
            RecapArtist(
                id = "a$i",
                name = "Artis $i",
                thumbnailUrl = null,
                playTimeMs = 1000L * i,
                plays = i,
                topSong = null,
            )
        }
        val stats = statsFor(2026, topSongs, topArtists, 60_000L, 8, 8, 7)
        val genres = listOf(
            GenreShare("Pop", 0.4f, 24_000L),
            GenreShare("Rock", 0.3f, 18_000L),
        )
        val summary = buildWrapperSummary(stats, genres, today)
        assertEquals(5, summary.topSongs.size)
        assertEquals(5, summary.topArtists.size)
        assertEquals("Lagu 1", summary.topSong?.title)
        assertEquals("Artis 1", summary.topArtist?.name)
        assertEquals("Pop", summary.topGenre?.name)
        assertNull(buildWrapperSummary(stats, null, today).topGenre)
        assertNull(buildWrapperSummary(stats, emptyList(), today).topGenre)
    }

    @Test
    fun wrapperSummary_yearProgress() {
        assertEquals(100, yearProgressPercent(LocalDate.of(2026, 12, 31)))
        assertEquals(1, yearProgressPercent(LocalDate.of(2026, 1, 1)))
        assertEquals(50, yearProgressPercent(LocalDate.of(2026, 7, 2)))
    }

    @Test
    fun formatGrouped_usesDots() {
        assertEquals("18.720", formatGrouped(18_720L))
        assertEquals("312", formatGrouped(312L))
    }

    @Test
    fun formatHoursMinutes_matchesRecapStyle() {
        assertEquals("12h 05m", formatHoursMinutes(12 * 3_600_000L + 5 * 60_000L))
        assertEquals("0h 00m", formatHoursMinutes(0L))
    }

    private fun songList(n: Int): List<RecapSong> = (1..n).map { i ->
        RecapSong(
            id = "s$i",
            title = "Lagu $i",
            artistName = "A",
            artistThumbnailUrl = null,
            thumbnailUrl = null,
            playTimeMs = 1000L * i,
            plays = i,
        )
    }

    private fun artistList(n: Int): List<RecapArtist> = (1..n).map { i ->
        RecapArtist(
            id = "a$i",
            name = "Artis $i",
            thumbnailUrl = null,
            playTimeMs = 1000L * i,
            plays = i,
            topSong = null,
        )
    }

    private fun summaryWith(
        songs: List<RecapSong> = songList(5),
        artists: List<RecapArtist> = artistList(5),
        genres: List<GenreShare>? = listOf(
            GenreShare("Pop", 0.4f, 24_000L),
            GenreShare("Rock", 0.3f, 18_000L),
            GenreShare("Jazz", 0.2f, 12_000L),
            GenreShare("Folk", 0.1f, 6_000L),
        ),
    ): WrapperSummary = buildWrapperSummary(
        statsFor(2026, songs, artists, 60_000L, 10, 10, 5),
        genres,
        today,
    )

    @Test
    fun wrapperSlides_fullData_hasFiveInOrder() {
        assertEquals(
            listOf(
                WrapperSlide.Minutes,
                WrapperSlide.TopSongs,
                WrapperSlide.TopArtists,
                WrapperSlide.Genre,
                WrapperSlide.Closing,
            ),
            buildWrapperSlides(summaryWith()),
        )
    }

    @Test
    fun wrapperSlides_noGenre_skipsGenreSlide() {
        assertEquals(
            listOf(
                WrapperSlide.Minutes,
                WrapperSlide.TopSongs,
                WrapperSlide.TopArtists,
                WrapperSlide.Closing,
            ),
            buildWrapperSlides(summaryWith(genres = null)),
        )
    }

    @Test
    fun wrapperSlides_emptyTopSongs_skipsSongsSlide() {
        assertEquals(
            listOf(
                WrapperSlide.Minutes,
                WrapperSlide.TopArtists,
                WrapperSlide.Genre,
                WrapperSlide.Closing,
            ),
            buildWrapperSlides(summaryWith(songs = emptyList())),
        )
    }

    @Test
    fun wrapperSlides_emptyTopArtists_skipsArtistsSlide() {
        assertEquals(
            listOf(
                WrapperSlide.Minutes,
                WrapperSlide.TopSongs,
                WrapperSlide.Genre,
                WrapperSlide.Closing,
            ),
            buildWrapperSlides(summaryWith(artists = emptyList())),
        )
    }

    @Test
    fun wrapperSlides_emptyLists_onlyMinutesAndClosing() {
        assertEquals(
            listOf(WrapperSlide.Minutes, WrapperSlide.Closing),
            buildWrapperSlides(summaryWith(songs = emptyList(), artists = emptyList(), genres = null)),
        )
    }

    @Test
    fun wrapperSummary_keepsTopThreeGenres() {
        val summary = summaryWith()
        assertEquals(listOf("Pop", "Rock", "Jazz"), summary.topGenres.map { it.name })
        assertEquals("Pop", summary.topGenre?.name)
    }

}
