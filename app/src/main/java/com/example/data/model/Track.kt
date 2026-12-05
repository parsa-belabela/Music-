package com.example.data.model

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

@Immutable
@Entity(tableName = "tracks")
data class Track(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: String,
    val artworkUri: String? = null,
    val genre: String = "Electronic",
    val year: Int = 2024,
    val bitrate: Int = 320, // kbps
    val sampleRate: Int = 44100, // Hz
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedTimestamp: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val isDemo: Boolean = false,
    val duplicateGroupId: String? = null,
    val isHiddenDuplicate: Boolean = false,
    val isInstrumental: Boolean = false
) {
    constructor(
        id: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        streamUrl: String,
        artworkUri: String? = null
    ) : this(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        uri = streamUrl,
        artworkUri = artworkUri
    )

    val durationFormatted: String
        get() {
            val totalSec = durationMs / 1000
            val min = totalSec / 60
            val sec = totalSec % 60
            return "%d:%02d".format(min, sec)
        }

    val coverSmall: String?
        get() = com.example.OnlineMusicRepository.getSmallCoverUrlForTrack(id, artworkUri)
            .ifBlank { artworkUri }

    val cover_small: String?
        get() = coverSmall

    val coverBig: String?
        get() = com.example.OnlineMusicRepository.getBigCoverUrlForTrack(id, artworkUri)
            .ifBlank { artworkUri }

    val cover_big: String?
        get() = coverBig
}

