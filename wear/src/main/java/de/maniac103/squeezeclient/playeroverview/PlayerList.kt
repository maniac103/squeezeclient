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

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import de.maniac103.squeezeclient.PlayerInfo
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.composables.ListHeader
import de.maniac103.squeezeclient.composables.ListRowButton
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.PlayerStatus

@Composable
fun PlayerListScaffold(
    players: List<PlayerInfo>,
    onOpenServerSetup: () -> Unit,
    onPlayerSelected: (PlayerId) -> Unit
) {
    val scrollState = rememberTransformingLazyColumnState()
    ScreenScaffold(
        scrollState = scrollState,
        edgeButton = {
            EdgeButton(
                onClick = onOpenServerSetup,
                modifier = Modifier.scrollable(
                    state = scrollState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect()
                )
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_settings_24dp),
                    contentDescription = stringResource(R.string.action_open_server_setup)
                )
            }
        }
    ) { contentPadding ->
        PlayerList(
            state = scrollState,
            contentPadding = contentPadding,
            players = players,
            onPlayerSelected = onPlayerSelected
        )
    }
}

@Composable
private fun PlayerList(
    state: TransformingLazyColumnState,
    players: List<PlayerInfo>,
    onPlayerSelected: (PlayerId) -> Unit,
    contentPadding: PaddingValues
) {
    val sortedPlayers = players.sortedBy{ it.status.playerName }
    val transformationSpec = rememberTransformationSpec()

    TransformingLazyColumn(
        state = state,
        contentPadding = contentPadding
    ) {
        item {
            ListHeader(
                title = stringResource(R.string.player_list_header),
                transformationSpec = transformationSpec
            )
        }
        items(sortedPlayers) { player ->
            PlayerRow(
                model = player.model,
                status = player.status,
                onClick = { onPlayerSelected(player.playerId) },
                transformationSpec = transformationSpec
            )
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.PlayerRow(
    model: String,
    status: PlayerStatus,
    onClick: () -> Unit,
    transformationSpec: TransformationSpec
) {
    val [stateStringResId, stateIconResId] = if (!status.powered) {
        R.string.player_power_status_off to R.drawable.ic_power_plug_off_24dp
    } else {
        when (status.playbackState) {
            PlayerStatus.PlayState.Playing ->
                R.string.player_state_playing to R.drawable.ic_play_24dp

            PlayerStatus.PlayState.Paused ->
                R.string.player_state_paused to R.drawable.ic_pause_24dp

            PlayerStatus.PlayState.Stopped ->
                R.string.player_state_stopped to R.drawable.ic_stop_24dp
        }
    }

    ListRowButton(
        label = status.playerName,
        secondLine = {
            Column {
                Text(
                    text = model,
                    style = MaterialTheme.typography.bodySmall
                )
                Row {
                    Icon(
                        imageVector = ImageVector.vectorResource(stateIconResId),
                        contentDescription = stringResource(stateStringResId),
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp)
                    )
                    Text(
                        text = stringResource(stateStringResId)
                    )
                }
            }
        },
        iconResId = null,
        onClick = onClick,
        colors = if (status.powered && status.playbackState == PlayerStatus.PlayState.Playing) {
            ButtonDefaults.filledVariantButtonColors()
        } else {
            ButtonDefaults.filledTonalButtonColors()
        },
        transformationSpec = transformationSpec
    )
}
