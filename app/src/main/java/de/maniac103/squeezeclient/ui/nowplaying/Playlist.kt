/*
 * This file is part of Squeeze Client, an Android client for the LMS music server.
 * Copyright (c) 2024 Danny Baumann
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

package de.maniac103.squeezeclient.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.extfuncs.collectAsLazyPagingItemsWithLifecycle
import de.maniac103.squeezeclient.model.JiveActions
import de.maniac103.squeezeclient.model.Playlist
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.ui.composables.DelayedAnimatedVisibility
import de.maniac103.squeezeclient.ui.composables.ResourceIcon
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun Playlist(
    viewModel: PlaylistViewModel,
    itemColors: ListItemColors,
    serverConfig: ServerConfiguration?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    state: LazyListState = rememberLazyListState()
) {
    Playlist(
        state = state,
        itemsFlow = viewModel.itemsFlow,
        uiStateFlow = viewModel.uiStateFlow,
        scrollRequestFlow = viewModel.scrollRequestFlow,
        itemColors = itemColors,
        serverConfig = serverConfig,
        contentPadding = contentPadding,
        onPlaylistItemSelected = viewModel::setPlaylistPosition,
        onMovePlaylistItem = viewModel::movePlaylistItem,
        onRemovePlaylistItem = viewModel::removePlaylistItem,
        modifier = modifier
    )
}

@Composable
fun Playlist(
    itemsFlow: Flow<PagingData<Playlist.PlaylistItem>>,
    uiStateFlow: StateFlow<PlaylistViewModel.UiState>,
    scrollRequestFlow: Flow<Int>,
    itemColors: ListItemColors,
    serverConfig: ServerConfiguration?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    state: LazyListState = rememberLazyListState(),
    onPlaylistItemSelected: (position: Int) -> Unit = {},
    onMovePlaylistItem: (from: Int, to: Int) -> Unit = { _, _ -> },
    onRemovePlaylistItem: (position: Int) -> Unit = {}
) {
    val pagingItems = itemsFlow.collectAsLazyPagingItemsWithLifecycle()
    val uiState by uiStateFlow.collectAsStateWithLifecycle()

    var dragStartIndex by remember {
        mutableIntStateOf(-1)
    }
    val items = remember {
        mutableStateListOf<Playlist.PlaylistItem>()
    }
    var selectedItemPosition by remember {
        mutableIntStateOf(uiState.currentPosition)
    }

    LaunchedEffect(pagingItems.itemSnapshotList, uiState) {
        if (uiState.pendingMove == null) {
            items.clear()
            items.addAll(
                pagingItems.itemSnapshotList.items
            )
        }
    }
    LaunchedEffect(uiState.currentPosition) {
        selectedItemPosition = uiState.currentPosition
    }

    LaunchedEffect(Unit) {
        scrollRequestFlow.collect { position ->
            state.animateScrollToItem(position)
        }
    }

    val hapticFeedback = LocalHapticFeedback.current
    val reorderableLazyListState = rememberReorderableLazyListState(state) { from, to ->
        val sourcePosition = from.index - 1 // Index includes the loading indicator
        val targetPosition = to.index - 1
        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
        items.add(targetPosition, items.removeAt(sourcePosition))
        if (selectedItemPosition == sourcePosition) {
            selectedItemPosition = targetPosition
        }
    }

    LazyColumn(
        state = state,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        contentPadding = contentPadding,
        modifier = modifier
    ) {
        stickyHeader {
            DelayedAnimatedVisibility(
                show = !pagingItems.loadState.isIdle
            ) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = contentPadding.calculateTopPadding())
                )
            }
        }

        itemsIndexed(
            items = items,
            key = { _, item -> item.hashCode() }
        ) { index, item ->
            ReorderableItem(
                reorderableLazyListState,
                key = item.hashCode()
            ) {
                val shapes = ListItemDefaults.segmentedShapes(index, items.size)
                val dismissState = rememberSwipeToDismissBoxState()
                val swiping by remember(dismissState) {
                    computedStateOf {
                        dismissState.dismissDirection != SwipeToDismissBoxValue.Settled
                    }
                }
                val isSelected = index == selectedItemPosition
                val interactionSource = remember { MutableInteractionSource() }

                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = true,
                    enableDismissFromEndToStart = true,
                    onDismiss = { onRemovePlaylistItem(index) },
                    backgroundContent = {
                        if (swiping) {
                            DeleteBackground(
                                dismissState = dismissState,
                                shape = if (isSelected) shapes.selectedShape else shapes.shape
                            )
                        }
                    },
                    content = {
                        PlaylistItemRow(
                            item = item,
                            shapes = shapes,
                            colors = itemColors,
                            serverConfig = serverConfig,
                            isSelected = index == selectedItemPosition,
                            interactionSource = interactionSource,
                            onClick = { onPlaylistItemSelected(index) },
                            dragHandleModifier = Modifier.draggableHandle(
                                interactionSource = interactionSource,
                                onDragStarted = {
                                    dragStartIndex = index
                                    hapticFeedback.performHapticFeedback(
                                        HapticFeedbackType.GestureThresholdActivate
                                    )
                                },
                                onDragStopped = {
                                    hapticFeedback.performHapticFeedback(
                                        HapticFeedbackType.GestureEnd
                                    )

                                    dragStartIndex
                                        .takeIf { it >= 0 }
                                        ?.let { onMovePlaylistItem(it, items.indexOf(item)) }
                                    dragStartIndex = -1
                                }
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun DeleteBackground(dismissState: SwipeToDismissBoxState, shape: Shape) {
    val direction = dismissState.dismissDirection

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 20.dp),
        contentAlignment = when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
            SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
            SwipeToDismissBoxValue.Settled -> Alignment.Center
        }
    ) {
        ResourceIcon(
            drawableResId = R.drawable.ic_delete_24dp,
            contentDescriptionResId = R.string.content_description_remove_playlist_item,
            tint = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PlaylistItemColumnPreview() {
    val idleLoadStates = LoadStates(
        refresh = LoadState.NotLoading(true),
        prepend = LoadState.NotLoading(true),
        append = LoadState.NotLoading(true)
    )
    val itemsFlow = (0..4)
        .map { index ->
            Playlist.PlaylistItem(
                title = "Song title $index",
                artist = "Artist $index",
                album = "Album $index",
                actions = JiveActions.EMPTY
            )
        }
        .let { PagingData.from(it, sourceLoadStates = idleLoadStates) }
        .let { MutableStateFlow(it) }

    val uiStateFlow = MutableStateFlow(PlaylistViewModel.UiState(3, null))
    val scrollRequestFlow: Flow<Int> = flow {}

    Playlist(
        itemsFlow = itemsFlow,
        uiStateFlow = uiStateFlow,
        scrollRequestFlow = scrollRequestFlow,
        itemColors = ListItemDefaults.segmentedColors(),
        serverConfig = null
    )
}
