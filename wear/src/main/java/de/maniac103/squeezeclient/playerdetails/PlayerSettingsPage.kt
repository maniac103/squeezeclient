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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.tooling.preview.devices.WearDevices
import de.maniac103.squeezeclient.playerStatusForPreview
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.composables.ListHeader
import de.maniac103.squeezeclient.composables.ListRowButton
import de.maniac103.squeezeclient.model.PlayerStatus

@Composable
fun PlayerSettingsPage(
    status: PlayerStatus,
    onSetPowerState: (Boolean) -> Unit,
    onToggleRepeatMode: () -> Unit,
    onToggleShuffleMode: () -> Unit
) {
    val scrollState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(scrollState = scrollState) { contentPadding ->
        TransformingLazyColumn(
            state = scrollState,
            contentPadding = contentPadding
        ) {
            item {
                ListHeader(
                    title = stringResource(R.string.player_settings_header),
                    transformationSpec = transformationSpec
                )
            }

            item {
                SwitchButton(
                    checked = status.powered,
                    onCheckedChange = onSetPowerState,
                    label = { Text(stringResource(R.string.player_setting_label_power)) },
                    secondaryLabel = {
                        val resId = when (status.powered) {
                            true -> R.string.player_power_status_on
                            false -> R.string.player_power_status_off
                        }
                        Text(stringResource(resId))
                    },
                    icon = {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_power_24dp),
                            contentDescription = null
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                )
            }

            item {
                val state = when (status.repeatState) {
                    PlayerStatus.RepeatState.Off -> MultiStateToggleButtonState(
                        checked = false,
                        labelResId = R.string.repeat_state_off,
                        iconResId = R.drawable.ic_repeat_24dp
                    )

                    PlayerStatus.RepeatState.RepeatTitle -> MultiStateToggleButtonState(
                        checked = true,
                        labelResId = R.string.repeat_state_title,
                        iconResId = R.drawable.ic_repeat_one_24dp
                    )

                    PlayerStatus.RepeatState.RepeatAll -> MultiStateToggleButtonState(
                        checked = true,
                        labelResId = R.string.repeat_state_all,
                        iconResId = R.drawable.ic_repeat_24dp
                    )
                }

                MultiStateToggleButton(
                    labelResId = R.string.player_setting_label_repeat,
                    state = state,
                    onClick = onToggleRepeatMode,
                    transformationSpec = transformationSpec
                )
            }

            item {
                val state = when (status.shuffleState) {
                    PlayerStatus.ShuffleState.Off -> MultiStateToggleButtonState(
                        checked = false,
                        labelResId = R.string.shuffle_state_off,
                        iconResId = R.drawable.ic_shuffle_24dp
                    )

                    PlayerStatus.ShuffleState.ShuffleSong -> MultiStateToggleButtonState(
                        checked = true,
                        labelResId = R.string.shuffle_state_songs,
                        iconResId = R.drawable.ic_shuffle_24dp
                    )

                    PlayerStatus.ShuffleState.ShuffleAlbum -> MultiStateToggleButtonState(
                        checked = true,
                        labelResId = R.string.shuffle_state_albums,
                        iconResId = R.drawable.ic_shuffle_album_24dp
                    )
                }

                MultiStateToggleButton(
                    labelResId = R.string.player_setting_label_shuffle,
                    state = state,
                    onClick = onToggleShuffleMode,
                    transformationSpec = transformationSpec
                )
            }
        }
    }
}

private data class MultiStateToggleButtonState(
    val checked: Boolean,
    val labelResId: Int,
    val iconResId: Int
)

@Composable
private fun TransformingLazyColumnItemScope.MultiStateToggleButton(
    labelResId: Int,
    state: MultiStateToggleButtonState,
    onClick: () -> Unit,
    transformationSpec: TransformationSpec
) = ListRowButton(
    label = stringResource(labelResId),
    secondLine = { Text(stringResource(state.labelResId)) },
    iconResId = state.iconResId,
    transformationSpec = transformationSpec,
    colors = if (state.checked) {
        ButtonDefaults.buttonColors()
    } else {
        ButtonDefaults.filledTonalButtonColors()
    },
    onClick = onClick
)

@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
fun PlayerSettingsPagePreview() {
    PlayerSettingsPage(
        status = playerStatusForPreview(),
        onSetPowerState = {},
        onToggleRepeatMode = {},
        onToggleShuffleMode = {}
    )
}
