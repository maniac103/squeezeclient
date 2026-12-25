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

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation3.rememberSwipeDismissableSceneStrategy
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.playerdetails.PlayerDetailsScreen
import de.maniac103.squeezeclient.playerdetails.PlayerDetailsViewModel
import de.maniac103.squeezeclient.playeroverview.PlayerListScreen
import de.maniac103.squeezeclient.serversetup.ServerSetupScreen
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
sealed interface AppNavRoute : NavKey {
    @Serializable
    data object PlayersList : AppNavRoute

    @Serializable
    data class PlayerDetails(val serverConfig: ServerConfiguration, val playerId: PlayerId) :
        AppNavRoute

    @Serializable
    data object ServerSetup : AppNavRoute
}

@Composable
fun AppUi(viewModel: AppViewModel = koinViewModel()) {
    AppUi(
        connectionState = viewModel.connectionStateFlow.collectAsStateWithLifecycle().value,
        onRetryConnection = viewModel::retryConnection
    )
}

@Composable
fun AppUi(connectionState: UiConnectionState, onRetryConnection: () -> Unit) {
    AppTheme {
        val stack = rememberNavBackStack(AppNavRoute.PlayersList)
        val swipeStrategy = rememberSwipeDismissableSceneStrategy<NavKey>()

        AppScaffold {
            NavDisplay(
                backStack = stack,
                onBack = { stack.removeLastOrNull() },
                sceneStrategies = listOf(swipeStrategy),
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator()
                ),
                entryProvider = entryProvider {
                    entry<AppNavRoute.PlayersList> {
                        PlayerListScreen(
                            connectionState = connectionState,
                            onPlayerSelected = { serverConfig, playerId ->
                                stack += AppNavRoute.PlayerDetails(serverConfig, playerId)
                            },
                            onOpenServerSetup = {
                                stack += AppNavRoute.ServerSetup
                            },
                            onRetryConnection = onRetryConnection
                        )
                    }

                    entry<AppNavRoute.PlayerDetails> { key ->
                        val viewModel = koinViewModel<PlayerDetailsViewModel> {
                            parametersOf(key.playerId)
                        }
                        PlayerDetailsScreen(
                            viewModel = viewModel,
                            serverConfig = key.serverConfig
                        )
                    }

                    entry<AppNavRoute.ServerSetup> {
                        ServerSetupScreen(
                            onDone = { stack.removeLastOrNull() }
                        )
                    }
                }
            )
        }
    }
}
