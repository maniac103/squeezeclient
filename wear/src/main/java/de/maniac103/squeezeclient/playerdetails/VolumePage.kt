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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.tooling.preview.devices.WearDevices
import com.google.android.horologist.audio.ui.VolumeUiState
import com.google.android.horologist.audio.ui.material3.VolumeScreen
import de.maniac103.squeezeclient.playerStatusForPreview
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.model.PlayerStatus

@Composable
fun VolumePage(state: PlayerStatus.VolumeState, onSetVolume: (Int) -> Unit) {
    var currentVolume by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.volume) {
        currentVolume = state.volume
    }

    VolumeScreen(
        volume = {
            VolumeUiState(
                current = currentVolume,
                min = 0,
                max = 100
            )
        },
        increaseVolume = {
            currentVolume = (currentVolume + 5).coerceIn(0, 100)
            onSetVolume(currentVolume)
        },
        decreaseVolume = {
            currentVolume = (currentVolume - 5).coerceIn(0, 100)
            onSetVolume(currentVolume)
        }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.volume_header),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = "$currentVolume %",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
fun VolumePagePreview() {
    VolumePage(
        state = requireNotNull(playerStatusForPreview().volume),
        onSetVolume = {}
    )
}
