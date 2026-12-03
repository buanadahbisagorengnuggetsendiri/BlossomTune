package dev.meowlabs.blossomtune.db.entities

import androidx.compose.runtime.Immutable
import androidx.room.Embedded
import androidx.room.Relation

@Immutable
data class EventWithSong(
    @Embedded
    val event: Event,
    // a play whose song is gone (a library restored from a backup can
    // hold plays whose song is gone) carries no song: Room throws for a
    // non-null relation with no matching row, and one such play crashed
    // the launch, because Home collects recent plays at launch. Readers
    // skip these instead; deleting a song still deletes its plays, the
    // event table has onDelete = CASCADE, so this changes no delete.
    @Relation(
        entity = SongEntity::class,
        parentColumn = "songId",
        entityColumn = "id",
    )
    val song: Song?,
)

/** The songs these plays point at; plays whose song is gone are skipped. */
fun List<EventWithSong>.songs(): List<Song> = mapNotNull { it.song }
