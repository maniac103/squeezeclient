/*
 * This file is part of Squeeze Client, an Android client for the LMS music server.
 * Copyright (c) 2025 Danny Baumann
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

package de.maniac103.squeezeclient.service.localplayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import de.maniac103.squeezeclient.Preferences
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.cometd.ConnectionHelper
import de.maniac103.squeezeclient.cometd.ConnectionState
import de.maniac103.squeezeclient.extfuncs.getOrCreateNotificationChannel
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.PlayerStatus
import de.maniac103.squeezeclient.service.NotificationIds
import de.maniac103.squeezeclient.service.getOrCreateLocalPlayerId
import de.maniac103.squeezeclient.service.mediasession.MediaService
import de.maniac103.squeezeclient.ui.MainActivity
import de.maniac103.squeezeclient.ui.prefs.SettingsActivity
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Response
import org.koin.android.ext.android.inject
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

class LocalPlaybackService : LifecycleService() {
    private val preferences: Preferences by inject()
    private lateinit var slimproto: SlimprotoSocket
    private lateinit var player: LocalPlayer

    private var startupTimestampNanos = 0L

    private var slimprotoJob: Job? = null
    private var statusUpdateJob: Job? = null
    private val slimprotoStateFlow = MutableStateFlow<SlimprotoState>(SlimprotoState.Disconnected)

    private var sentTrackStartStatus = false
    private var sentBufferReady = false

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()

        slimproto = SlimprotoSocket(
            host = preferences.serverConfig.value?.url?.host,
            localPlayerId = preferences.getOrCreateLocalPlayerId(),
            deviceIdentifier = preferences.getOrCreateDeviceIdentifier()
        )
        player = LocalPlayer(
            this,
            onPlaybackReady = { buffering -> onPlaybackReady(buffering) },
            onPlaybackAdvancedToNextTrack = { onPlaybackAdvancedToNextTrack() },
            onPlaybackEnded = { streamEnded -> onPlaybackEnded(streamEnded) },
            onPlaybackError = { onPlaybackError() },
            onPauseStateChanged = { paused -> onPauseStateChanged(paused) },
            onPauseRequested = { onPauseRequested() },
            onPlaybackSuppressionChanged = { onPlaybackSuppressionChanged() },
            onDecoderLoadFinished = { onDecoderLoadFinished() },
            onDecodingFinished = { onDecodingFinished() },
            onHeadersReceived = { resp -> onHeadersReceived(resp) },
            onMetadataReceived = { title, artworkUri -> onMetadataReceived(title, artworkUri) }
        )
        startupTimestampNanos = System.nanoTime()

        runSlimproto()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                preferences.localPlayerVolumeMode.asFlow().collectLatest { volumeMode ->
                    val isFixedVolume = volumeMode == Preferences.LocalPlayerVolumeMode.Fixed
                    if (isFixedVolume != slimproto.useFixedVolume) {
                        restartSlimproto()
                    }
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                slimprotoStateFlow
                    .debounce(500.milliseconds)
                    .collectLatest { state ->
                        updateForegroundNotification(state)
                        if (state is SlimprotoState.PlayingOrPaused && !state.paused) {
                            MediaService.start(
                                context = this@LocalPlaybackService,
                                reason = MediaService.StartReason.LocalPlayerStart
                            )
                        }
                    }
            }
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onDestroy() {
        GlobalScope.launch {
            slimproto.disconnect()
        }
        player.release()
        super.onDestroy()
    }

    private fun onHeadersReceived(response: Response) = lifecycleScope.launch {
        slimproto.sendResponseReceived(response)
    }

    private fun onMetadataReceived(title: CharSequence, artworkUri: Uri?) = lifecycleScope.launch {
        slimproto.sendMediaMetaData(title, artworkUri)
        if (player.readyForPlaybackOrBuffering) {
            slimprotoStateFlow.emit(SlimprotoState.PlayingOrPaused(title, player.paused))
        }
    }

    private fun onPlaybackReady(buffering: Boolean) = lifecycleScope.launch {
        slimprotoStateFlow.emit(
            SlimprotoState.PlayingOrPaused(player.playingTitle, player.paused)
        )
        if (buffering && sentTrackStartStatus) {
            sendStatus(SlimprotoSocket.StatusType.OutputUnderrun)
            sentBufferReady = false
        } else if (!buffering) {
            if (!sentBufferReady) {
                sendStatus(SlimprotoSocket.StatusType.BufferReady)
                sentBufferReady = true
            }
            if (!player.paused) {
                handlePlaybackStart()
            }
        }
    }

    private fun onPlaybackAdvancedToNextTrack() = lifecycleScope.launch {
        sentTrackStartStatus = false
        handlePlaybackStart()
    }

    private fun onPauseStateChanged(paused: Boolean) = lifecycleScope.launch {
        slimprotoStateFlow.emit(
            SlimprotoState.PlayingOrPaused(player.playingTitle, paused)
        )
        if (!paused) {
            handlePlaybackStart()
        }
    }

    private fun onPlaybackEnded(streamEnded: Boolean) = lifecycleScope.launch {
        slimprotoStateFlow.emit(SlimprotoState.Stopped)
        sentTrackStartStatus = false
        sentBufferReady = false
        if (streamEnded) {
            sendStatus(SlimprotoSocket.StatusType.DecoderUnderrun)
            sendStatus(SlimprotoSocket.StatusType.AudioUnderrun)
        }
    }

    private fun onPlaybackError() = lifecycleScope.launch {
        sentTrackStartStatus = false
        sendStatus(SlimprotoSocket.StatusType.StreamingFailed)
    }

    private fun onPauseRequested() = lifecycleScope.launch {
        executeLocalPlayerRequest("pause requested") { helper, playerId ->
            helper.changePlaybackState(playerId, PlayerStatus.PlayState.Paused)
        }
    }

    private fun onPlaybackSuppressionChanged() = lifecycleScope.launch {
        sendStatus(SlimprotoSocket.StatusType.Timer(0))
    }

    private fun onDecoderLoadFinished() = lifecycleScope.launch {
        slimproto.sendDisconnect()
    }

    private fun onDecodingFinished() = lifecycleScope.launch {
        sendStatus(SlimprotoSocket.StatusType.DecoderUnderrun)
    }

    private suspend fun handlePlaybackStart() {
        if (!sentTrackStartStatus && player.readyForPlayback && !player.paused) {
            sendStatus(SlimprotoSocket.StatusType.TrackStarted)
            sentTrackStartStatus = true
        }
    }

    private suspend fun restartSlimproto() {
        slimproto.disconnect()
        slimprotoJob?.cancel()
        slimprotoJob?.join()
        runSlimproto()
    }

    private fun runSlimproto() {
        if (slimprotoJob != null) {
            throw IllegalStateException("Attempt to restart running slimproto")
        }
        slimprotoJob = connectAndRunSlimproto().also {
            it.invokeOnCompletion { slimprotoJob = null }
        }
    }

    private fun connectAndRunSlimproto() = lifecycleScope.launch {
        val useFixedVolume =
            preferences.localPlayerVolumeMode.value == Preferences.LocalPlayerVolumeMode.Fixed
        val scope = this

        slimprotoStateFlow.emit(SlimprotoState.Disconnected)
        while (scope.isActive) {
            var connected = false

            val isMeteredConnectionFlow = networkCapsFlow()
                .map { it?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) }
                .distinctUntilChanged()
            val formatPreferenceFlow = combine(
                isMeteredConnectionFlow,
                preferences.localPlayerWifiFormats.asFlow(),
                preferences.localPlayerMobileFormats.asFlow()
            ) { metered, wifiFormats, mobileFormats ->
                when (metered) {
                    null -> null
                    true -> mobileFormats
                    false -> wifiFormats
                }
            }

            formatPreferenceFlow
                .distinctUntilChanged()
                .collectLatest { formats ->
                    if (formats == null) {
                        Log.d(TAG, "No network connection for slimproto, waiting for change")
                        return@collectLatest
                    }

                    Log.d(TAG, "Got network (formats $formats), connecting Slimproto")
                    // Attempt server connection
                    while (scope.isActive && !connected) {
                        connected = slimproto.connect(useFixedVolume, formats)
                        if (!connected) {
                            delay(10.seconds)
                        }
                    }

                    // We're connected, send notification and start reading commands
                    slimprotoStateFlow.emit(SlimprotoState.Stopped)

                    // Make sure the server side volume control mode matches ours
                    scope.launch {
                        executeLocalPlayerRequest("update volume mode") { helper, playerId ->
                            helper.setVolumeControlEnabled(playerId, !useFixedVolume)
                        }
                    }

                    while (scope.isActive && connected) {
                        slimproto.readNextCommand()
                            .onSuccess { handleCommand(it) }
                            .onFailure {
                                Log.d(TAG, "Could not read command from socket", it)
                                connected = scope.isActive && slimproto.reconnect()
                            }
                    }
                    statusUpdateJob?.cancel()
                    slimprotoStateFlow.emit(SlimprotoState.Disconnected)
                }
        }
    }

    private fun networkCapsFlow() = callbackFlow {
        var current: Network? = null
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                current = network
                trySend(networkCapabilities)
                super.onCapabilitiesChanged(network, networkCapabilities)
            }

            override fun onLost(network: Network) {
                if (current == network) {
                    current = null
                    trySend(null)
                }
            }
        }

        val cm = getSystemService<ConnectivityManager>()
        cm?.registerDefaultNetworkCallback(callback)
        awaitClose { cm?.unregisterNetworkCallback(callback) }
    }

    private suspend fun executeLocalPlayerRequest(
        tag: String,
        block: suspend (ConnectionHelper, PlayerId) -> Unit
    ) {
        val playerId = slimproto.playerId
        val connectionHelper by inject<ConnectionHelper>()
        connectionHelper.connect()
        val connectedState = withTimeoutOrNull(2.seconds) {
            connectionHelper.state
                .filterIsInstance<ConnectionState.Connected>()
                .firstOrNull { state -> state.players.any { it.id == playerId } }
        }
        if (connectedState != null) {
            block(connectionHelper, playerId)
        } else {
            Log.w(TAG, "Could not connect to server for local player request $tag")
        }
    }

    @SuppressLint("InlinedApi")
    private fun updateForegroundNotification(state: SlimprotoState) {
        Log.d(TAG, "update notification with state $state")

        val channel = NotificationManagerCompat.from(this)
            .getOrCreateNotificationChannel(resources, NotificationIds.CHANNEL_LOCAL_PLAYBACK)

        val [title, content] = when (state) {
            is SlimprotoState.Disconnected -> Pair(
                getString(R.string.local_player_notification_title_disconnected),
                getString(
                    R.string.local_player_notification_content_disconnected,
                    slimproto.host
                )
            )

            is SlimprotoState.PlayingOrPaused if !state.paused && state.title != null ->
                Pair(
                    getString(R.string.local_player_notification_title_playing),
                    getString(R.string.local_player_notification_content_playing_title, state.title)
                )

            is SlimprotoState.PlayingOrPaused if !state.paused ->
                Pair(
                    getString(R.string.local_player_notification_title_playing),
                    getString(R.string.local_player_notification_content_playing)
                )

            else -> Pair(
                getString(R.string.local_player_notification_title_stopped),
                getString(R.string.local_player_notification_content_stopped)
            )
        }

        val contentIntentStack = arrayOf(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            Intent(this, SettingsActivity::class.java)
        )
        val contentIntent = PendingIntentCompat.getActivities(
            this,
            0,
            contentIntentStack,
            0,
            false
        )
        val notification = NotificationCompat.Builder(this, channel.id)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(contentIntent)
            .setSmallIcon(R.drawable.ic_logo_notification_24dp)
            .setOngoing(true)
            .build()

        ServiceCompat.startForeground(
            this,
            NotificationIds.LOCAL_PLAYBACK,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun sendStatus(type: SlimprotoSocket.StatusType) {
        val nowNanos = System.nanoTime()
        val elapsed = (nowNanos - startupTimestampNanos).toDuration(DurationUnit.NANOSECONDS)
        val [bufferFullness, bufferSize] = player.estimateBufferFullnessAndSize()

        slimproto.sendStatus(
            type,
            elapsed,
            player.readyForPlayback,
            player.determinePlaybackPosition(nowNanos),
            player.totalTransferredBytes,
            bufferFullness,
            bufferSize
        )

        // Make sure we send an update at least once per second while playing
        statusUpdateJob?.cancel()
        if (player.readyForPlayback && !player.paused) {
            statusUpdateJob = lifecycleScope.launch {
                delay(1.seconds)
                sendStatus(SlimprotoSocket.StatusType.Timer(0))
            }
        }
    }

    private suspend fun handleCommand(command: SlimprotoSocket.CommandPacket) {
        when (command) {
            is SlimprotoSocket.CommandPacket.AudioEnable -> {}

            is SlimprotoSocket.CommandPacket.AudioGain -> {
                // TODO: digital volume control?
                player.volume = (command.left + command.right) / 2
            }

            is SlimprotoSocket.CommandPacket.Continue -> {
                if (player.readyForPlaybackOrBuffering) {
                    player.paused = false
                }
            }

            is SlimprotoSocket.CommandPacket.StreamStart -> {
                sendStatus(SlimprotoSocket.StatusType.Connecting)
                if (!player.hasActiveStream) {
                    // new strm-s that replaces playback requires new STMs / STMl
                    sentTrackStartStatus = false
                    sentBufferReady = command.autoStart
                }
                player.play(
                    command.uri,
                    command.mimeType,
                    command.headers,
                    command.replayGain,
                    // In direct streaming case we need to wait for the
                    // continue packet before starting playback
                    command.autoStart && !command.directStreaming
                )
            }

            is SlimprotoSocket.CommandPacket.StreamPause -> {
                player.paused = true
                if (command.pauseInterval != null) {
                    delay(command.pauseInterval)
                    player.paused = false
                } else {
                    sendStatus(SlimprotoSocket.StatusType.StreamingPaused)
                }
            }

            is SlimprotoSocket.CommandPacket.StreamUnpause -> {
                val uptime = (System.nanoTime() - startupTimestampNanos)
                    .toDuration(DurationUnit.NANOSECONDS)
                val unpauseDelay = command.unpauseTimestamp - uptime
                if (unpauseDelay.isPositive()) {
                    Log.d(TAG, "Delaying unpause for $unpauseDelay ms")
                    delay(unpauseDelay)
                }
                sentBufferReady = true
                player.paused = false
                sendStatus(SlimprotoSocket.StatusType.StreamingResumed)
            }

            is SlimprotoSocket.CommandPacket.StreamSkipAhead -> {
                player.skipAhead(command.skipOverInterval)
            }

            is SlimprotoSocket.CommandPacket.StreamStop,
            is SlimprotoSocket.CommandPacket.StreamFlush -> {
                statusUpdateJob?.cancel()
                player.stop()
                sentTrackStartStatus = false
                sentBufferReady = false
                sendStatus(SlimprotoSocket.StatusType.AudioFlushed)
            }

            is SlimprotoSocket.CommandPacket.StreamStatus -> {
                sendStatus(SlimprotoSocket.StatusType.Timer(command.timestamp))
            }

            is SlimprotoSocket.CommandPacket.TriggerGetSetting -> {
                if (command.type == SlimprotoSocket.SettingType.PlayerName) {
                    // Trim \0 characters from saved setting that were written before
                    // the trimming code below was added
                    val name = preferences.localPlayerName.value?.trim('\u0000')
                        ?: "SqueezeClient - ${Build.MODEL}"
                    slimproto.sendSetSetting(command.type, name.toByteArray(Charsets.US_ASCII))
                }
            }

            is SlimprotoSocket.CommandPacket.SetSetting -> {
                if (command.type == SlimprotoSocket.SettingType.PlayerName) {
                    // The server sends the name 0 terminated; remove the termination before saving
                    val name = String(command.data).trim('\u0000')
                    Log.d(TAG, "Changing local player name to $name")
                    preferences.localPlayerName.update(name)
                }
            }

            else -> {
                Log.d(TAG, "unhandled command $command")
            }
        }
    }

    sealed class SlimprotoState {
        data object Disconnected : SlimprotoState()

        data object Stopped : SlimprotoState()

        data class PlayingOrPaused(val title: CharSequence?, val paused: Boolean) : SlimprotoState()
    }

    enum class StartSource {
        ActivityStart,
        PreferenceChange,
        BootCompletion
    }

    companion object : KoinComponent {
        private const val TAG = "LocalPlaybackService"

        fun triggerStartOrStop(context: Context, source: StartSource) {
            val preferences: Preferences = get()
            val workManager: WorkManager = get()
            val serviceIntent = Intent(context, LocalPlaybackService::class.java)
            val nm = NotificationManagerCompat.from(context)

            nm.cancel(NotificationIds.LOCAL_PLAYER_STARTUP)

            when {
                !preferences.localPlayerEnabled.value -> {
                    // Local player disabled -> service not needed
                    context.stopService(serviceIntent)
                }

                Build.VERSION.SDK_INT <= Build.VERSION_CODES.R -> {
                    // Avoid using the startup worker on Android 11 and older:
                    // - The restrictions mentioned below are not applicable there
                    // - Android 11 and older require getForegroundInfo() in the worker when
                    //   calling setExpedited() in the work request (see [1]), but we don't
                    //   want to show a notification.
                    //   [1] https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work#backwards-compat
                    context.startForegroundService(serviceIntent)
                }

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
                    source == StartSource.BootCompletion -> {
                    // On Android 17 and newer, we aren't allowed to launch services with
                    // audio playback without user interactions anymore [1]. All we can do is
                    // post a notification asking the user to start the app, which will trigger
                    // MainActivity to call back into here to trigger the actual service start.
                    // [1] https://developer.android.com/about/versions/17/changes/bg-audio#understanding-fgs

                    val hasNotificationPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED

                    if (hasNotificationPermission) {
                        val nm = NotificationManagerCompat.from(context)
                        val channel = nm.getOrCreateNotificationChannel(
                            res = context.resources,
                            info = NotificationIds.CHANNEL_MISCELLANEOUS
                        )

                        val contentIntent = PendingIntentCompat.getActivity(
                            context,
                            0,
                            Intent(context, MainActivity::class.java),
                            0,
                            false
                        )

                        val text =
                            context.getString(R.string.local_player_startup_notification_text)
                        val notificationBuilder = NotificationCompat.Builder(context, channel.id)
                            .setContentTitle(
                                context.getString(R.string.local_player_startup_notification_title)
                            )
                            .setContentText(text)
                            .setContentIntent(contentIntent)
                            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                            .setSmallIcon(R.drawable.ic_logo_notification_24dp)

                        nm.notify(NotificationIds.LOCAL_PLAYER_STARTUP, notificationBuilder.build())
                    }
                }

                else -> {
                    // On Android 12 and newer, use the startup worker:
                    // - Since Android 12 apps are not allowed to start foreground services from
                    //   background, see
                    //   https://developer.android.com/guide/components/foreground-services#background-start-restrictions
                    // - While our use case (startup from boot completed) was listed as exempted
                    //   there, it no longer is since Android 15, see
                    //   https://developer.android.com/about/versions/15/behavior-changes-15#fgs-boot-completed
                    val request = OneTimeWorkRequestBuilder<LocalPlayerStartupWorker>()
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .setConstraints(
                            Constraints.Builder()
                                .setRequiredNetworkType(NetworkType.CONNECTED)
                                .build()
                        )
                        .build()
                    workManager.enqueue(request)
                }
            }
        }
    }
}
