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

package de.maniac103.squeezeclient.ui.prefs

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import de.maniac103.squeezeclient.Preferences
import de.maniac103.squeezeclient.R
import de.maniac103.squeezeclient.collectAsStateWithLifecycle
import de.maniac103.squeezeclient.ui.composables.RadioButtonTextRow
import de.maniac103.squeezeclient.ui.composables.ResourceIconButton
import kotlin.enums.enumEntries
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

data class GroupEntryPosition(val index: Int, val size: Int)

class PreferenceGroupScope {
    val entries = mutableListOf<@Composable (GroupEntryPosition) -> Unit>()

    fun entry(content: @Composable (GroupEntryPosition) -> Unit) {
        entries.add(content)
    }
}

@Composable
fun PreferenceGroup(title: String, content: PreferenceGroupScope.() -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    modifier = Modifier.padding(horizontal = 8.dp)
) {
    val scope = PreferenceGroupScope().apply(content)
    val entries = scope.entries

    Text(
        text = title,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(16.dp)
    )
    entries.forEachIndexed { index, entry ->
        key(index) {
            entry(GroupEntryPosition(index, entries.size))
        }
    }
}

@Composable
fun Preference(
    position: GroupEntryPosition,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    content: @Composable () -> Unit
) = SegmentedListItem(
    shapes = ListItemDefaults.segmentedShapes(position.index, position.size),
    modifier = modifier,
    onClick = onClick,
    content = content
)

@Composable
fun PreferenceText(title: String, summary: String?, modifier: Modifier = Modifier) = Column(
    modifier = modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMediumEmphasized
    )
    if (summary != null) {
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SwitchPreference(
    position: GroupEntryPosition,
    title: String,
    summaryProvider: @Composable (Boolean) -> String?,
    onInterceptValueChange: suspend (Boolean) -> Boolean = { true },
    preference: Preferences.Preference<Boolean>
) {
    val checked by preference.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val handleUpdate = { newValue: Boolean ->
        scope.launch {
            if (onInterceptValueChange(newValue)) {
                preference.update(newValue)
            }
        }
        Unit
    }

    Preference(
        position = position,
        onClick = { handleUpdate(!checked) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreferenceText(
                title = title,
                summary = summaryProvider(checked),
                modifier = Modifier
                    .weight(1F)
                    .padding(end = 16.dp)
            )
            Switch(
                checked = checked,
                onCheckedChange = { newValue -> handleUpdate(newValue) },
                thumbContent = {
                    val resId = if (checked) R.drawable.ic_check_24dp else R.drawable.ic_close_24dp
                    Icon(
                        imageVector = ImageVector.vectorResource(resId),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize)
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
inline fun <reified T : Enum<T>> ListPreference(
    position: GroupEntryPosition,
    title: String,
    crossinline labelProvider: @Composable (T) -> String,
    crossinline summaryProvider: @Composable (T) -> String?,
    preference: Preferences.Preference<T>
) {
    val value by preference.collectAsStateWithLifecycle()
    var selectionShown by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Preference(
        position = position,
        onClick = { selectionShown = true }
    ) {
        PreferenceText(
            title = title,
            summary = summaryProvider(value),
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (selectionShown) {
        ModalBottomSheet(
            onDismissRequest = { selectionShown = false }
        ) {
            Column {
                Text(
                    text = title,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                )
                enumEntries<T>().forEach { entry ->
                    RadioButtonTextRow(
                        text = labelProvider(entry),
                        selected = value == entry,
                        onClick = {
                            scope.launch {
                                preference.update(entry)
                                selectionShown = false
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SliderPreference(
    position: GroupEntryPosition,
    title: String,
    summaryProvider: @Composable (Int) -> String?,
    minValue: Int,
    maxValue: Int,
    preference: Preferences.Preference<Int>
) = Preference(
    position = position
) {
    val value by preference.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Column {
        PreferenceText(
            title = title,
            summary = summaryProvider(value)
        )

        val sliderState = rememberSliderState(
            value = value.toFloat(),
            steps = maxValue - minValue - 1,
            trackRange = minValue.toFloat()..maxValue.toFloat()
        )
        val interactionSource = remember { MutableInteractionSource() }

        Slider(
            state = sliderState,
            interactionSource = interactionSource,
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(12.dp)
                )
            },
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interactionSource,
                    thumbSize = DpSize(4.dp, 32.dp)
                )
            },
            onValueChange = { newValue ->
                sliderState.value = newValue
                scope.launch {
                    preference.update(newValue.toInt())
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalPlayerFormatsPreference(
    position: GroupEntryPosition,
    title: String,
    summaryProvider: @Composable (List<Preferences.LocalPlayerAudioFormat>) -> String?,
    preference: Preferences.Preference<List<Preferences.LocalPlayerAudioFormat>>
) {
    val value by preference.collectAsStateWithLifecycle()
    var selectionShown by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Preference(
        position = position,
        onClick = { selectionShown = true }
    ) {
        PreferenceText(
            title = title,
            summary = summaryProvider(value),
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (selectionShown) {
        data class FormatItem(val format: Preferences.LocalPlayerAudioFormat, val selected: Boolean)

        val items = remember {
            mutableStateListOf<FormatItem>().apply {
                value.forEach { add(FormatItem(it, true)) }
                Preferences.LocalPlayerAudioFormat.entries
                    .filter { it !in value }
                    .forEach { add(FormatItem(it, false)) }
            }
        }

        ModalBottomSheet(
            onDismissRequest = {
                scope.launch {
                    preference.update(items.filter { it.selected }.map { it.format })
                }
                selectionShown = false
            }
        ) {
            val hapticFeedback = LocalHapticFeedback.current
            val state = rememberLazyListState()
            val reorderableLazyListState = rememberReorderableLazyListState(state) { from, to ->
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                items.add(to.index, items.removeAt(from.index))
            }

            val defaultColors = ListItemDefaults.segmentedColors()
            val colors = ListItemDefaults.segmentedColors(
                contentColor = defaultColors.disabledContentColor,
                containerColor = defaultColors.disabledContainerColor,
                trailingContentColor = defaultColors.disabledTrailingContentColor,
                leadingContentColor = defaultColors.disabledLeadingContentColor
            )

            Text(
                text = title,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            )

            LazyColumn(
                state = state,
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.format }
                ) { index, item ->
                    ReorderableItem(
                        reorderableLazyListState,
                        key = item.format
                    ) {
                        val shapes = ListItemDefaults.segmentedShapes(index, items.size)
                        val interactionSource = remember { MutableInteractionSource() }

                        SegmentedListItem(
                            shapes = shapes,
                            colors = colors,
                            checked = item.selected,
                            onCheckedChange = { checked ->
                                // Make sure there's always at least one supported format
                                if (checked || items.count { it.selected } >= 2) {
                                    items[index] = item.copy(selected = checked)
                                }
                            },
                            interactionSource = interactionSource,
                            leadingContent = {
                                val drawableResId = when (item.selected) {
                                    true -> R.drawable.ic_check_box_24dp
                                    false -> R.drawable.ic_cross_box_24dp
                                }
                                Icon(
                                    imageVector = ImageVector.vectorResource(drawableResId),
                                    contentDescription = null
                                )
                            },
                            trailingContent = {
                                ResourceIconButton(
                                    drawableResId = R.drawable.ic_drag_handle_24dp,
                                    contentDescriptionResId =
                                        R.string.content_description_drag_audio_format,
                                    onClick = {},
                                    modifier = Modifier.draggableHandle(
                                        interactionSource = interactionSource,
                                        onDragStarted = {
                                            hapticFeedback.performHapticFeedback(
                                                HapticFeedbackType.GestureThresholdActivate
                                            )
                                        },
                                        onDragStopped = {
                                            hapticFeedback.performHapticFeedback(
                                                HapticFeedbackType.GestureEnd
                                            )
                                        }
                                    )
                                )
                            },
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Text(text = stringResource(item.format.labelResId))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_info_24dp),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = stringResource(R.string.settings_local_player_audio_formats_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Preview
@Composable
fun WidgetPreview() {
    PreferenceGroup(title = "Group title") {
        entry { position ->
            val enumPref = object : Preferences.Preference<Preferences.LocalPlayerVolumeMode> {
                override val value = Preferences.LocalPlayerVolumeMode.PlayerOnly

                override fun asFlow() = flowOf(Preferences.LocalPlayerVolumeMode.PlayerOnly)

                override suspend fun update(newValue: Preferences.LocalPlayerVolumeMode) {}
            }
            ListPreference(
                position = position,
                title = "List title",
                labelProvider = { value -> value.prefValue },
                summaryProvider = { value -> "Some description text for list widget: $value" },
                preference = enumPref
            )
        }

        entry { position ->
            val intPref = object : Preferences.Preference<Int> {
                override val value = 3

                override fun asFlow() = flowOf(3)

                override suspend fun update(newValue: Int) {}
            }
            SliderPreference(
                position = position,
                title = "Slider title",
                summaryProvider = { value ->
                    "Some description text for the slider widget: $value"
                },
                minValue = 1,
                maxValue = 5,
                preference = intPref
            )
        }

        entry { position ->
            val booleanPref = object : Preferences.Preference<Boolean> {
                override val value = true

                override fun asFlow() = flowOf(true)

                override suspend fun update(newValue: Boolean) {}
            }
            SwitchPreference(
                position = position,
                title = "Switch title",
                summaryProvider = { value ->
                    "Some description text for the switch widget: $value. " +
                        "This is a very long text that requires wrap around."
                },
                preference = booleanPref
            )
        }

        entry { position ->
            val formatPref =
                object : Preferences.Preference<List<Preferences.LocalPlayerAudioFormat>> {
                    override val value = listOf(
                        Preferences.LocalPlayerAudioFormat.Flac,
                        Preferences.LocalPlayerAudioFormat.Mp3
                    )

                    override fun asFlow() = flowOf(value)

                    override suspend fun update(
                        newValue: List<Preferences.LocalPlayerAudioFormat>
                    ) {}
                }
            LocalPlayerFormatsPreference(
                position = position,
                title = "Formats title",
                summaryProvider = { value ->
                    "Enabled formats: ${value.joinToString(", ") }"
                },
                preference = formatPref
            )
        }
    }
}
