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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.tooling.preview.devices.WearDevices
import de.maniac103.squeezeclient.PlaylistForPreview
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.composables.ListHeader
import de.maniac103.squeezeclient.composables.ListRowButton
import de.maniac103.squeezeclient.model.Playlist

@Composable
fun PlaylistPage(playlist: Playlist, pageIsActive: Boolean, onItemSelected: (Int) -> Unit) {
    val scrollState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    LaunchedEffect(pageIsActive) {
        if (pageIsActive) {
            scrollState.scrollToItem(playlist.currentIndex + 1) // +1 for header
        }
    }

    ScreenScaffold(scrollState = scrollState) { contentPadding ->
        TransformingLazyColumn(
            state = scrollState,
            contentPadding = contentPadding
        ) {
            item {
                ListHeader(
                    transformationSpec = transformationSpec
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.playlist_header))
                        Text(
                            text = stringResource(
                                R.string.playlist_subheader,
                                playlist.currentIndex + 1,
                                playlist.items.size
                            ),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }

            itemsIndexed(playlist.items) { index, item ->
                PlaylistRow(
                    item = item,
                    selected = index == playlist.currentIndex,
                    onClick = { onItemSelected(index) },
                    transformationSpec = transformationSpec
                )
            }
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.PlaylistRow(
    item: Playlist.PlaylistItem,
    selected: Boolean,
    transformationSpec: TransformationSpec,
    onClick: () -> Unit
) = ListRowButton(
    label = item.title,
    secondLine = { Text(item.artist) },
    iconResId = null,
    onClick = onClick,
    colors = if (selected) {
        ButtonDefaults.filledVariantButtonColors()
    } else {
        ButtonDefaults.filledTonalButtonColors()
    },
    transformationSpec = transformationSpec
)

@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
fun PlaylistPagePreview() {
    PlaylistPage(
        playlist = PlaylistForPreview,
        pageIsActive = true,
        onItemSelected = {}
    )
}
