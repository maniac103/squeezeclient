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

package de.maniac103.squeezeclient.composables

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight

@Composable
fun TransformingLazyColumnItemScope.ListHeader(
    transformationSpec: TransformationSpec,
    content: @Composable () -> Unit
) = ListHeader(
    content = { content() },
    modifier = Modifier
        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding)
        .transformedHeight(this, transformationSpec),
    transformation = SurfaceTransformation(transformationSpec)
)

@Composable
fun TransformingLazyColumnItemScope.ListHeader(
    title: String,
    transformationSpec: TransformationSpec
) = ListHeader(
    transformationSpec = transformationSpec,
    content = { Text(title) }
)
