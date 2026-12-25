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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Text
import androidx.wear.tooling.preview.devices.WearDevices
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.media.model.MediaPositionPredictor
import com.google.android.horologist.media.ui.material3.components.animated.AnimatedMediaControlButtons
import com.google.android.horologist.media.ui.material3.components.animated.AnimatedMediaInfoDisplay
import com.google.android.horologist.media.ui.material3.screens.player.PlayerScreen
import com.google.android.horologist.media.ui.state.model.MediaUiModel
import com.google.android.horologist.media.ui.state.model.TrackPositionUiModel
import de.maniac103.squeezeclient.model.PlayerStatus
import de.maniac103.squeezeclient.playerStatusForPreview

@OptIn(ExperimentalHorologistApi::class)
@Composable
fun PlayerPage(
    status: PlayerStatus,
    onSetPlaying: () -> Unit,
    onSetPaused: () -> Unit,
    onSkipToPrev: () -> Unit,
    onSkipToNext: () -> Unit
) {
    val nowPlaying = status.playlist.nowPlaying
    val songDuration = status.currentSongDuration
    val songPosition = status.currentPlayPosition

    val mediaUiModel = if (nowPlaying != null) {
        MediaUiModel.Ready(
            id = "",
            title = nowPlaying.title,
            subtitle = nowPlaying.artist
        )
    } else {
        null
    }

    val trackPositionUiModel = when {
        songDuration == null || songPosition == null ->
            TrackPositionUiModel.Hidden

        status.playbackState == PlayerStatus.PlayState.Playing -> {
            val predictor = MediaPositionPredictor(
                eventTimestamp = status.timestamp.toEpochMilliseconds(),
                durationMs = songDuration.inWholeMilliseconds,
                currentPositionMs = songPosition.inWholeMilliseconds,
                positionSpeed = 1F
            )
            TrackPositionUiModel.Predictive(predictor)
        }

        else -> {
            val percent = songPosition.inWholeMilliseconds.toFloat() /
                songDuration.inWholeMilliseconds.toFloat()
            TrackPositionUiModel.Actual(percent, songDuration, songPosition)
        }
    }

    PlayerScreen(
        mediaDisplay = {
            AnimatedMediaInfoDisplay(
                media = mediaUiModel,
                loading = false
            )
        },
        controlButtons = {
            val canSeek = status.powered && status.playlist.trackCount > 0
            AnimatedMediaControlButtons(
                playPauseButtonEnabled = nowPlaying != null,
                playing = status.playbackState == PlayerStatus.PlayState.Playing,
                seekToPreviousButtonEnabled = canSeek && status.playlist.currentPosition > 0,
                seekToNextButtonEnabled =
                    canSeek && status.playlist.currentPosition < status.playlist.trackCount,
                trackPositionUiModel = trackPositionUiModel,
                onPlayButtonClick = onSetPlaying,
                onPauseButtonClick = onSetPaused,
                onSeekToPreviousButtonClick = onSkipToPrev,
                onSeekToNextButtonClick = onSkipToNext
            )
        },
        buttons = {
            nowPlaying?.album?.let {
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.7F)
                        .padding(top = 4.dp)
                ) {
                    Text(
                        text = it,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }
            }
        }
    )
}

@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
fun PlayerPagePreview() {
    PlayerPage(
        status = playerStatusForPreview(),
        onSetPlaying = {},
        onSetPaused = {},
        onSkipToPrev = {},
        onSkipToNext = {}
    )
}
