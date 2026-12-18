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

import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.adaptive.HingeInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.window.core.layout.WindowSizeClass
import de.maniac103.squeezeclient.Preferences
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.cometd.request.LibrarySearchRequest
import de.maniac103.squeezeclient.model.DownloadRequestData
import de.maniac103.squeezeclient.model.Player
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.model.SlideshowImage
import de.maniac103.squeezeclient.ui.ActivePlayerScope
import de.maniac103.squeezeclient.ui.composables.HugeCircularWavyProgressIndicator
import de.maniac103.squeezeclient.ui.composables.NavigationBarScrim
import de.maniac103.squeezeclient.ui.composables.ResourceIconButton
import de.maniac103.squeezeclient.ui.displaystatus.DisplayStatusIndicator
import de.maniac103.squeezeclient.ui.nowplaying.NowPlayingScreen
import de.maniac103.squeezeclient.ui.nowplaying.rememberNowPlayingMotionState
import de.maniac103.squeezeclient.ui.search.SearchBox
import de.maniac103.squeezeclient.ui.search.SearchViewModel
import de.maniac103.squeezeclient.ui.volume.VolumePopup
import de.maniac103.squeezeclient.ui.volume.VolumePopupViewModel
import kotlin.String
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.scope.KoinScope
import org.koin.core.annotation.KoinExperimentalAPI

sealed interface MainLayout {
    val containerSize: DpSize
    val listContentMinSidePadding: Dp
    val mainContentPadding: PaddingValues
    val mainContentPagePadding: PaddingValues
    val compensateMainContentBottomPagePaddingDuringAnimation: Boolean
    val breadcrumbsPadding: PaddingValues
    val searchBoxPadding: PaddingValues
    val toolbarPadding: PaddingValues
    val toolbarContentPadding: PaddingValues
    val nowPlayingCornerSize: Dp
    val useGridForSlimBrowseItemsByDefault: Boolean
    val slimBrowseGridCellMinSize: Dp
    val galleryGridCellMinSize: Dp

    data class Portrait(
        override val containerSize: DpSize,
        override val listContentMinSidePadding: Dp,
        override val mainContentPadding: PaddingValues,
        override val mainContentPagePadding: PaddingValues,
        override val compensateMainContentBottomPagePaddingDuringAnimation: Boolean = true,
        override val breadcrumbsPadding: PaddingValues,
        override val searchBoxPadding: PaddingValues,
        override val toolbarPadding: PaddingValues,
        override val toolbarContentPadding: PaddingValues,
        val collapsedNowPlayingHeight: Dp,
        override val nowPlayingCornerSize: Dp,
        override val useGridForSlimBrowseItemsByDefault: Boolean,
        override val slimBrowseGridCellMinSize: Dp,
        override val galleryGridCellMinSize: Dp
    ) : MainLayout

    data class Landscape(
        override val containerSize: DpSize,
        override val listContentMinSidePadding: Dp,
        override val mainContentPadding: PaddingValues,
        override val mainContentPagePadding: PaddingValues,
        override val compensateMainContentBottomPagePaddingDuringAnimation: Boolean = false,
        override val searchBoxPadding: PaddingValues,
        override val breadcrumbsPadding: PaddingValues,
        override val toolbarPadding: PaddingValues,
        override val toolbarContentPadding: PaddingValues,
        val collapsedNowPlayingWidth: Dp,
        override val nowPlayingCornerSize: Dp,
        override val slimBrowseGridCellMinSize: Dp,
        override val galleryGridCellMinSize: Dp
    ) : MainLayout {
        override val useGridForSlimBrowseItemsByDefault = true
    }

    data class Foldable(
        override val containerSize: DpSize,
        override val listContentMinSidePadding: Dp,
        override val mainContentPadding: PaddingValues,
        override val mainContentPagePadding: PaddingValues,
        override val compensateMainContentBottomPagePaddingDuringAnimation: Boolean = false,
        override val searchBoxPadding: PaddingValues,
        override val breadcrumbsPadding: PaddingValues,
        override val toolbarPadding: PaddingValues,
        override val toolbarContentPadding: PaddingValues,
        val nowPlayingWidth: Dp,
        override val nowPlayingCornerSize: Dp,
        override val slimBrowseGridCellMinSize: Dp,
        override val galleryGridCellMinSize: Dp
    ) : MainLayout {
        override val useGridForSlimBrowseItemsByDefault = false
    }
}

@Composable
fun MainActivityUi(
    themeModeState: State<Preferences.AppThemeMode>,
    nowPlayingAccentModeState: State<Preferences.NowPlayingAccentMode>,
    volumeChangeRequestFlow: SharedFlow<Int>,
    localNetworkPermissionRequiredFlow: StateFlow<Boolean>,
    onGalleryItemSelected: (SlideshowImage) -> Unit,
    onDownloadSelected: (DownloadRequestData) -> Unit,
    onWebLinkSelected: (title: String, link: Uri) -> Unit,
    onOpenServerSetup: () -> Unit,
    onManagePlayers: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestLocalNetworkPermission: () -> Unit
) {
    val viewModel = koinViewModel<MainActivityViewModel>()
    MainActivityUi(
        themeModeState = themeModeState,
        nowPlayingAccentModeState = nowPlayingAccentModeState,
        stateFlow = viewModel.stateFlow,
        forceGridForSlimBrowseItemsFlow = viewModel.forceGridForSlimBrowseItemsFlow,
        localPlaybackEnabledFlow = viewModel.localPlaybackEnabledFlow,
        volumeChangeRequestFlow = volumeChangeRequestFlow,
        localNetworkPermissionRequiredFlow = localNetworkPermissionRequiredFlow,
        onGalleryItemSelected = onGalleryItemSelected,
        onDownloadSelected = onDownloadSelected,
        onWebLinkSelected = onWebLinkSelected,
        onRetryConnection = viewModel::retryConnection,
        onPlayerSelected = viewModel::selectPlayer,
        onOpenServerSetup = onOpenServerSetup,
        onManagePlayers = onManagePlayers,
        onOpenSettings = onOpenSettings,
        onRequestLocalNetworkPermission = onRequestLocalNetworkPermission,
        onLocalPlaybackEnabledChanged = viewModel::setLocalPlaybackEnabled
    )
}

@Composable
fun MainActivityUi(
    themeModeState: State<Preferences.AppThemeMode>,
    nowPlayingAccentModeState: State<Preferences.NowPlayingAccentMode>,
    stateFlow: StateFlow<MainActivityState>,
    forceGridForSlimBrowseItemsFlow: Flow<Boolean>,
    localPlaybackEnabledFlow: Flow<Boolean>,
    volumeChangeRequestFlow: SharedFlow<Int>,
    localNetworkPermissionRequiredFlow: StateFlow<Boolean>,
    onGalleryItemSelected: (SlideshowImage) -> Unit = {},
    onDownloadSelected: (DownloadRequestData) -> Unit = {},
    onWebLinkSelected: (title: String, link: Uri) -> Unit = { _, _ -> },
    onRetryConnection: () -> Unit = {},
    onOpenServerSetup: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRequestLocalNetworkPermission: () -> Unit = {},
    onManagePlayers: () -> Unit = {},
    onPlayerSelected: (PlayerId) -> Unit = {},
    onLocalPlaybackEnabledChanged: (Boolean) -> Unit = {}
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val stateState = stateFlow.collectAsStateWithLifecycle()
    val state = stateState.value
    val serverConfigState = rememberUpdatedState(state.serverConfig)

    val forceGridForSlimBrowseItemsState =
        forceGridForSlimBrowseItemsFlow.collectAsStateWithLifecycle(false)
    val localPlaybackEnabledState = localPlaybackEnabledFlow.collectAsStateWithLifecycle(false)
    val localNetworkPermissionRequired by
        localNetworkPermissionRequiredFlow.collectAsStateWithLifecycle()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            MainActivityDrawerContent(
                drawerState = drawerState,
                serverConfig = state.serverConfig,
                connectedState = state as? MainActivityState.Connected,
                localPlaybackEnabled = localPlaybackEnabledState.value,
                onOpenServerSetup = onOpenServerSetup,
                onOpenSettings = onOpenSettings,
                onManagePlayers = onManagePlayers,
                onPlayerSelected = onPlayerSelected,
                onLocalPlaybackEnabledChanged = onLocalPlaybackEnabledChanged
            )
        }
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            state.selectedPlayer?.let { player ->
                SelectedPlayerScope(player.id) {
                    MainActivityPlayerContent(
                        themeModeState = themeModeState,
                        nowPlayingAccentModeState = nowPlayingAccentModeState,
                        drawerState = drawerState,
                        selectedPlayer = player,
                        serverConfigState = serverConfigState,
                        visible = state is MainActivityState.Connected,
                        forceGridForSlimBrowseItemsState = forceGridForSlimBrowseItemsState,
                        volumeChangeRequestFlow = volumeChangeRequestFlow,
                        onGalleryItemSelected = onGalleryItemSelected,
                        onDownloadSelected = onDownloadSelected,
                        onWebLinkSelected = onWebLinkSelected
                    )
                }
            }

            when {
                localNetworkPermissionRequired -> {
                    MainActivityErrorContent(
                        drawerState = drawerState,
                        iconResId = R.drawable.ic_local_network_lock_24dp,
                        textResId =
                            R.string.connection_error_text_local_network_permission_required,
                        subtext =
                            stringResource(R.string.local_network_permission_rationale_message),
                        buttons = listOf(
                            ActionButtonSpec(
                                labelResId = R.string.connection_error_action_grant_permission,
                                onClick = onRequestLocalNetworkPermission
                            )
                        )
                    )
                }

                state is MainActivityState.Loading -> {
                    MainActivityLoadingIndicator(
                        drawerState = drawerState
                    )
                }

                state is MainActivityState.CouldNotConnect -> {
                    MainActivityErrorContent(
                        drawerState = drawerState,
                        textResId = R.string.connection_error_text_no_connection,
                        subtext = null,
                        buttons = listOf(
                            ActionButtonSpec(
                                labelResId = R.string.connection_error_action_retry,
                                onClick = onRetryConnection
                            ),
                            ActionButtonSpec(
                                labelResId = R.string.connection_error_action_setup_server,
                                onClick = onOpenServerSetup
                            )
                        )
                    )
                }

                state is MainActivityState.ConnectionFailed -> {
                    MainActivityErrorContent(
                        drawerState = drawerState,
                        textResId = R.string.connection_error_text_connection_failure,
                        subtext = state.cause.message,
                        buttons = listOf(
                            ActionButtonSpec(
                                labelResId = R.string.connection_error_action_retry,
                                onClick = onRetryConnection
                            )
                        )
                    )
                }

                state is MainActivityState.NoPlayers -> {
                    MainActivityErrorContent(
                        drawerState = drawerState,
                        iconResId = R.drawable.ic_player_24dp,
                        textResId = R.string.connection_error_text_no_player,
                        subtext = null,
                        buttons = emptyList()
                    )
                }

                state is MainActivityState.Connected -> {
                    // Already made MainActivityPlayerContent visible above
                }
            }
        }
    }
}

@Composable
private fun MainActivityDrawerContent(
    drawerState: DrawerState,
    serverConfig: ServerConfiguration?,
    connectedState: MainActivityState.Connected?,
    localPlaybackEnabled: Boolean,
    onOpenServerSetup: () -> Unit,
    onOpenSettings: () -> Unit,
    onManagePlayers: () -> Unit,
    onPlayerSelected: (PlayerId) -> Unit,
    onLocalPlaybackEnabledChanged: (Boolean) -> Unit
) {
    val drawerInsets = DrawerDefaults.windowInsets
    val headerInsets = drawerInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
    val contentInsets = drawerInsets.only(
        WindowInsetsSides.Start + WindowInsetsSides.End + WindowInsetsSides.Bottom
    )

    ModalDrawerSheet(
        drawerState = drawerState,
        windowInsets = WindowInsets()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primaryContainer)
                .windowInsetsPadding(headerInsets)
        ) {
            Image(
                imageVector = ImageVector.vectorResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                colorFilter = ColorFilter.tint(
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.size(96.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 0.dp, top = 8.dp)
            ) {
                Text(
                    text = serverConfig?.name ?: "",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .weight(1F)
                        .align(Alignment.CenterVertically)
                )
                ResourceIconButton(
                    drawableResId = R.drawable.ic_settings_24dp,
                    contentDescriptionResId = R.string.content_description_open_settings,
                    onClick = onOpenServerSetup,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .windowInsetsPadding(contentInsets)
                .verticalScroll(rememberScrollState())
        ) {
            if (connectedState != null) {
                connectedState.players.forEach { player ->
                    MainDrawerItem(
                        label = player.name,
                        iconResId = R.drawable.ic_player_24dp,
                        selected = player == connectedState.selectedPlayer,
                        drawerState = drawerState,
                        onClick = { onPlayerSelected(player.id) }
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                MainDrawerItem(
                    label = stringResource(R.string.settings_category_local_player),
                    iconResId = null,
                    selected = false,
                    drawerState = drawerState,
                    onClick = {},
                    badgeContent = {
                        Switch(
                            checked = localPlaybackEnabled,
                            onCheckedChange = onLocalPlaybackEnabledChanged
                        )
                    }
                )
                MainDrawerItem(
                    label = stringResource(R.string.menu_manage_players),
                    iconResId = null,
                    selected = false,
                    drawerState = drawerState,
                    onClick = onManagePlayers
                )
            }
            MainDrawerItem(
                label = stringResource(R.string.menu_settings),
                iconResId = R.drawable.ic_settings_24dp,
                selected = false,
                drawerState = drawerState,
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
fun MainDrawerItem(
    label: String,
    iconResId: Int?,
    selected: Boolean,
    drawerState: DrawerState,
    onClick: () -> Unit,
    badgeContent: @Composable () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    NavigationDrawerItem(
        label = {
            Text(text = label)
        },
        badge = badgeContent,
        icon = {
            if (iconResId != null) {
                Icon(
                    imageVector = ImageVector.vectorResource(iconResId),
                    contentDescription = label
                )
            } else {
                Spacer(Modifier.size(24.dp))
            }
        },
        selected = selected,
        onClick = {
            scope.launch {
                onClick()
                drawerState.close()
            }
        },
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@OptIn(KoinExperimentalAPI::class)
@Composable
private fun SelectedPlayerScope(playerId: PlayerId, content: @Composable () -> Unit) =
    key(playerId) {
        val owner = rememberViewModelStoreOwner()

        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
            KoinScope(
                scopeDefinition = {
                    getOrCreateScope<ActivePlayerScope>(scopeId = playerId.id).apply {
                        declare(playerId)
                    }
                }
            ) {
                content()
            }
        }
    }

@Composable
private fun MainActivityPlayerContent(
    drawerState: DrawerState,
    selectedPlayer: Player,
    serverConfigState: State<ServerConfiguration?>,
    themeModeState: State<Preferences.AppThemeMode>,
    nowPlayingAccentModeState: State<Preferences.NowPlayingAccentMode>,
    visible: Boolean,
    forceGridForSlimBrowseItemsState: State<Boolean>,
    volumeChangeRequestFlow: SharedFlow<Int>,
    onDownloadSelected: (DownloadRequestData) -> Unit,
    onGalleryItemSelected: (SlideshowImage) -> Unit,
    onWebLinkSelected: (title: String, link: Uri) -> Unit
) {
    val mainContentViewModel = koinViewModel<MainContentViewModel>()
    val searchViewModel = koinViewModel<SearchViewModel>()
    val volumeViewModel = koinViewModel<VolumePopupViewModel>()
    val nowPlayingMotionState = rememberNowPlayingMotionState(false)
    val scope = rememberCoroutineScope()

    LaunchedEffect(volumeChangeRequestFlow, volumeViewModel) {
        volumeChangeRequestFlow.collect { amount ->
            volumeViewModel.showOrAdjustVolume(amount)
        }
    }

    SharedTransitionLayout {
        val searchVisible by searchViewModel.visibleFlow.collectAsStateWithLifecycle()
        val searchTransitionState = remember { SeekableTransitionState(false) }
        val searchTransition = rememberTransition(searchTransitionState, label = "search")

        BoxWithConstraints(
            modifier = if (visible) Modifier else Modifier.hideAndBlockInput()
        ) {
            val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
            val systemInsets = ScaffoldDefaults.contentWindowInsets.asPaddingValues()
            val backgroundColor = MaterialTheme.colorScheme.surfaceContainer
            val appBarColors = TopAppBarDefaults.topAppBarColors(
                containerColor = backgroundColor,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            val appBarColor = rememberScrolledAppBarColor(
                colors = appBarColors,
                scrollBehavior = scrollBehavior
            )

            val adaptiveInfo = currentWindowAdaptiveInfoV2()
            val layout = determineMainLayout(
                containerSize = DpSize(maxWidth, maxHeight),
                insets = systemInsets,
                hinge = adaptiveInfo.windowPosture.hingeList.firstOrNull(),
                windowSizeClass = adaptiveInfo.windowSizeClass,
                layoutDirection = LocalLayoutDirection.current,
                density = LocalDensity.current
            )

            val useGridForSlimBrowseItemsState =
                remember(forceGridForSlimBrowseItemsState.value, layout) {
                    computedStateOf {
                        forceGridForSlimBrowseItemsState.value ||
                            layout.useGridForSlimBrowseItemsByDefault
                    }
                }

            Scaffold(
                topBar = {
                    MainActivityAppBar(
                        drawerState = drawerState,
                        scrollBehavior = scrollBehavior,
                        selectedPlayer = selectedPlayer,
                        colors = appBarColors.copy(
                            containerColor = appBarColor,
                            scrolledContainerColor = appBarColor
                        ),
                        actions = {
                            SearchIcon(
                                transition = searchTransition,
                                onClick = searchViewModel::open
                            )
                        },
                        contentPadding = layout.toolbarContentPadding,
                        windowInsets = WindowInsets(),
                        modifier = Modifier.padding(layout.toolbarPadding)
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    Breadcrumbs(
                        mainContentViewModel.breadcrumbsFlow,
                        serverConfig = serverConfigState.value,
                        onHomeClicked = mainContentViewModel::goToHome,
                        onGoBack = mainContentViewModel::goBack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(appBarColor)
                            .padding(layout.breadcrumbsPadding)
                    )

                    Box(
                        modifier = Modifier.weight(1F)
                    ) {
                        MainContent(
                            viewModel = mainContentViewModel,
                            serverConfig = serverConfigState,
                            useGridForSlimBrowseItemsState = useGridForSlimBrowseItemsState,
                            slimBrowseMinGridCellSize = layout.slimBrowseGridCellMinSize,
                            galleryMinGridCellSize = layout.galleryGridCellMinSize,
                            pagePadding = layout.mainContentPagePadding,
                            compensateBottomPagePaddingDuringAnimation =
                                layout.compensateMainContentBottomPagePaddingDuringAnimation,
                            appBarState = scrollBehavior.state,
                            navigationBackEnabled = !searchVisible,
                            onGalleryItemSelected = onGalleryItemSelected,
                            onDownloadSelected = onDownloadSelected,
                            onWebLinkSelected = onWebLinkSelected,
                            onGoToNowPlaying = {
                                scope.launch {
                                    nowPlayingMotionState.nowPlaying.expand()
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .background(backgroundColor)
                                .padding(layout.mainContentPadding)
                                .nestedScroll(scrollBehavior.nestedScrollConnection)
                        )

                        NavigationBarScrim(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            insets = layout.mainContentPagePadding
                        )
                    }
                }
            }

            NowPlayingScreen(
                playerId = selectedPlayer.id,
                layout = layout,
                motionState = nowPlayingMotionState,
                themeModeState = themeModeState,
                accentModeState = nowPlayingAccentModeState,
                serverConfig = serverConfigState.value,
                insets = systemInsets,
                onShowVolumePopup = { volumeViewModel.show(5.seconds) },
                onInfoMenuItemSelected = { contextItem, parentItem ->
                    mainContentViewModel.onContextMenuItemSelected(
                        item = contextItem,
                        parentItem = parentItem,
                        handleDownload = onDownloadSelected
                    )
                }
            )
            SearchOverlay(
                viewModel = searchViewModel,
                transition = searchTransition,
                transitionState = searchTransitionState,
                modifier = Modifier.padding(layout.searchBoxPadding),
                onOpenResults = { query, type ->
                    if (type == null) {
                        mainContentViewModel.openRadioSearchResults(query)
                    } else {
                        mainContentViewModel.openLocalSearchResults(query, type)
                    }
                }
            )
            VolumePopup(
                viewModel = volumeViewModel
            )
            DisplayStatusIndicator(
                serverConfig = serverConfigState.value
            )
        }
    }
}

@Composable
private fun rememberScrolledAppBarColor(
    colors: TopAppBarColors,
    scrollBehavior: TopAppBarScrollBehavior
): Color {
    val targetFraction by remember(scrollBehavior) {
        computedStateOf {
            FastOutLinearInEasing.transform(scrollBehavior.state.overlappedFraction)
        }
    }
    val shownFraction = remember { Animatable(targetFraction) }

    LaunchedEffect(scrollBehavior) {
        snapshotFlow { targetFraction }.collectLatest { target ->
            val jump = abs(target - shownFraction.value)
            if (jump < 0.2f) {
                // normal scrolling: follow the finger exactly
                shownFraction.snapTo(target)
            } else {
                // page switch: ease over to the new value
                shownFraction.animateTo(target, tween(durationMillis = 200))
            }
        }
    }

    return lerp(
        start = colors.containerColor,
        stop = colors.scrolledContainerColor,
        fraction = shownFraction.value
    )
}

@Composable
private fun SharedTransitionScope.SearchOverlay(
    viewModel: SearchViewModel,
    transition: Transition<Boolean>,
    transitionState: SeekableTransitionState<Boolean>,
    onOpenResults: (String, LibrarySearchRequest.Mode?) -> Unit,
    modifier: Modifier = Modifier
) {
    val isVisible by viewModel.visibleFlow.collectAsStateWithLifecycle()

    LaunchedEffect(isVisible) {
        transitionState.animateTo(isVisible)
    }

    PredictiveBackHandler(enabled = isVisible) { progressFlow ->
        try {
            transitionState.snapTo(true)
            progressFlow.collect { event ->
                transitionState.seekTo(
                    fraction = 0.2F * EaseOut.transform(event.progress),
                    targetState = false
                )
            }
            transitionState.animateTo(false)
            viewModel.close()
        } catch (_: CancellationException) {
            transitionState.animateTo(true)
        }
    }

    transition.AnimatedVisibility(
        visible = { it },
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        SearchBox(
            viewModel = viewModel,
            boxModifier = modifier.sharedBounds(
                sharedContentState = rememberSharedContentState("search"),
                animatedVisibilityScope = this@AnimatedVisibility,
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                clipInOverlayDuringTransition = OverlayClip(SearchBarDefaults.dockedShape)
            ),
            onClose = viewModel::close,
            onOpenResults = onOpenResults
        )
    }
}

@Composable
private fun SharedTransitionScope.SearchIcon(transition: Transition<Boolean>, onClick: () -> Unit) {
    transition.AnimatedVisibility(
        visible = { !it },
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box {
            // Placeholder just as target reference for the search box animation,
            // since the actual icon is not supposed to move
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState("search"),
                        animatedVisibilityScope = this@AnimatedVisibility,
                        resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                        clipInOverlayDuringTransition = OverlayClip(CircleShape)
                    )
            )

            ResourceIconButton(
                drawableResId = R.drawable.ic_search_24dp,
                contentDescriptionResId = R.string.content_description_appbar_search,
                onClick = onClick
            )
        }
    }
}

@Composable
private fun MainActivityAppBar(
    drawerState: DrawerState,
    selectedPlayer: Player?,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(),
    actions: @Composable RowScope.() -> Unit = {},
    contentPadding: PaddingValues = TopAppBarDefaults.ContentPadding
) {
    val scope = rememberCoroutineScope()

    TopAppBar(
        scrollBehavior = scrollBehavior,
        colors = colors,
        title = { Text(stringResource(R.string.app_name)) },
        subtitle = {
            selectedPlayer?.let { Text(it.name) }
        },
        titleHorizontalAlignment = Alignment.CenterHorizontally,
        navigationIcon = {
            ResourceIconButton(
                drawableResId = R.drawable.ic_drawer_menu_24dp,
                contentDescriptionResId = R.string.content_description_appbar_drawer,
                onClick = {
                    scope.launch {
                        drawerState.open()
                    }
                }
            )
        },
        actions = actions,
        windowInsets = windowInsets,
        contentPadding = contentPadding,
        modifier = modifier
    )
}

@Composable
private fun MainActivityLoadingIndicator(drawerState: DrawerState) = Scaffold(
    topBar = {
        MainActivityAppBar(
            drawerState = drawerState,
            selectedPlayer = null
        )
    }
) { innerPadding ->
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
    ) {
        HugeCircularWavyProgressIndicator(
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
private fun MainActivityErrorContent(
    drawerState: DrawerState,
    textResId: Int,
    subtext: String?,
    buttons: List<ActionButtonSpec>,
    iconResId: Int = R.drawable.ic_cloud_question_24dp
) = Scaffold(
    topBar = {
        MainActivityAppBar(
            drawerState = drawerState,
            selectedPlayer = null
        )
    }
) { innerPadding ->
    ErrorHintContent(
        iconResId = iconResId,
        textResId = textResId,
        subtext = subtext,
        buttons = buttons,
        modifier = Modifier.padding(innerPadding)
    )
}

private fun determineMainLayout(
    containerSize: DpSize,
    insets: PaddingValues,
    hinge: HingeInfo?,
    windowSizeClass: WindowSizeClass,
    density: Density,
    layoutDirection: LayoutDirection
): MainLayout {
    val nowPlayingCornerSize = 16.dp
    val listContentSidePadding = 8.dp
    val isFoldable = containerSize.width / containerSize.height in 0.9F..1.1F ||
        hinge?.isVertical == true

    return when {
        isFoldable -> {
            val [listWidth, nowPlayingWidth] = if (hinge?.isVertical == true) {
                with(density) {
                    val leftPaneWidthPx = hinge.bounds.left
                    val rightPaneStartPx =
                        if (hinge.isOccluding) hinge.bounds.left else hinge.bounds.right

                    leftPaneWidthPx.toDp() to (containerSize.width - rightPaneStartPx.toDp())
                }
            } else {
                val paneWidth = containerSize.width / 2
                paneWidth to paneWidth
            }

            val mainContentPadding = PaddingValues(
                end = containerSize.width - listWidth
            )
            val mainContentPagePadding = PaddingValues(
                start = insets.calculateStartPadding(layoutDirection)
                    .coerceAtLeast(listContentSidePadding),
                end = listContentSidePadding,
                bottom = insets.calculateBottomPadding()
            )
            val breadcrumbsPadding = PaddingValues(
                start = insets.calculateStartPadding(layoutDirection),
                end = nowPlayingWidth + insets.calculateEndPadding(layoutDirection)
            )
            val searchBoxPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                start = insets.calculateStartPadding(layoutDirection),
                end = nowPlayingWidth + insets.calculateEndPadding(layoutDirection)
            )
            val toolbarPadding = PaddingValues(
                end = nowPlayingWidth - nowPlayingCornerSize
            )
            val toolbarContentPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                start = insets.calculateStartPadding(layoutDirection),
                end = nowPlayingCornerSize
            )
            MainLayout.Foldable(
                containerSize = containerSize,
                listContentMinSidePadding = listContentSidePadding,
                mainContentPadding = mainContentPadding,
                mainContentPagePadding = mainContentPagePadding,
                breadcrumbsPadding = breadcrumbsPadding,
                searchBoxPadding = searchBoxPadding,
                toolbarPadding = toolbarPadding,
                toolbarContentPadding = toolbarContentPadding,
                nowPlayingWidth = nowPlayingWidth,
                nowPlayingCornerSize = nowPlayingCornerSize,
                slimBrowseGridCellMinSize = 120.dp,
                galleryGridCellMinSize = 150.dp
            )
        }

        containerSize.width < containerSize.height -> {
            val collapsedNowPlayingHeight = 68.dp // 64dp sheet + 4dp progress indicator
            val mainContentPadding = PaddingValues(
                bottom = insets.calculateBottomPadding() +
                    collapsedNowPlayingHeight - nowPlayingCornerSize
            )
            val mainContentPagePadding = PaddingValues(
                start = insets.calculateStartPadding(layoutDirection)
                    .coerceAtLeast(listContentSidePadding),
                end = insets.calculateEndPadding(layoutDirection)
                    .coerceAtLeast(listContentSidePadding),
                bottom = nowPlayingCornerSize
            )
            val searchBoxPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                start = insets.calculateStartPadding(layoutDirection),
                end = insets.calculateEndPadding(layoutDirection)
            )
            val breadcrumbsPadding = PaddingValues(
                start = insets.calculateStartPadding(layoutDirection),
                end = insets.calculateEndPadding(layoutDirection)
            )
            val toolbarContentPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                start = insets.calculateStartPadding(layoutDirection),
                end = insets.calculateEndPadding(layoutDirection)
            )
            val isLargeContainer = windowSizeClass.isWidthAtLeastBreakpoint(
                WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND
            )
            MainLayout.Portrait(
                containerSize = containerSize,
                listContentMinSidePadding = listContentSidePadding,
                mainContentPadding = mainContentPadding,
                mainContentPagePadding = mainContentPagePadding,
                breadcrumbsPadding = breadcrumbsPadding,
                searchBoxPadding = searchBoxPadding,
                toolbarPadding = PaddingValues(),
                toolbarContentPadding = toolbarContentPadding,
                collapsedNowPlayingHeight = collapsedNowPlayingHeight,
                nowPlayingCornerSize = nowPlayingCornerSize,
                useGridForSlimBrowseItemsByDefault = isLargeContainer,
                slimBrowseGridCellMinSize = if (isLargeContainer) 160.dp else 120.dp,
                galleryGridCellMinSize = if (isLargeContainer) 180.dp else 150.dp
            )
        }

        else -> {
            val collapsedNowPlayingWidth = max(containerSize.width * 0.3F, 320.dp)
            val mainContentPadding = PaddingValues(
                end = collapsedNowPlayingWidth
            )
            val mainContentPagePadding = PaddingValues(
                start = insets.calculateStartPadding(layoutDirection)
                    .coerceAtLeast(listContentSidePadding),
                end = listContentSidePadding,
                bottom = insets.calculateBottomPadding()
            )
            val breadcrumbsPadding = PaddingValues(
                start = insets.calculateStartPadding(layoutDirection),
                end = collapsedNowPlayingWidth + insets.calculateEndPadding(layoutDirection)
            )
            val searchBoxPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                start = insets.calculateStartPadding(layoutDirection),
                end = collapsedNowPlayingWidth + insets.calculateEndPadding(layoutDirection)
            )
            val toolbarPadding = PaddingValues(
                end = collapsedNowPlayingWidth - nowPlayingCornerSize
            )
            val toolbarContentPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                start = insets.calculateStartPadding(layoutDirection),
                end = nowPlayingCornerSize
            )
            val isLargeContainer = windowSizeClass.isHeightAtLeastBreakpoint(
                WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND
            )
            MainLayout.Landscape(
                containerSize = containerSize,
                listContentMinSidePadding = listContentSidePadding,
                mainContentPadding = mainContentPadding,
                mainContentPagePadding = mainContentPagePadding,
                breadcrumbsPadding = breadcrumbsPadding,
                searchBoxPadding = searchBoxPadding,
                toolbarPadding = toolbarPadding,
                toolbarContentPadding = toolbarContentPadding,
                collapsedNowPlayingWidth = collapsedNowPlayingWidth,
                nowPlayingCornerSize = nowPlayingCornerSize,
                slimBrowseGridCellMinSize = if (isLargeContainer) 160.dp else 120.dp,
                galleryGridCellMinSize = if (isLargeContainer) 180.dp else 150.dp
            )
        }
    }
}

private fun Modifier.hideAndBlockInput(): Modifier = this
    .alpha(0F)
    .clearAndSetSemantics { }
    .focusProperties { canFocus = false }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                    .changes
                    .forEach { it.consume() }
            }
        }
    }

@Preview(widthDp = 360, heightDp = 800)
@Composable
fun MainActivityUiPreview() {
    val players = listOf(
        Player(
            id = PlayerId("00:11:22:33:44:55"),
            ip = "1.2.3.4",
            name = "First player",
            model = "Squeezebox",
            canPowerOff = true,
            connected = true
        ),
        Player(
            id = PlayerId("11:22:33:44:55::66"),
            ip = "1.2.3.5",
            name = "Second player",
            model = "Squeezebox",
            canPowerOff = true,
            connected = true
        )
    )
    val state = MainActivityState.Connected(
        serverConfig = ServerConfiguration(
            name = "Test",
            hostnameAndPort = "1.2.3.4:9000",
            username = null,
            password = null
        ),
        players = players,
        selectedPlayer = players[1]
    )

    val themeMode = remember { mutableStateOf(Preferences.AppThemeMode.SystemDefault) }
    val nowPlayingAccentMode = remember { mutableStateOf(Preferences.NowPlayingAccentMode.Tonal) }

    MainActivityUi(
        themeModeState = themeMode,
        nowPlayingAccentModeState = nowPlayingAccentMode,
        stateFlow = MutableStateFlow(state),
        forceGridForSlimBrowseItemsFlow = flowOf(false),
        localPlaybackEnabledFlow = flowOf(false),
        volumeChangeRequestFlow = MutableSharedFlow(),
        localNetworkPermissionRequiredFlow = MutableStateFlow(false)
    )
}
