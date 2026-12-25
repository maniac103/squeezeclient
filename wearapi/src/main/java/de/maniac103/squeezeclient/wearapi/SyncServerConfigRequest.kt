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

package de.maniac103.squeezeclient.wearapi

import android.net.Uri
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.PutDataRequest
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.tasks.await

class SyncServerConfigRequest {
    suspend fun send(messageClient: MessageClient, nodeId: String): Boolean {
        val response = messageClient.sendRequest(nodeId, REQUEST_PATH, null).await()
        return response[0].toInt() != 0
    }

    companion object {
        const val DATA_ITEM_PATH = "/wear/serverconfig"
        const val REQUEST_PATH = "/wear/syncserverconfig"

        fun buildDataItemUri(nodeId: String?): Uri = Uri.Builder()
            .scheme(PutDataRequest.WEAR_URI_SCHEME)
            .apply { nodeId?.let { authority(it) } }
            .path(DATA_ITEM_PATH)
            .build()
    }
}

fun DataMap.fillInServerConfig(
    name: String,
    hostnameAndPort: String,
    username: String?,
    password: String?
) {
    putString("name", name)
    putString("host", hostnameAndPort)
    username?.let { putString("user", it) }
    password?.let { putString("password", it) }
    putLong("timestamp", Clock.System.now().toEpochMilliseconds())
}

data class TransferredServerConfig(
    val name: String,
    val hostnameAndPort: String,
    val username: String?,
    val password: String?,
    val timestamp: Instant
)

fun DataItem.toTransferredServerConfiguration(): TransferredServerConfig? {
    val dataMap = DataMapItem.fromDataItem(this).dataMap
    val name = dataMap.getString("name")
    val hostnameAndPort = dataMap.getString("host")?.takeIf { it.isNotEmpty() }
    val username = dataMap.getString("user")
    val password = dataMap.getString("password")
    val timestamp = dataMap.getLong("timestamp")
        .takeIf { it > 0 }
        ?.let { Instant.fromEpochMilliseconds(it) }
    return if (name != null && hostnameAndPort != null && timestamp != null) {
        TransferredServerConfig(name, hostnameAndPort, username, password, timestamp)
    } else {
        null
    }
}
