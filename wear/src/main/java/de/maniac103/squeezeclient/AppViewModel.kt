/*
 * This file is part of Squeeze Client, an Android client for the LMS music server.
 * Copyright (c) 2024 Danny Baumann
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 *  GNU General Public License as published by the Free Software Foundation,
 *   either version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 *  without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *  See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program.
 * If not, see <http://www.gnu.org/licenses/>.
 */

package de.maniac103.squeezeclient

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.maniac103.squeezeclient.cometd.ConnectionHelper
import de.maniac103.squeezeclient.cometd.ConnectionState
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.PlayerStatus
import de.maniac103.squeezeclient.model.ServerConfiguration
import kotlin.collections.emptyMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(
    application: Application,
    serverConfigStorage: ServerConfigStorage,
    private val connectionHelper: ConnectionHelper
) : AndroidViewModel(application) {

    @OptIn(ExperimentalCoroutinesApi::class)
    val connectionStateFlow = combine(
        connectionHelper.state,
        serverConfigStorage.stateFlow
    ) { state, configState -> state to configState }
        .flatMapLatest { [state, serverConfigState] ->
            when (state) {
                is ConnectionState.Disconnected -> {
                    when (serverConfigState) {
                        ServerConfigState.Loading -> flowOf(UiConnectionState.Loading(null))

                        ServerConfigState.Unset -> flowOf(UiConnectionState.ServerNotConfigured)

                        is ServerConfigState.Present -> {
                            connectionHelper.connect(serverConfigState.config)
                            flowOf(UiConnectionState.Loading(serverConfigState.config))
                        }
                    }
                }

                is ConnectionState.Connecting ->
                    flowOf(UiConnectionState.Loading(state.serverConfig))

                is ConnectionState.Connected -> {
                    val presentPlayers = state.players
                        .filter { it.connected }
                    val presentPlayerIds = presentPlayers.map { it.id }

                    val serverConfig = (serverConfigState as? ServerConfigState.Present)?.config
                    if (state.serverConfig != serverConfig) {
                        connectionHelper.disconnect()
                    }

                    if (presentPlayers.isEmpty()) {
                        flowOf(UiConnectionState.Connected(state.serverConfig, emptyList()))
                    } else {
                        presentPlayers
                            .map { player ->
                                connectionHelper.playerState(player.id)
                                    .flatMapLatest { it.playStatus.map { s -> player to s } }
                            }
                            .merge()
                            .scan(emptyMap<PlayerId, PlayerInfo>()) { acc, [player, status] ->
                                val model = player.mappedPlayerName()
                                    ?: application.getString(
                                        R.string.player_name_software_player,
                                        player.model
                                    )
                                acc + (player.id to PlayerInfo(player.id, model, status))
                            }
                            .filter { it.keys.containsAll(presentPlayerIds) }
                            .map {
                                val playerInfos = it.values.toList()
                                UiConnectionState.Connected(state.serverConfig, playerInfos)
                            }
                    }
                }

                is ConnectionState.ConnectionFailure -> {
                    if (serverConfigState is ServerConfigState.Present) {
                        if (state.serverConfig != serverConfigState.config) {
                            connectionHelper.connect()
                        }
                    }

                    flowOf(UiConnectionState.ConnectionFailed(state.serverConfig, state.cause))
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = UiConnectionState.Loading(null)
        )

    fun retryConnection() = viewModelScope.launch {
        connectionHelper.connect()
    }
}

data class PlayerInfo(val playerId: PlayerId, val model: String, val status: PlayerStatus)

sealed interface UiConnectionState {
    val serverConfig: ServerConfiguration?

    data class Loading(override val serverConfig: ServerConfiguration?) : UiConnectionState

    data object ServerNotConfigured : UiConnectionState {
        override val serverConfig = null
    }

    data class Connected(
        override val serverConfig: ServerConfiguration,
        val players: List<PlayerInfo>
    ) : UiConnectionState

    data class ConnectionFailed(
        override val serverConfig: ServerConfiguration,
        val cause: Throwable
    ) : UiConnectionState
}
