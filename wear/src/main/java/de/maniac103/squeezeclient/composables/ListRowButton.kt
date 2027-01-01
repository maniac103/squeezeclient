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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonColors
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight

@Composable
fun TransformingLazyColumnItemScope.ListRowButton(
    label: String,
    secondLine: (@Composable () -> Unit)? = null,
    iconResId: Int?,
    enabled: Boolean = true,
    colors: ButtonColors,
    transformationSpec: TransformationSpec,
    onClick: () -> Unit
) = Button(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier
        .fillMaxWidth()
        .transformedHeight(this, transformationSpec)
        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
    transformation = SurfaceTransformation(transformationSpec),
    colors = colors,
    label = { Text(label) },
    secondaryLabel = secondLine?.let { { it() } },
    icon = iconResId?.let {
        {
            Icon(
                imageVector = ImageVector.vectorResource(iconResId),
                contentDescription = null
            )
        }
    }
)
