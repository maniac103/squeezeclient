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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.tooling.preview.devices.WearDevices
import com.google.android.horologist.media.model.TimestampProvider
import com.google.android.horologist.media.ui.material3.components.background.ArtworkImageBackground
import com.google.android.horologist.media.ui.state.LocalTimestampProvider
import de.maniac103.squeezeclient.PlaylistForPreview
import de.maniac103.squeezeclient.model.PlayerStatus
import de.maniac103.squeezeclient.model.Playlist
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.playerStatusForPreview
import de.maniac103.squeezeclient.serverConfigForPreview
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@Composable
fun PlayerDetailsScreen(viewModel: PlayerDetailsViewModel, serverConfig: ServerConfiguration) {
    PlayerDetailsScreen(
        serverConfig = serverConfig,
        statusFlow = viewModel.playerStatusFlow(),
        playlistFlow = viewModel.playerPlaylistFlow(),
        onSetPlaying = viewModel::setPlaying,
        onSetPaused = viewModel::setPaused,
        onSkipToPrev = viewModel::goToPrevTrack,
        onSkipToNext = viewModel::goToNextTrack,
        onSetVolume = viewModel::setVolume,
        onPlaylistItemSelected = viewModel::advanceToPlaylistPosition,
        onSetPowerState = viewModel::setPowerState,
        onToggleRepeatMode = viewModel::toggleRepeatMode,
        onToggleShuffleMode = viewModel::toggleShuffleMode
    )
}

@Composable
fun PlayerDetailsScreen(
    serverConfig: ServerConfiguration,
    statusFlow: Flow<PlayerStatus>,
    playlistFlow: Flow<Playlist>,
    onSetPlaying: () -> Unit,
    onSetPaused: () -> Unit,
    onSkipToPrev: () -> Unit,
    onSkipToNext: () -> Unit,
    onSetVolume: (Int) -> Unit,
    onPlaylistItemSelected: (Int) -> Unit,
    onSetPowerState: (Boolean) -> Unit,
    onToggleRepeatMode: () -> Unit,
    onToggleShuffleMode: () -> Unit
) {
    val statusState = statusFlow.collectAsStateWithLifecycle(null)
    val playlistState = playlistFlow.collectAsStateWithLifecycle(null)
    val status = statusState.value ?: return
    val playlist = playlistState.value

    val volume = status.volume
    val timestampProvider: TimestampProvider = { Clock.System.now().toEpochMilliseconds() }

    val artworkUrl = status.playlist.nowPlaying?.extractIconUrl()
    val artworkBitmaps = rememberArtworkBitmaps(serverConfig, artworkUrl)

    ArtworkTheme(artwork = artworkBitmaps) {
        CompositionLocalProvider(LocalTimestampProvider provides timestampProvider) {
            val items = listOfNotNull(
                PageType.PlayerPage,
                volume?.let { PageType.VolumePage(it) },
                playlist?.let { PageType.PlaylistPage(it) },
                PageType.SettingsPage
            )
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { items.size })

            HorizontalPagerScaffold(pagerState = pagerState) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ArtworkImageBackground(
                        artwork = artworkBitmaps
                    )

                    HorizontalPager(
                        state = pagerState,
                        key = { index -> items[index].key }
                    ) { page ->
                        when (val item = items[page]) {
                            PageType.PlayerPage -> PlayerPage(
                                status = status,
                                onSetPlaying = onSetPlaying,
                                onSetPaused = onSetPaused,
                                onSkipToPrev = onSkipToPrev,
                                onSkipToNext = onSkipToNext
                            )

                            is PageType.VolumePage -> VolumePage(
                                state = item.volume,
                                onSetVolume = onSetVolume
                            )

                            is PageType.PlaylistPage -> PlaylistPage(
                                playlist = item.playlist,
                                pageIsActive = pagerState.targetPage == page,
                                onItemSelected = onPlaylistItemSelected
                            )

                            PageType.SettingsPage -> PlayerSettingsPage(
                                status = status,
                                onSetPowerState = onSetPowerState,
                                onToggleRepeatMode = onToggleRepeatMode,
                                onToggleShuffleMode = onToggleShuffleMode
                            )
                        }
                    }
                }
            }
        }
    }
}

private sealed class PageType {
    val key: String get() = javaClass.name // page type uniqueness is sufficient

    data object PlayerPage : PageType()

    data class VolumePage(val volume: PlayerStatus.VolumeState) : PageType()

    data class PlaylistPage(val playlist: Playlist) : PageType()

    data object SettingsPage : PageType()
}

@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
fun PlayerDetailsScreenPreview() {
    PlayerDetailsScreen(
        serverConfig = serverConfigForPreview(),
        statusFlow = flowOf(playerStatusForPreview()),
        playlistFlow = flowOf(PlaylistForPreview),
        onSetPlaying = {},
        onSetPaused = {},
        onSkipToPrev = {},
        onSkipToNext = {},
        onSetVolume = {},
        onPlaylistItemSelected = {},
        onSetPowerState = {},
        onToggleRepeatMode = {},
        onToggleShuffleMode = {}
    )
}
