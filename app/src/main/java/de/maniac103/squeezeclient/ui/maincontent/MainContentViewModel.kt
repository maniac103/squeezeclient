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

package de.maniac103.squeezeclient.ui.maincontent

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import androidx.navigationevent.NavigationEventTransitionState
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.cometd.ConnectionHelper
import de.maniac103.squeezeclient.cometd.request.LibrarySearchRequest
import de.maniac103.squeezeclient.extfuncs.serverMightCacheResults
import de.maniac103.squeezeclient.model.ArtworkItem
import de.maniac103.squeezeclient.model.DownloadRequestData
import de.maniac103.squeezeclient.model.JiveAction
import de.maniac103.squeezeclient.model.JiveActions
import de.maniac103.squeezeclient.model.JiveHomeMenuItem
import de.maniac103.squeezeclient.model.NextWindow
import de.maniac103.squeezeclient.model.PagingParams
import de.maniac103.squeezeclient.model.ParcelableArtworkItem
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.SlimBrowseItem
import de.maniac103.squeezeclient.model.WindowStyle
import de.maniac103.squeezeclient.ui.composables.TextResource
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class BreadcrumbsItem(
    val title: TextResource,
    val parentTitle: TextResource?,
    val icon: ArtworkItem?
)

data class BreadcrumbsState(
    val items: List<BreadcrumbsItem>,
    val backProgress: Float?,
    val showBreadcrumbs: Boolean
)

class MainContentViewModel(
    private val application: Application,
    private val connectionHelper: ConnectionHelper,
    private val playerId: PlayerId
) : AndroidViewModel(application) {
    private val navigationFlowInternal = MutableSharedFlow<MainContentNavigation>()
    private val breadcrumbsFlowInternal: MutableStateFlow<Pair<List<BreadcrumbsItem>, Float?>> =
        MutableStateFlow(emptyList<BreadcrumbsItem>() to null)
    private val runningPageTransitions = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val breadcrumbsVisibleFlow = breadcrumbsFlowInternal
        .map { it.first.isNotEmpty() }
        .transformLatest { breadcrumbsNotEmpty ->
            // Delay the visibility change until after the corresponding page transition has ended:
            // - First way for the animation to begin
            // - Then wait for the animation to end
            // - Then forward the change
            withTimeoutOrNull(100.milliseconds) { runningPageTransitions.first { it > 0 } }
            runningPageTransitions.first { it == 0 }
            emit(breadcrumbsNotEmpty)
        }

    private var pendingNavigation: Job? = null

    val initialPage get() = MainContentNavigation.JiveHomeMenuPage("home", "", WindowStyle.HomeMenu)
    val navigationFlow = navigationFlowInternal.asSharedFlow()
    val breadcrumbsFlow =
        combine(
            breadcrumbsFlowInternal,
            breadcrumbsVisibleFlow.onStart { emit(false) }
        ) { [breadcrumbs, backProgress], visible ->
            BreadcrumbsState(breadcrumbs, backProgress, visible)
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = BreadcrumbsState(emptyList(), null, false)
            )

    fun goToHome() = viewModelScope.launch {
        navigationFlowInternal.emit(MainContentNavigation.Home)
    }

    fun goBack(levels: Int) = viewModelScope.launch {
        navigationFlowInternal.emit(MainContentNavigation.GoBack(levels))
    }

    fun openLocalSearchResults(searchTerm: String, type: LibrarySearchRequest.Mode) =
        viewModelScope.launch {
            navigationFlowInternal.emit(MainContentNavigation.Home)
            navigationFlowInternal.emit(
                MainContentNavigation.LocalSearchResults(searchTerm, type)
            )
        }

    fun openRadioSearchResults(searchTerm: String) = viewModelScope.launch {
        navigationFlowInternal.emit(MainContentNavigation.Home)
        navigationFlowInternal.emit(MainContentNavigation.RadioSearchResults(searchTerm))
    }

    fun onContextMenuItemSelected(
        item: SlimBrowseItem,
        parentItem: SlimBrowseItem,
        handleDownload: (DownloadRequestData) -> Unit
    ): Job? {
        val downloadData = item.actions.downloadData
        val goAction = item.actions.goAction
        val doAction = item.actions.doAction

        return when {
            downloadData != null && item.tag == "download" -> {
                handleDownload(downloadData)
                null
            }

            goAction != null ->
                handleSlimBrowseDoOrGoAction(goAction, true, item, parentItem, null)

            doAction != null ->
                handleSlimBrowseDoOrGoAction(doAction, false, item, parentItem, null)

            else -> null
        }
    }

    fun onHomeItemSelected(item: JiveHomeMenuItem, windowStyle: WindowStyle?) =
        viewModelScope.launch {
            val input = item.actions?.input
            val choices = item.actions?.choices
            val goAction = item.actions?.goAction
            val doAction = item.actions?.doAction

            when {
                input != null -> {
                    val route = when (input.type) {
                        JiveActions.Input.Type.Time ->
                            MainContentNavigation.HomeMenuTimePicker(item, input)

                        else -> MainContentNavigation.HomeMenuInput(item, input)
                    }
                    navigationFlowInternal.emit(route)
                }

                choices != null -> {
                    navigationFlowInternal.emit(
                        MainContentNavigation.HomeMenuChoices(item, choices)
                    )
                }

                goAction != null -> {
                    handleHomeDoOrGoAction(goAction, true, item, windowStyle)
                }

                doAction != null -> {
                    handleHomeDoOrGoAction(doAction, false, item, windowStyle)
                }

                else -> {
                    navigationFlowInternal.emit(
                        MainContentNavigation.JiveHomeMenuPage(
                            item.id,
                            item.title,
                            item.windowStyle
                        )
                    )
                }
            }
        }

    fun onHomeContextMenu(item: JiveHomeMenuItem) = viewModelScope.launch {
        navigationFlowInternal.emit(MainContentNavigation.HomeMenuItemActions(item))
    }

    fun onHomeInputSubmitted(item: JiveHomeMenuItem, action: JiveAction, isGoAction: Boolean) =
        handleHomeDoOrGoAction(action, isGoAction, item)

    fun onHomeActionSelected(action: JiveAction, item: JiveHomeMenuItem) =
        handleHomeDoOrGoAction(action, false, item)

    fun onSlimBrowseItemSelected(
        item: SlimBrowseItem,
        subItemFetchAction: JiveAction?,
        windowStyle: WindowStyle?
    ): Job? {
        val input = item.actions.input
        val choices = item.actions.choices
        val checkbox = item.actions.checkbox
        val radio = item.actions.radio
        val goAction = item.actions.goAction
        val doAction = item.actions.doAction
        val webLink = item.webLink

        return when {
            input != null -> viewModelScope.launch {
                val route = when (input.type) {
                    JiveActions.Input.Type.Time ->
                        MainContentNavigation.SlimBrowseTimePicker(item, input)

                    else -> MainContentNavigation.SlimBrowseInput(item, input)
                }
                navigationFlowInternal.emit(route)
            }

            choices != null -> viewModelScope.launch {
                navigationFlowInternal.emit(
                    MainContentNavigation.SlimBrowseChoices(item, choices)
                )
            }

            checkbox != null -> {
                val action = if (checkbox.state) checkbox.offAction else checkbox.onAction
                handleSlimBrowseDoOrGoAction(action, false, item, null, null)
            }

            radio != null -> {
                handleSlimBrowseDoOrGoAction(radio.action, false, item, null, null)
            }

            webLink != null -> viewModelScope.launch {
                navigationFlowInternal.emit(
                    MainContentNavigation.WebLink(item.title, webLink)
                )
            }

            item.subItems != null -> subItemFetchAction?.let { fetchAction ->
                viewModelScope.launch {
                    navigationFlowInternal.emit(
                        MainContentNavigation.SlimBrowseSubItemPage(
                            item.title,
                            fetchAction,
                            item.listPosition,
                            windowStyle
                        )
                    )
                }
            }

            goAction != null -> {
                handleSlimBrowseDoOrGoAction(goAction, true, item, null, windowStyle)
            }

            doAction != null -> {
                handleSlimBrowseDoOrGoAction(doAction, false, item, null, windowStyle)
            }

            else -> null
        }
    }

    fun onSlimBrowseContextMenu(item: SlimBrowseItem): Job? {
        val moreAction = item.actions.moreAction
        return when {
            moreAction != null -> viewModelScope.launch {
                val itemList = loadContextMenuItems(moreAction, item.actions)
                navigationFlowInternal.emit(MainContentNavigation.ContextMenu(item, itemList))
            }

            item.actions.hasContextMenu -> viewModelScope.launch {
                navigationFlowInternal.emit(MainContentNavigation.SlimBrowseItemActions(item))
            }

            else -> null
        }
    }

    fun onSlimBrowseInputSubmitted(item: SlimBrowseItem, action: JiveAction, isGoAction: Boolean) =
        handleSlimBrowseDoOrGoAction(action, isGoAction, item, null, null)

    fun onSlimBrowseActionSelected(action: JiveAction, item: SlimBrowseItem) =
        handleSlimBrowseDoOrGoAction(action, false, item, null, null)

    fun onSliderValueChanged(action: JiveAction) = viewModelScope.launch {
        connectionHelper.executeAction(playerId, action)
    }

    fun onBreadcrumbsChanged(backStack: List<NavKey>, transition: NavigationEventTransitionState) =
        viewModelScope.launch {
            val progress = when (transition) {
                is NavigationEventTransitionState.InProgress -> transition.latestEvent.progress
                is NavigationEventTransitionState.Idle -> null
            }

            val relevantEntries = backStack.subList(1, backStack.size)
            val breadcrumbs = relevantEntries.mapNotNull {
                (it as? MainContentNavigation)?.generateBreadcrumb()
            }

            breadcrumbsFlowInternal.emit(breadcrumbs to progress)
        }

    fun onPageTransitionRunningChanged(running: Boolean) {
        runningPageTransitions.update {
            val delta = if (running) 1 else -1
            (it + delta).coerceAtLeast(0)
        }
    }

    private suspend fun loadContextMenuItems(
        action: JiveAction,
        actions: JiveActions
    ): List<SlimBrowseItem> {
        val loadedItems = connectionHelper.fetchItemsForAction(
            playerId,
            action,
            PagingParams.All,
            false
        )
        return if (actions.downloadData == null) {
            loadedItems.items
        } else {
            loadedItems.items.toMutableList().apply {
                // Create a fake slimbrowse item for the download, which has some constraints:
                // - Must contain a go action (otherwise it's assumed to be non-clickable)
                // - Go action must not point to a context menu
                // - Download data must match that of the base item
                // - Tag must match the expectation of onContextItemSelected
                val item = SlimBrowseItem(
                    listPosition = size,
                    title = application.getString(R.string.action_download),
                    subText = null,
                    extraInfo = null,
                    textKey = null,
                    type = null,
                    trackType = null,
                    icon = null,
                    iconId = null,
                    actions = JiveActions.EMPTY.copy(downloadData = actions.downloadData),
                    nextWindow = null,
                    subItems = null,
                    webLink = null,
                    tag = "download"
                )
                add(item)
            }
        }
    }

    private fun handleHomeDoOrGoAction(
        action: JiveAction,
        isGoAction: Boolean,
        item: JiveHomeMenuItem,
        windowStyle: WindowStyle? = null
    ): Job? {
        val nextWindow = action.nextWindow ?: item.nextWindow
        val refreshLevels = when (nextWindow) {
            NextWindow.RefreshSelf -> 1
            NextWindow.ParentWithRefresh -> 2
            else -> 0
        }
        return if (isGoAction && nextWindow == null) {
            handleGoAction(
                action = action,
                title = item.title,
                parentTitle = null,
                icon = null,
                parentWindowStyle = windowStyle ?: item.windowStyle
            )
        } else {
            handleDoAction(
                action = action,
                nextWindow = nextWindow,
                refreshLevels = refreshLevels
            )
        }
    }

    private fun handleSlimBrowseDoOrGoAction(
        action: JiveAction,
        isGoAction: Boolean,
        item: SlimBrowseItem,
        parentItem: SlimBrowseItem?,
        windowStyle: WindowStyle?
    ): Job? {
        // The logic below both translates nextWindow to adjust for whether it came from a
        // context menu or not, and splits navigation and refresh which are combined in the
        // protocol. Since it's a little hard to understand, here are the translation tables:
        //
        // nextWindow           without parent item         with parent item
        // Home                 keep                        keep
        // Parent               keep (go up 1 level)        discard (navigate to parent of menu)
        // GrandParent          keep (go up 2 levels)       adjust (go up 1 level)
        // NowPlaying           keep                        keep
        // RefreshSelf          keep (refresh 1 level)      discard (no need to refresh menu)
        // MyMusic              keep                        keep
        // ParentWithRefresh    keep (go up 1, refresh 2)   adjust (refresh 1 level)
        // Presets              keep                        keep
        //
        // refresh              without parent item         with parent item
        // RefreshSelf          1 level                     ---
        // RefreshParent        2 levels                    1 level
        // RefreshGrandParent   3 levels                    2 levels
        val nextWindow = action.nextWindow ?: item.nextWindow
        val actualNextWindow = when (nextWindow) {
            NextWindow.Parent if parentItem != null -> null
            NextWindow.GrandParent if parentItem != null -> NextWindow.Parent
            NextWindow.ParentWithRefresh -> if (parentItem != null) null else NextWindow.Parent
            else -> nextWindow
        }
        val refreshLevelsFromNextWindow = when (nextWindow) {
            NextWindow.RefreshSelf if parentItem == null -> 1
            NextWindow.ParentWithRefresh -> if (parentItem != null) 1 else 2
            else -> 0
        }
        val refreshLevelsFromRefresh = when (item.actions.onClickRefresh) {
            JiveActions.RefreshBehavior.RefreshSelf -> if (parentItem != null) 0 else 1

            JiveActions.RefreshBehavior.RefreshParent -> if (parentItem != null) 1 else 2

            JiveActions.RefreshBehavior.RefreshGrandParent -> if (parentItem != null) 2 else 3

            // fall back to refreshing the page for do actions without next window, since
            // choices and checkboxes usually do not have that
            null -> if (isGoAction) 0 else 1
        }
        return if (isGoAction && nextWindow == null) {
            handleGoAction(
                action = action,
                title = item.title,
                parentTitle = parentItem?.title,
                icon = item,
                parentWindowStyle = windowStyle
            )
        } else {
            handleDoAction(
                action = action,
                nextWindow = actualNextWindow,
                refreshLevels = max(refreshLevelsFromNextWindow, refreshLevelsFromRefresh)
            )
        }
    }

    private fun handleDoAction(action: JiveAction, nextWindow: NextWindow?, refreshLevels: Int) =
        viewModelScope.launch {
            connectionHelper.executeAction(playerId, action)
            val navigation = when (nextWindow) {
                NextWindow.Parent -> MainContentNavigation.GoBack(1)
                NextWindow.GrandParent -> MainContentNavigation.GoBack(2)
                NextWindow.Home, NextWindow.MyMusic -> MainContentNavigation.Home
                NextWindow.NowPlaying -> MainContentNavigation.NowPlaying
                else -> null
            }
            navigation?.let { navigationFlowInternal.emit(it) }
            refreshLevels
                .takeIf { it > 0 }
                ?.let { navigationFlowInternal.emit(MainContentNavigation.RefreshContent(it)) }
        }

    @Suppress("IntroduceWhenSubject")
    private fun handleGoAction(
        action: JiveAction,
        title: String,
        parentTitle: String?,
        icon: ParcelableArtworkItem?,
        parentWindowStyle: WindowStyle?
    ): Job? {
        pendingNavigation?.cancel()
        pendingNavigation = viewModelScope.launch {
            if (action.isSlideshow) {
                val items = connectionHelper.fetchSlideshowImages(playerId, action)
                navigationFlowInternal.emit(
                    MainContentNavigation.GalleryPage(items, title, parentTitle)
                )
                return@launch
            }
            // Fetch first item of page to check whether we're dealing with a slider or a
            // normal page. Caveat here is that some actions (most notably artist info) cache
            // responses, so we need to make sure to fetch all entries for those as otherwise
            // the paged response might be incomplete later.
            // (see https://github.com/LMS-Community/slimserver/issues/1298)
            val page = if (action.serverMightCacheResults()) {
                PagingParams.All
            } else {
                PagingParams(0, 1)
            }
            val result = connectionHelper.fetchItemsForAction(playerId, action, page, false)
            val firstItemSlider = result.items.getOrNull(0)?.actions?.slider
            val textArea = result.window?.textArea
            val newRoute = when {
                result.totalCount == 1 && firstItemSlider != null -> {
                    MainContentNavigation.SliderInput(title, firstItemSlider)
                }

                result.totalCount == 0 && textArea != null -> {
                    MainContentNavigation.Info(result.title ?: title, textArea)
                }

                else -> {
                    MainContentNavigation.SlimBrowseItemPage(
                        title = title,
                        parentTitle = parentTitle,
                        icon = icon,
                        fetchAction = action,
                        windowStyle = result.window?.windowStyle ?: parentWindowStyle
                    )
                }
            }
            navigationFlowInternal.emit(newRoute)
        }
        return pendingNavigation
    }
}
