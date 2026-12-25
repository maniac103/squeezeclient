/*
 * This file is part of Squeeze Client, an Android client for the LMS music server.
 * Copyright (c) 2026 Danny Baumann
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation,
 * either version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program.
 * If not, see <http://www.gnu.org/licenses/>.
 *
 */

package de.maniac103.squeezeclient

import de.maniac103.squeezeclient.model.JiveActions
import de.maniac103.squeezeclient.model.PlayerStatus
import de.maniac103.squeezeclient.model.Playlist
import de.maniac103.squeezeclient.model.ServerConfiguration
import kotlin.String
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

fun serverConfigForPreview() = ServerConfiguration(
    hostnameAndPort = "1.2.3.4:9000",
    name = "My server",
    username = null,
    password = null
)

fun playerStatusForPreview(
    playerName: String = "My player"
) = PlayerStatus(
    playbackState = PlayerStatus.PlayState.Playing,
    playlist = PlayerStatus.PlaylistInfo(
        nowPlaying = Playlist.PlaylistItem(
            title = "Song title",
            artist = "Artist",
            album = "Album",
            actions = JiveActions.EMPTY
        ),
        currentPosition = 5,
        trackCount = 10,
        lastChange = Clock.System.now()
    ),
    currentSongDuration = 270.seconds,
    playPosition = 45F,
    repeatState = PlayerStatus.RepeatState.Off,
    shuffleState = PlayerStatus.ShuffleState.Off,
    playerName = playerName,
    connected = true,
    powered = true,
    volume = PlayerStatus.VolumeState(
        volume = 70,
        muted = false
    ),
    syncMaster = null,
    syncSlaves = null,
    timestamp = Clock.System.now()
)

val PlaylistForPreview = Playlist(
    items = (0..10).map { index ->
        Playlist.PlaylistItem(
            title = "Song title ${index + 1}",
            artist = "Artist",
            album = "Album",
            actions = JiveActions.EMPTY
        )
    },
    offset = 0,
    totalCount = 10,
    currentIndex = 5,
    timestamp = Clock.System.now()
)
