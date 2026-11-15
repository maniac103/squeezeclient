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

package de.maniac103.squeezeclient.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.maniac103.squeezeclient.Preferences
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.collectAsStateWithLifecycle
import de.maniac103.squeezeclient.cometd.ConnectionHelper
import de.maniac103.squeezeclient.extfuncs.enableEdgeToEdge
import de.maniac103.squeezeclient.extfuncs.requestPermission
import de.maniac103.squeezeclient.model.DownloadRequestData
import de.maniac103.squeezeclient.service.DownloadWorker
import de.maniac103.squeezeclient.service.localplayer.LocalPlaybackService
import de.maniac103.squeezeclient.service.mediasession.MediaService
import de.maniac103.squeezeclient.ui.composables.DialogHost
import de.maniac103.squeezeclient.ui.maincontent.MainActivityUi
import de.maniac103.squeezeclient.ui.maincontent.MainActivityViewModel
import de.maniac103.squeezeclient.ui.maincontent.SelectedPlayerState
import de.maniac103.squeezeclient.ui.playermanagement.PlayerManagementActivity
import de.maniac103.squeezeclient.ui.prefs.SettingsActivity
import de.maniac103.squeezeclient.ui.serversetup.ServerSetupActivity
import de.maniac103.squeezeclient.ui.slideshow.ImageViewActivity
import de.maniac103.squeezeclient.ui.theme.AppTheme
import kotlin.getValue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {
    private val preferences: Preferences by inject()
    private val volumeChangeRequestFlow = MutableSharedFlow<Int>()
    private val localNetworkPermissionRequiredFlow = MutableStateFlow(false)
    private val dialogHost = DialogHost()
    private val viewModel by viewModel<MainActivityViewModel>()

    private var selectedPlayerState: SelectedPlayerState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (preferences.serverConfig.value == null) {
            val intent = ServerSetupActivity.createIntent(this, false)
            startActivity(intent)
            finish()
            return
        }

        setContent {
            val themeModeState = preferences.appTheme.collectAsStateWithLifecycle()
            val nowPlayingAccentModeState =
                preferences.nowPlayingAccentMode.collectAsStateWithLifecycle()

            AppTheme(mode = themeModeState.value) {
                MainActivityUi(
                    themeModeState = themeModeState,
                    nowPlayingAccentModeState = nowPlayingAccentModeState,
                    volumeChangeRequestFlow = volumeChangeRequestFlow,
                    localNetworkPermissionRequiredFlow = localNetworkPermissionRequiredFlow,
                    onGalleryItemSelected = { image ->
                        val intent = ImageViewActivity.createIntent(this, image)
                        startActivity(intent)
                    },
                    onDownloadSelected = { download ->
                        triggerDownload(download)
                    },
                    onWebLinkSelected = { _, link ->
                        val intent = CustomTabsIntent.Builder().build()
                        intent.launchUrl(this, link)
                    },
                    onOpenServerSetup = {
                        val intent = ServerSetupActivity.createIntent(this, true)
                        startActivity(intent)
                    },
                    onManagePlayers = {
                        startActivity(Intent(this, PlayerManagementActivity::class.java))
                    },
                    onOpenSettings = {
                        startActivity(Intent(this, SettingsActivity::class.java))
                    },
                    onRequestLocalNetworkPermission = {
                        lifecycleScope.launch {
                            requestLocalNetworkPermission()
                        }
                    }
                )
                dialogHost.Render()
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.selectedPlayerStateFlow.collect { state ->
                    selectedPlayerState = state
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            localNetworkPermissionRequiredFlow.value = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_LOCAL_NETWORK
            ) == PackageManager.PERMISSION_DENIED
        }
        LocalPlaybackService.triggerStartOrStop(
            context = this,
            source = LocalPlaybackService.StartSource.ActivityStart
        )
    }

    override fun onStop() {
        val selectedPlayerState = selectedPlayerState
        if (selectedPlayerState?.isPlaying == true && !isChangingConfigurations) {
            MediaService.start(this, MediaService.StartReason.ActivityStop)
        }
        super.onStop()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val useVolumeKeys = preferences.useVolumeButtonsForPlayerVolume.value
        val hasVolumeControl = selectedPlayerState?.hasVolumeControl == true

        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP if useVolumeKeys && hasVolumeControl -> {
                adjustVolume(1)
                true
            }

            KeyEvent.KEYCODE_VOLUME_DOWN if useVolumeKeys && hasVolumeControl -> {
                adjustVolume(-1)
                true
            }

            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun adjustVolume(direction: Int) = lifecycleScope.launch {
        val stepSize = preferences.volumeStepSize.value
        volumeChangeRequestFlow.emit(direction * stepSize)
    }

    private fun triggerDownload(data: DownloadRequestData) = lifecycleScope.launch {
        if (!requestNotificationPermissionForDownload()) {
            return@launch
        }
        val connectionHelper: ConnectionHelper = get()
        val items = connectionHelper.fetchSongInfosForDownload(data)
        DownloadWorker.enqueue(items)
    }

    @Suppress("RedundantIf")
    private suspend fun requestNotificationPermissionForDownload(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            // Don't need runtime permission in that case
            return true
        }

        return requestPermission(
            dialogHost = dialogHost,
            permission = Manifest.permission.POST_NOTIFICATIONS,
            rationaleDialogTextResId = R.string.download_permission_rationale_message,
            rationaleDialogCancelButtonTextResId = R.string.download_permission_rationale_cancel
        )
    }

    @SuppressLint("InlinedApi")
    private suspend fun requestLocalNetworkPermission() {
        val granted = requestPermission(
            dialogHost = dialogHost,
            permission = Manifest.permission.ACCESS_LOCAL_NETWORK,
            rationaleDialogTextResId =
                R.string.local_network_permission_rationale_message,
            rationaleDialogCancelButtonTextResId =
                R.string.local_player_notification_permission_rationale_cancel
        )
        if (granted) {
            localNetworkPermissionRequiredFlow.value = false
        } else {
            finish()
        }
    }
}
