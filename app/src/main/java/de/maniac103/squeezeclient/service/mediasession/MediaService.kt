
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

package de.maniac103.squeezeclient.service.mediasession

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import de.maniac103.squeezeclient.Preferences
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.cometd.ConnectionHelper
import de.maniac103.squeezeclient.cometd.ConnectionState
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.service.NotificationIds
import de.maniac103.squeezeclient.service.getOrCreateLocalPlayerId
import de.maniac103.squeezeclient.ui.MainActivity
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.koin.android.ext.android.inject

@OptIn(UnstableApi::class, ExperimentalTime::class)
class MediaService :
    MediaLibraryService(),
    Player.Listener,
    MediaLibraryService.MediaLibrarySession.Callback {
    private val connectionHelper: ConnectionHelper by inject()
    private val preferences: Preferences by inject()
    private val httpClient: OkHttpClient by inject()
    private lateinit var player: SqueezeboxMediaPlayer
    private lateinit var mediaSession: MediaLibrarySession
    private lateinit var libraryTree: LibraryTree
    private lateinit var subscriptions: LibrarySubscriptions
    private var lastDisconnectionTime: Instant? = null
    private var playerDisappearanceTime: Instant? = null
    private var lastPlayStopTime: Instant? = null
    private var delayedShutdownJob: Job? = null

    private val currentPlayerIdFlow = MutableStateFlow(CurrentPlayerState(null, false))
    private val isConnectedToServerFlow = MutableStateFlow(true)
    private val localPlayerId by lazy { preferences.getOrCreateLocalPlayerId() }
    private val connectedPlayerFlow = combine(
        currentPlayerIdFlow,
        isConnectedToServerFlow
    ) { playerState, connected -> playerState.playerId?.takeIf { connected } }
        .stateIn(lifecycleScope, SharingStarted.Eagerly, null)

    private val powerCommand = SessionCommand(SESSION_ACTION_POWER, Bundle.EMPTY)
    private val disconnectCommand = SessionCommand(SESSION_ACTION_DISCONNECT, Bundle.EMPTY)
    private lateinit var powerButton: CommandButton
    private lateinit var disconnectButton: CommandButton

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        player = SqueezeboxMediaPlayer(
            preferences = preferences,
            connectionHelper = connectionHelper,
            lifecycle = lifecycle,
            currentPlayerFlow = currentPlayerIdFlow.asStateFlow(),
            connectedToServerFlow = isConnectedToServerFlow.asStateFlow()
        ).apply {
            addListener(this@MediaService)
        }

        val channelInfo = NotificationIds.CHANNEL_MEDIA_CONTROL
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setNotificationId(NotificationIds.MEDIA_CONTTROL_SERVICE)
                .setChannelId(channelInfo.id)
                .setChannelName(channelInfo.nameResId)
                .build()
        )

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                connectionHelper.state.collectLatest { status ->
                    when (status) {
                        is ConnectionState.Disconnected -> handleDisconnection()
                        is ConnectionState.Connecting -> {}
                        is ConnectionState.Connected -> handleConnection(status)
                        is ConnectionState.ConnectionFailure -> handleDisconnection()
                    }
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                connectedPlayerFlow.collect { subscriptions.notifyChange() }
            }
        }
        updateCurrentPlayer(preferences.lastSelectedPlayer.value)

        powerButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(getString(R.string.notif_action_player_power))
            .setCustomIconResId(R.drawable.ic_power_24dp)
            .setSessionCommand(powerCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()
        disconnectButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(getString(R.string.notif_action_disconnect))
            .setCustomIconResId(R.drawable.ic_disconnect_24dp)
            .setSessionCommand(disconnectCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val activityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN),
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dataSourceFactory = DefaultDataSource.Factory(
            this,
            OkHttpDataSource.Factory(httpClient)
        )
        val bitmapLoader = DataSourceBitmapLoader.Builder(this)
            .setDataSourceFactory(dataSourceFactory)
            .build()
        mediaSession = MediaLibrarySession.Builder(this, player, this)
            .setMediaButtonPreferences(buildButtonPreferences())
            .setSessionActivity(activityIntent)
            .setBitmapLoader(CacheBitmapLoader(bitmapLoader))
            .build()

        subscriptions = LibrarySubscriptions(mediaSession)
        libraryTree = LibraryTree(this, connectionHelper, preferences)

        addSession(mediaSession)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                currentPlayerIdFlow
                    .map { it.isLocalPlayer }
                    .distinctUntilChanged()
                    .collect { updateCustomCommands() }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START_WITH_PLAYER) {
            val playerId = requireNotNull(
                IntentCompat.getParcelableExtra(intent, "playerId", PlayerId::class.java)
            )
            val forcePlayerChange = intent.getBooleanExtra("forcePlayerChange", true)
            if (currentPlayerIdFlow.value.playerId == null || forcePlayerChange) {
                updateCurrentPlayer(playerId)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    @OptIn(UnstableApi::class)
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (player.playbackState != Player.STATE_READY && !player.playWhenReady) {
            stopSelf()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        player.release()
        mediaSession.release()
        super.onDestroy()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    @OptIn(UnstableApi::class)
    override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo) =
        MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            .setAvailableSessionCommands(buildSessionCommands())
            .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
            .build()

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle
    ): ListenableFuture<SessionResult> = lifecycleScope.future {
        val result = when (customCommand.customAction) {
            SESSION_ACTION_DISCONNECT -> {
                stopSelf()
                SessionResult.RESULT_SUCCESS
            }

            SESSION_ACTION_POWER -> {
                connectedPlayerFlow.value?.let {
                    connectionHelper.togglePower(it)
                }
                SessionResult.RESULT_SUCCESS
            }

            else -> SessionResult.RESULT_ERROR_NOT_SUPPORTED
        }
        SessionResult(result)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        handlePlaybackStateChange()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        handlePlaybackStateChange()
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?
    ) = lifecycleScope.future {
        if (preferences.serverConfig.value == null) {
            LibraryResult.ofError(SessionError.ERROR_SESSION_SETUP_REQUIRED)
        } else {
            LibraryResult.ofItem(libraryTree.rootItem(), params)
        }
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?
    ) = lifecycleScope.future {
        libraryTree.getChildren(connectedPlayerFlow.value, parentId, page, pageSize)
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String
    ): ListenableFuture<LibraryResult<MediaItem>> =
        Futures.immediateFuture(libraryTree.getItem(mediaId))

    override fun onSubscribe(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<Void>> {
        val result = if (subscriptions.add(browser, parentId)) {
            LibraryResult.ofVoid(params)
        } else {
            LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }
        return Futures.immediateFuture(result)
    }

    override fun onUnsubscribe(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String
    ): ListenableFuture<LibraryResult<Void>> {
        subscriptions.remove(browser, parentId)
        return Futures.immediateFuture(LibraryResult.ofVoid())
    }

    override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
        subscriptions.removeAll(controller)
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<Void>> = lifecycleScope.future {
        val count = libraryTree.searchCount(query)
        session.notifySearchResultChanged(browser, query, count, params)
        LibraryResult.ofVoid(params)
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?
    ) = lifecycleScope.future {
        libraryTree.getSearchResult(connectedPlayerFlow.value, query, page, pageSize)
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ) = lifecycleScope.future {
        libraryTree.processSetMediaItems(connectedPlayerFlow.value, mediaItems, startIndex)
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>
    ) = lifecycleScope.future {
        libraryTree.processAddMediaItems(connectedPlayerFlow.value, mediaItems)
    }

    private fun handleConnection(status: ConnectionState.Connected) {
        // Update connection status first, because currentPlayer checked below
        // is updated on status changes
        isConnectedToServerFlow.value = true
        lastDisconnectionTime = null

        val connectedPlayers = status.players.filter { it.connected }
        val activePlayer = currentPlayerIdFlow.value.playerId
            ?.takeIf { id -> connectedPlayers.any { it.id == id } }

        when {
            activePlayer == null && connectedPlayers.isNotEmpty() ->
                updateCurrentPlayer(connectedPlayers[0].id)

            activePlayer != null && connectedPlayers.any { it.id == activePlayer } ->
                playerDisappearanceTime = null

            activePlayer != null && playerDisappearanceTime == null ->
                playerDisappearanceTime = Clock.System.now()
        }

        scheduleShutdownIfNeeded()
    }

    private fun handleDisconnection() {
        if (isConnectedToServerFlow.value) {
            lastDisconnectionTime = Clock.System.now()
            isConnectedToServerFlow.value = false
        }
        // Try reconnecting for some amount of time to handle short interruptions. If we can't
        // connect for longer amounts of time, stop retrying and shut down the service
        // (which in turn removes the media notification)
        connectionHelper.connect()
        scheduleShutdownIfNeeded()
    }

    private fun handlePlaybackStateChange() {
        if (player.isPlaying) {
            lastPlayStopTime = null
        } else if (lastPlayStopTime == null) {
            lastPlayStopTime = Clock.System.now()
        }

        scheduleShutdownIfNeeded()
    }

    private fun scheduleShutdownIfNeeded() {
        delayedShutdownJob?.cancel()
        delayedShutdownJob = null

        val shutdownDelayForDisappearedPlayer = playerDisappearanceTime?.let {
            PLAYER_DISAPPEAR_SHUTDOWN_DELAY - (Clock.System.now() - it)
        }
        val shutdownDelayForStoppedPlayer = lastPlayStopTime?.let {
            PLAYER_STOP_SHUTDOWN_DELAY - (Clock.System.now() - it)
        }
        val shutdownDelayForDisconnection = lastDisconnectionTime?.let {
            DISCONNECT_SHUTDOWN_DELAY - (Clock.System.now() - it)
        }

        val shutdownDelay = when {
            shutdownDelayForDisconnection != null -> shutdownDelayForDisconnection
            shutdownDelayForDisappearedPlayer != null -> shutdownDelayForDisappearedPlayer
            shutdownDelayForStoppedPlayer != null -> shutdownDelayForStoppedPlayer
            else -> null
        }

        if (shutdownDelay != null) {
            delayedShutdownJob = lifecycleScope.launch {
                delay(shutdownDelay)
                stopSelf()
            }
        }
    }

    private fun buildSessionCommands() =
        MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
            .buildUpon()
            .apply {
                if (!currentPlayerIdFlow.value.isLocalPlayer) {
                    add(powerCommand)
                    add(disconnectCommand)
                }
            }
            .build()

    private fun buildButtonPreferences() = when (currentPlayerIdFlow.value.isLocalPlayer) {
        true -> emptyList()
        false -> listOf(powerButton, disconnectButton)
    }

    private fun updateCustomCommands() {
        val commands = buildSessionCommands()
        mediaSession.connectedControllers.forEach { controller ->
            mediaSession.setAvailableCommands(
                controller,
                commands,
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            )
        }
        mediaSession.setMediaButtonPreferences(buildButtonPreferences())
    }

    private fun updateCurrentPlayer(playerId: PlayerId?) {
        currentPlayerIdFlow.value = CurrentPlayerState(playerId, playerId == localPlayerId)
    }

    companion object {
        private val ACTION_START_WITH_PLAYER = MediaService::class.java.name + ".startWithPlayer"

        private val DISCONNECT_SHUTDOWN_DELAY = 10.minutes
        private val PLAYER_STOP_SHUTDOWN_DELAY = 20.minutes
        private val PLAYER_DISAPPEAR_SHUTDOWN_DELAY = 30.seconds

        private const val SESSION_ACTION_POWER = "power"
        private const val SESSION_ACTION_DISCONNECT = "disconnect"

        fun start(context: Context, playerId: PlayerId, forcePlayerChange: Boolean) {
            val intent = Intent(context, MediaService::class.java).apply {
                action = ACTION_START_WITH_PLAYER
                putExtra("playerId", playerId)
                putExtra("forcePlayerChange", forcePlayerChange)
            }
            context.startForegroundService(intent)
        }
    }
}

data class CurrentPlayerState(val playerId: PlayerId?, val isLocalPlayer: Boolean)
