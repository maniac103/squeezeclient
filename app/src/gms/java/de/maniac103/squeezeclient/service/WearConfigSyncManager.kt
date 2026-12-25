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

package de.maniac103.squeezeclient.service

import android.app.Application
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import de.maniac103.squeezeclient.Preferences
import de.maniac103.squeezeclient.model.ServerConfiguration
import de.maniac103.squeezeclient.wearapi.SyncServerConfigRequest
import de.maniac103.squeezeclient.wearapi.fillInServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class WearConfigSyncManager(
    application: Application,
    private val preferences: Preferences,
    scope: CoroutineScope
) {
    private val dataClient by lazy { Wearable.getDataClient(application) }
    private val nodeClient by lazy { Wearable.getNodeClient(application) }

    init {
        scope.launch {
            preferences.serverConfig.asFlow().collect { config ->
                publishConfig(config)
            }
        }
    }

    suspend fun publishLatestConfig(): Boolean {
        val config = preferences.serverConfig.value
        publishConfig(config)
        return config != null
    }

    private suspend fun publishConfig(config: ServerConfiguration?) {
        if (config == null) {
            val ourNodeId = nodeClient.localNode.await().id
            dataClient
                .deleteDataItems(SyncServerConfigRequest.buildDataItemUri(ourNodeId))
                .await()
        } else {
            val request = PutDataMapRequest.create(SyncServerConfigRequest.DATA_ITEM_PATH)
                .apply {
                    dataMap.fillInServerConfig(
                        name = config.name,
                        hostnameAndPort = config.hostnameAndPort,
                        username = config.username,
                        password = config.password
                    )
                }
                .asPutDataRequest()
                .setUrgent()
            dataClient.putDataItem(request).await()
        }
    }
}
