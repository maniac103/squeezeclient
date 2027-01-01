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

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.view.inputmethod.EditorInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.concurrent.futures.await
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.OpenOnPhoneDialog
import androidx.wear.compose.material3.OpenOnPhoneDialogDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.openOnPhoneDialogCurvedText
import androidx.wear.input.RemoteInputIntentHelper
import androidx.wear.input.wearableExtender
import androidx.wear.remote.interactions.RemoteActivityHelper
import androidx.wear.tooling.preview.devices.WearDevices
import com.google.android.gms.wearable.Node
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.composables.ListHeader
import de.maniac103.squeezeclient.composables.ListRowButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun ServerSetupScreen(viewModel: ServerSetupViewModel = koinViewModel(), onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        viewModel.start()
    }

    ServerSetupScreen(
        stateFlow = viewModel.stateFlow,
        onUpdateConfigSourceNode = { nodeId ->
            viewModel.updateSourceNode(nodeId)
            onDone()
        },
        onStartManualConfig = viewModel::enterManually,
        onEnterServerDetails = { hostNameAndPort, user, password ->
            viewModel.submit(hostNameAndPort, user, password)
            onDone()
        },
        onPhoneSetupStarted = onDone
    )
}

@Composable
fun ServerSetupScreen(
    stateFlow: StateFlow<SetupState>,
    onUpdateConfigSourceNode: (String?) -> Unit,
    onStartManualConfig: () -> Unit,
    onEnterServerDetails: (String, String, String) -> Unit,
    onPhoneSetupStarted: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val state = stateFlow.collectAsStateWithLifecycle().value
    val context = LocalContext.current
    val transformationSpec = rememberTransformationSpec()
    val listState = rememberTransformingLazyColumnState()

    LaunchedEffect(state) {
        if (state is SetupState.Manual) {
            url = state.config?.hostnameAndPort ?: ""
            user = state.config?.username ?: ""
            password = state.config?.password ?: ""
        }
    }

    ScreenScaffold(
        scrollState = listState
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = state is SetupState.Busy,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
            }

            TransformingLazyColumn(
                state = listState,
                contentPadding = contentPadding
            ) {
                item {
                    ListHeader(
                        title = stringResource(R.string.server_settings_header),
                        transformationSpec = transformationSpec
                    )
                }

                when (state) {
                    is SetupState.Busy -> {}

                    is SetupState.Choose -> {
                        item {
                            when {
                                state.phone == null -> {
                                    DisabledActionButton(
                                        labelResId = R.string.serversetup_action_use_phone,
                                        secondaryLabel = stringResource(
                                            R.string.serversetup_reason_no_phone_app
                                        ),
                                        transformationSpec = transformationSpec
                                    )
                                }

                                state.state == PhoneState.Unreachable -> {
                                    DisabledActionButton(
                                        labelResId = R.string.serversetup_action_use_phone,
                                        secondaryLabel = stringResource(
                                            R.string.serversetup_reason_phone_not_reachable,
                                            state.phone.displayName
                                        ),
                                        transformationSpec = transformationSpec
                                    )
                                }

                                state.state == PhoneState.Incompatible -> {
                                    DisabledActionButton(
                                        labelResId = R.string.serversetup_action_use_phone,
                                        secondaryLabel = stringResource(
                                            R.string.serversetup_reason_phone_app_outdated
                                        ),
                                        transformationSpec = transformationSpec
                                    )
                                }

                                !state.hasConfig -> {
                                    var showConfirmation by remember { mutableStateOf(false) }

                                    ActionButton(
                                        labelResId = R.string.serversetup_action_setup_phone,
                                        secondaryLabel = state.phone.displayName,
                                        transformationSpec = transformationSpec,
                                        onClick = {
                                            scope.launch {
                                                showConfirmation = openOnPhone(context, state.phone)
                                            }
                                        }
                                    )

                                    val confirmationText = OpenOnPhoneDialogDefaults.text
                                    val confirmationStyle =
                                        OpenOnPhoneDialogDefaults.curvedTextStyle
                                    OpenOnPhoneDialog(
                                        visible = showConfirmation,
                                        onDismissRequest = {
                                            showConfirmation = false
                                            onPhoneSetupStarted()
                                        },
                                        curvedText = {
                                            openOnPhoneDialogCurvedText(
                                                text = confirmationText,
                                                style = confirmationStyle
                                            )
                                        }
                                    )
                                }

                                else -> {
                                    ActionButton(
                                        labelResId = R.string.serversetup_action_use_phone,
                                        secondaryLabel = state.phone.displayName,
                                        transformationSpec = transformationSpec,
                                        onClick = { onUpdateConfigSourceNode(state.phone.id) }
                                    )
                                }
                            }
                        }

                        item {
                            ActionButton(
                                labelResId = R.string.serversetup_action_manual,
                                onClick = onStartManualConfig,
                                transformationSpec = transformationSpec
                            )
                        }
                    }

                    is SetupState.Manual -> {
                        item {
                            InputButton(
                                labelResId = R.string.serversetup_field_ip_address,
                                value = url,
                                onValueChange = { url = it.trim() },
                                transformationSpec = transformationSpec
                            )
                        }
                        item {
                            val unsetValue = stringResource(R.string.serversetup_value_not_set)
                            InputButton(
                                labelResId = R.string.serversetup_field_user,
                                value = user.ifEmpty { unsetValue },
                                onValueChange = { user = it.trim() },
                                transformationSpec = transformationSpec
                            )
                        }
                        item {
                            val unsetValue = stringResource(R.string.serversetup_value_not_set)
                            InputButton(
                                labelResId = R.string.serversetup_field_password,
                                value = "•".repeat(password.length).ifEmpty { unsetValue },
                                onValueChange = { password = it },
                                transformationSpec = transformationSpec
                            )
                        }
                        item {
                            ActionButton(
                                labelResId = R.string.serversetup_action_connect,
                                transformationSpec = transformationSpec,
                                onClick = { onEnterServerDetails(url, user, password) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.ActionButton(
    labelResId: Int,
    secondaryLabel: String? = null,
    transformationSpec: TransformationSpec,
    enabled: Boolean = true,
    onClick: () -> Unit
) = ListRowButton(
    label = stringResource(labelResId),
    secondLine = secondaryLabel?.let { { Text(it) } },
    iconResId = null,
    colors = ButtonDefaults.buttonColors(),
    onClick = onClick,
    enabled = enabled,
    transformationSpec = transformationSpec
)

@Composable
private fun TransformingLazyColumnItemScope.DisabledActionButton(
    labelResId: Int,
    secondaryLabel: String,
    transformationSpec: TransformationSpec
) = ActionButton(
    labelResId = labelResId,
    secondaryLabel = secondaryLabel,
    enabled = false,
    transformationSpec = transformationSpec,
    onClick = {}
)

@Composable
private fun TransformingLazyColumnItemScope.InputButton(
    labelResId: Int,
    value: String,
    onValueChange: (String) -> Unit,
    transformationSpec: TransformationSpec
) {
    val label = stringResource(labelResId)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.let { RemoteInput.getResultsFromIntent(it) }
            ?.getCharSequence("value")?.let { onValueChange(it.toString()) }
    }
    ListRowButton(
        label = label,
        secondLine = { Text(value) },
        iconResId = null,
        colors = ButtonDefaults.filledTonalButtonColors(),
        onClick = {
            val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
            val input = RemoteInput.Builder("value")
                .setLabel(label)
                .setChoices(emptyArray())
                .wearableExtender {
                    setEmojisAllowed(false)
                    setInputActionType(EditorInfo.IME_ACTION_DONE)
                }
                .build()
            RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(input))
            launcher.launch(intent)
        },
        transformationSpec = transformationSpec
    )
}

private suspend fun openOnPhone(context: Context, phone: Node): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, "sqc://server-setup".toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .setPackage(context.packageName)
    return try {
        RemoteActivityHelper(context)
            .startRemoteActivity(intent, phone.id)
            .await()
        true
    } catch (_: RemoteActivityHelper.RemoteIntentException) {
        false
    }
}

@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
fun ServerSetupPreview() {
    val phone = object : Node {
        override fun getId() = "abcdef"

        override fun getDisplayName() = "My phone"

        override fun isNearby() = true
    }

    ServerSetupScreen(
        stateFlow = MutableStateFlow(
            SetupState.Choose(phone, PhoneState.Available, hasConfig = false)
        ),
        onUpdateConfigSourceNode = {},
        onStartManualConfig = {},
        onEnterServerDetails = { _, _, _ -> },
        onPhoneSetupStarted = {}
    )
}
