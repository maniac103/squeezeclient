/*
 * This file is part of Squeeze Client, an Android client for the LMS music server.
 * Copyright (c) 2024 Danny Baumann
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 *  GNU General Public License as published by the Free Software Foundation,
 *   either version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 *  without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *  See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program.
 * If not, see <http://www.gnu.org/licenses/>.
 */

package de.maniac103.squeezeclient.service

import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ServiceLifecycleDispatcher
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.WearableListenerService
import de.maniac103.squeezeclient.Preferences
import de.maniac103.squeezeclient.cometd.ConnectionHelper
import de.maniac103.squeezeclient.cometd.ConnectionState
import de.maniac103.squeezeclient.model.PlayerId
import de.maniac103.squeezeclient.model.PlayerStatus
import de.maniac103.squeezeclient.service.mediasession.MediaService
import de.maniac103.squeezeclient.wearapi.StartMediaServiceRequest
import de.maniac103.squeezeclient.wearapi.StopMediaServiceRequest
import de.maniac103.squeezeclient.wearapi.SyncServerConfigRequest
import de.maniac103.squeezeclient.wearapi.asStartMediaServiceRequest
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.tasks.asTask
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.android.inject

class WearListenerService :
    WearableListenerService(),
    LifecycleOwner {
    private val dispatcher = ServiceLifecycleDispatcher(this)
    private val connectionHelper: ConnectionHelper by inject()
    private val preferences: Preferences by inject()
    override val lifecycle: Lifecycle get() = dispatcher.lifecycle

    override fun onCreate() {
        dispatcher.onServicePreSuperOnCreate()
        super.onCreate()
    }

    override fun onDestroy() {
        dispatcher.onServicePreSuperOnDestroy()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        dispatcher.onServicePreSuperOnStart()
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onRequest(nodeId: String, path: String, data: ByteArray): Task<ByteArray?>? {
        val deferred = when (path) {
            SyncServerConfigRequest.REQUEST_PATH -> lifecycleScope.async {
                val syncManager by inject<WearConfigSyncManager>()
                val hasConfig = syncManager.publishLatestConfig()
                ByteArray(1) { if (hasConfig) 1 else 0 }
            }

            StartMediaServiceRequest.PATH -> lifecycleScope.async {
                val success = handleStartMediaService(data.asStartMediaServiceRequest())
                ByteArray(1) { if (success) 1 else 0 }
            }

            StopMediaServiceRequest.PATH -> lifecycleScope.async {
                handleStopMediaService()
                ByteArray(0)
            }

            else -> null
        }
        return deferred?.asTask() ?: super.onRequest(nodeId, path, data)
    }

    private suspend fun handleStartMediaService(request: StartMediaServiceRequest): Boolean {
        val playerId = PlayerId(request.playerId)
        MediaService.start(
            context = this,
            reason = MediaService.StartReason.RemotePlayerSwitchRequest,
            playerId = playerId
        )
        // Make sure the selected player is playing, as otherwise
        // the media notification doesn't appear on Wear
        connectionHelper.connect()
        val result = withTimeoutOrNull(ACTION_TIMEOUT) {
            // Wait for connection to be ready before sending start command
            val connectedState = connectionHelper.state
                .mapNotNull { it as? ConnectionState.Connected }
                .first()
            val playerIsKnown = connectedState.players.any { it.id == playerId }
            if (playerIsKnown) {
                preferences.lastSelectedPlayer.update(playerId)
                connectionHelper.changePlaybackState(playerId, PlayerStatus.PlayState.Playing)
            }
            playerIsKnown
        }
        return result == true
    }

    private fun handleStopMediaService() {
        val intent = Intent(this, MediaService::class.java)
        stopService(intent)
    }

    companion object {
        private val ACTION_TIMEOUT = 5.seconds
    }
}
