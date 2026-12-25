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

package de.maniac103.squeezeclient.playerdetails

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.maniac103.squeezeclient.cometd.ConnectionHelper
import de.maniac103.squeezeclient.cometd.request.PlaybackButtonRequest
import de.maniac103.squeezeclient.model.PagingParams
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.PlayerStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PlayerDetailsViewModel(
    private val connectionHelper: ConnectionHelper,
    private val playerId: PlayerId
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun playerStatusFlow() = connectionHelper.playerState(playerId)
        .flatMapLatest { it.playStatus }

    fun playerPlaylistFlow() = playerStatusFlow()
        .map { it.playlist.lastChange }
        .distinctUntilChanged()
        .map { connectionHelper.fetchPlaylist(playerId, PagingParams.All) }

    fun setPlaying() = viewModelScope.launch {
        connectionHelper.changePlaybackState(playerId, PlayerStatus.PlayState.Playing)
    }

    fun setPaused() = viewModelScope.launch {
        connectionHelper.changePlaybackState(playerId, PlayerStatus.PlayState.Paused)
    }

    fun goToPrevTrack() = viewModelScope.launch {
        connectionHelper.sendButtonRequest(PlaybackButtonRequest.PreviousTrack(playerId))
    }

    fun goToNextTrack() = viewModelScope.launch {
        connectionHelper.sendButtonRequest(PlaybackButtonRequest.NextTrack(playerId))
    }

    fun advanceToPlaylistPosition(position: Int) = viewModelScope.launch {
        connectionHelper.advanceToPlaylistPosition(playerId, position)
    }

    fun setVolume(volume: Int) = viewModelScope.launch {
        connectionHelper.setVolume(playerId, volume)
    }

    fun setPowerState(on: Boolean) = viewModelScope.launch {
        connectionHelper.setPowerState(playerId, on)
    }

    fun toggleRepeatMode() = viewModelScope.launch {
        connectionHelper.sendButtonRequest(PlaybackButtonRequest.ToggleRepeat(playerId))
    }

    fun toggleShuffleMode() = viewModelScope.launch {
        connectionHelper.sendButtonRequest(PlaybackButtonRequest.ToggleShuffle(playerId))
    }
}
