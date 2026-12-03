package dev.meowlabs.blossomtune.db.entities

import dev.meowlabs.blossomtune.viewmodels.visibleHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class EventWithSongTest {

    private fun song(id: String): Song =
        Song(
            song = SongEntity(id = id, title = "Song $id"),
            artists = listOf(ArtistEntity(id = "a-$id", name = "Artist $id")),
        )

    private fun play(id: Long, songId: String, song: Song?, at: LocalDateTime): EventWithSong =
        EventWithSong(
            event = Event(id = id, songId = songId, timestamp = at, playTime = 200_000L),
            song = song,
        )

    @Test
    fun `orphan plays are skipped, not crashed on`() {
        val at = LocalDateTime.of(2026, 6, 15, 10, 0)
        val plays = listOf(
            play(1, "gone", null, at),
            play(2, "s1", song("s1"), at),
        )
        assertEquals(listOf("s1"), plays.songs().map { it.id })
    }

    @Test
    fun `visible history drops orphans and groups by day, newest first`() {
        val day1 = LocalDateTime.of(2026, 6, 15, 10, 0)
        val day2 = LocalDateTime.of(2026, 6, 16, 10, 0)
        val plays = listOf(
            play(1, "gone", null, day1),
            play(2, "s1", song("s1"), day1),
            play(3, "s2", song("s2"), day2),
        )
        val grouped = plays.visibleHistory(hideVideoSongs = false)
        assertEquals(
            listOf(LocalDate.of(2026, 6, 16), LocalDate.of(2026, 6, 15)),
            grouped.keys.toList(),
        )
        assertEquals(listOf("s1"), grouped.getValue(LocalDate.of(2026, 6, 15)).map { it.song?.id })
        assertTrue(grouped.getValue(LocalDate.of(2026, 6, 16)).all { it.song != null })
    }

    @Test
    fun `visible history still hides video songs when asked`() {
        val at = LocalDateTime.of(2026, 6, 15, 10, 0)
        val video = Song(
            song = SongEntity(id = "v1", title = "Video", isVideo = true),
            artists = listOf(ArtistEntity(id = "a-v1", name = "Artist")),
        )
        val plays = listOf(play(1, "v1", video, at), play(2, "s1", song("s1"), at))
        assertEquals(
            listOf("s1"),
            plays.visibleHistory(hideVideoSongs = true).values.flatten().map { it.song?.id },
        )
        assertEquals(2, plays.visibleHistory(hideVideoSongs = false).values.flatten().size)
    }
}
