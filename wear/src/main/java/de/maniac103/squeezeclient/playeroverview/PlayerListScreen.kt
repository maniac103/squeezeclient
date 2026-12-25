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

package de.maniac103.squeezeclient.playeroverview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.tooling.preview.devices.WearDevices
import de.maniac103.squeezeclient.PlayerInfo
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.UiConnectionState
import de.maniac103.squeezeclient.composables.ListHeader
import de.maniac103.squeezeclient.composables.ListRowButton
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.playerStatusForPreview
import de.maniac103.squeezeclient.serverConfigForPreview

@Composable
fun PlayerListScreen(
    connectionState: UiConnectionState,
    onPlayerSelected: (ServerConfiguration, PlayerId) -> Unit,
    onOpenServerSetup: () -> Unit,
    onRetryConnection: () -> Unit
) = when (connectionState) {
    is UiConnectionState.Loading -> {
        Box(modifier = Modifier.fillMaxSize()) {
            CircularProgressIndicator(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            )

            val serverName = connectionState.serverConfig?.name
            if (serverName != null) {
                StatusMessage(
                    text = stringResource(R.string.status_connecting, serverName),
                    actions = emptyList()
                )
            }
        }
    }

    is UiConnectionState.Connected -> {
        if (connectionState.players.isEmpty()) {
            StatusMessage(
                text = stringResource(R.string.status_no_players),
                actions = emptyList()
            )
        } else {
            PlayerListScaffold(
                players = connectionState.players,
                onOpenServerSetup = onOpenServerSetup,
                onPlayerSelected = { onPlayerSelected(connectionState.serverConfig, it) }
            )
        }
    }

    is UiConnectionState.ConnectionFailed -> {
        StatusMessage(
            text = stringResource(
                R.string.status_server_not_reachable,
                connectionState.serverConfig.name
            ),
            actions = listOf(
                StatusMessageAction(
                    text = stringResource(R.string.action_retry),
                    iconResId = R.drawable.ic_refresh_24dp,
                    onClick = onRetryConnection
                ),
                StatusMessageAction(
                    text = stringResource(R.string.action_set_up_server),
                    iconResId = R.drawable.ic_settings_24dp,
                    onClick = onOpenServerSetup
                )
            )
        )
    }

    is UiConnectionState.ServerNotConfigured -> {
        StatusMessage(
            text = stringResource(R.string.status_server_not_set_up),
            actions = listOf(
                StatusMessageAction(
                    text = stringResource(R.string.action_set_up_server),
                    iconResId = R.drawable.ic_settings_24dp,
                    onClick = onOpenServerSetup
                )
            )
        )
    }
}

private data class StatusMessageAction(
    val text: String,
    val iconResId: Int,
    val onClick: () -> Unit
)

@Composable
private fun StatusMessage(text: String, actions: List<StatusMessageAction>) =
    ScreenScaffold { contentPadding ->
        val transformationSpec = rememberTransformationSpec()
        TransformingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(
                space = 4.dp,
                alignment = Alignment.CenterVertically
            ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                ListHeader(
                    title = text,
                    transformationSpec = transformationSpec
                )
            }

            items(actions) { action ->
                ListRowButton(
                    label = action.text,
                    secondLine = null,
                    iconResId = action.iconResId,
                    colors = ButtonDefaults.buttonColors(),
                    onClick = action.onClick,
                    transformationSpec = transformationSpec
                )
            }
        }
    }

@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
fun PlayerListScreenPreview() {
    val connectionState = UiConnectionState.Connected(
        serverConfig = serverConfigForPreview(),
        players = listOf(
            PlayerInfo(
                playerId = PlayerId("11:22:33:44:55:66"),
                model = "Squeezebox Radio",
                status = playerStatusForPreview("My player")
            ),
            PlayerInfo(
                playerId = PlayerId("22:33:44:55:66::77"),
                model = "Squeezebox Touch",
                status = playerStatusForPreview("My second player")
            )
        )
    )
    PlayerListScreen(
        connectionState = connectionState,
        onPlayerSelected = { _, _ -> },
        onOpenServerSetup = {},
        onRetryConnection = {}
    )
}
