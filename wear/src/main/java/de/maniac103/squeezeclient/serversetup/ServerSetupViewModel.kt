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

package de.maniac103.squeezeclient.serversetup

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import de.maniac103.squeezeclient.ServerConfigStorage
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.wearapi.R
import de.maniac103.squeezeclient.wearapi.SyncServerConfigRequest
import de.maniac103.squeezeclient.wearapi.fillInServerConfig
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

sealed interface SetupState {
    data object Busy : SetupState

    data class Choose(val phone: Node?, val compatible: Boolean, val hasConfig: Boolean) :
        SetupState

    data class Manual(val config: ServerConfiguration?) : SetupState
}

class ServerSetupViewModel(
    private val application: Application,
    private val serverConfigStorage: ServerConfigStorage
) : AndroidViewModel(application) {
    private var job: Job? = null
    private val stateFlowInternal = MutableStateFlow<SetupState>(SetupState.Busy)
    val stateFlow = stateFlowInternal.asStateFlow()

    fun start() {
        job?.cancel()
        job = viewModelScope.launch {
            // Try to find phone with app installed
            stateFlowInternal.value = SetupState.Busy
            val capabilityClient = Wearable.getCapabilityClient(application)
            val caps = capabilityClient.getAllCapabilities(CapabilityClient.FILTER_REACHABLE)
                .await()
            val phoneAppCapInfo = caps[
                application.getString(R.string.phone_app_capability)
            ]
            val phoneAppNode = phoneAppCapInfo?.nodes?.firstOrNull()

            val versionCapInfo = caps[
                application.getString(R.string.wearapi_version_capability)
            ]

            val compatible = versionCapInfo?.nodes?.any { it.id == phoneAppNode?.id } == true

            stateFlowInternal.value = if (phoneAppNode != null && compatible) {
                val messageClient = Wearable.getMessageClient(application)
                val hasConfig = SyncServerConfigRequest().send(messageClient, phoneAppNode.id)
                val config = if (hasConfig) {
                    withTimeoutOrNull(5.seconds) {
                        serverConfigStorage.readConfigFromDataLayer(phoneAppNode.id)
                    }
                } else {
                    // no config on phone either
                    null
                }
                SetupState.Choose(phoneAppNode, true, config != null)
            } else {
                SetupState.Choose(phoneAppNode, compatible, false)
            }
        }
    }

    fun enterManually() {
        job?.cancel() // don't let a late sync interrupt typing
        stateFlowInternal.value = SetupState.Manual(serverConfigStorage.currentConfig)
    }

    fun submit(hostNameAndPort: String, username: String, password: String) {
        job?.cancel()
        job = viewModelScope.launch {
            val dataClient = Wearable.getDataClient(application)
            val request = PutDataMapRequest.create(SyncServerConfigRequest.DATA_ITEM_PATH)
                .apply {
                    dataMap.fillInServerConfig(
                        name = hostNameAndPort,
                        hostnameAndPort = hostNameAndPort,
                        username = username.takeIf { it.isNotEmpty() },
                        password = password.takeIf { it.isNotEmpty() }
                    )
                }
                .asPutDataRequest()
                .setUrgent()
            dataClient.putDataItem(request).await()

            val ourNodeId = Wearable.getNodeClient(application).localNode.await().id
            serverConfigStorage.updateSourceNodeId(ourNodeId)
        }
    }

    fun updateSourceNode(nodeId: String?) = viewModelScope.launch {
        serverConfigStorage.updateSourceNodeId(nodeId)
    }
}
