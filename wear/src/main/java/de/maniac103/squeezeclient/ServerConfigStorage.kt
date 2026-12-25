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

package de.maniac103.squeezeclient

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Wearable
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.wearapi.SyncServerConfigRequest
import de.maniac103.squeezeclient.wearapi.TransferredServerConfig
import de.maniac103.squeezeclient.wearapi.toTransferredServerConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed class ServerConfigState {
    data object Loading : ServerConfigState()

    data object Unset : ServerConfigState()

    data class Present(val config: ServerConfiguration) : ServerConfigState()
}

class ServerConfigStorage(application: Application) {
    private val dataClient by lazy { Wearable.getDataClient(application) }
    private val prefs = application.getSharedPreferences("serverconfig", Context.MODE_PRIVATE)
    private val stateFlowInternal = MutableStateFlow<ServerConfigState>(ServerConfigState.Loading)

    private val sourceFlow = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PREF_KEY_SOURCE_NODE_ID) {
                channel.trySend(prefs.getString(PREF_KEY_SOURCE_NODE_ID, null))
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        channel.send(prefs.getString(PREF_KEY_SOURCE_NODE_ID, null))
        awaitClose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    private val dataLayerTriggerFlow = callbackFlow {
        val dataItemListener = DataClient.OnDataChangedListener {
            channel.trySend(true)
        }
        dataClient.addListener(dataItemListener)
        channel.send(true)
        awaitClose {
            dataClient.removeListener(dataItemListener)
        }
    }

    val stateFlow = stateFlowInternal.asStateFlow()
    val currentConfig get() = (stateFlow.value as? ServerConfigState.Present)?.config

    suspend fun monitorDataLayer() {
        val dataLayerFlow = combine(
            sourceFlow,
            dataLayerTriggerFlow
        ) { source, _ -> readConfigFromDataLayer(source) }
        dataLayerFlow.collect { config ->
            val state = when (config) {
                null -> ServerConfigState.Unset
                else -> ServerConfigState.Present(config)
            }
            stateFlowInternal.emit(state)
        }
    }

    suspend fun readConfigFromDataLayer(sourceNodeId: String?) =
        dataClient.getDataItems(SyncServerConfigRequest.buildDataItemUri(sourceNodeId))
            .await()
            .filterNotNull()
            .map { it.toTransferredServerConfiguration() }
            .sortedBy { it?.timestamp }
            .lastOrNull()
            ?.toServerConfiguration()

    suspend fun updateSourceNodeId(nodeId: String?) = withContext(Dispatchers.Default) {
        prefs.edit {
            putString(PREF_KEY_SOURCE_NODE_ID, nodeId)
        }
    }

    private fun TransferredServerConfig.toServerConfiguration() = ServerConfiguration(
        name,
        hostnameAndPort,
        username,
        password
    )

    companion object {
        const val PREF_KEY_SOURCE_NODE_ID = "source_node_id"
    }
}
