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

package de.maniac103.squeezeclient.playerdetails

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.android.horologist.images.base.paintable.Paintable
import com.kmpalette.rememberPaletteState
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.palette.rememberDynamicScheme
import com.materialkolor.palettes.TonalPalette
import de.maniac103.squeezeclient.model.ServerConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
class ArtworkBitmaps(val display: ImageBitmap, val palette: ImageBitmap) : Paintable {
    @Composable
    override fun rememberPainter(): Painter = remember(display) {
        BitmapPainter(display)
    }
}

@Composable
fun rememberArtworkBitmaps(
    serverConfig: ServerConfiguration,
    artworkUrl: String?
): ArtworkBitmaps? {
    val context = LocalContext.current
    val request = remember(context, artworkUrl, serverConfig) {
        artworkUrl
            ?.let { serverConfig.url.resolve(it)?.toString() ?: it }
            ?.let { absoluteUrl ->
                ImageRequest.Builder(context)
                    .data(absoluteUrl)
                    .allowHardware(false)
                    .apply {
                        serverConfig.credentialsAsAuthorizationHeader?.let {
                            httpHeaders(NetworkHeaders.Builder().set("Authorization", it).build())
                        }
                    }
                    .build()
            }
    }

    var bitmaps by remember { mutableStateOf<ArtworkBitmaps?>(null) }
    LaunchedEffect(request) {
        bitmaps = request
            ?.let { SingletonImageLoader.get(context).execute(request) as? SuccessResult }
            ?.let {
                withContext(Dispatchers.Default) {
                    val full = it.image.toBitmap()
                    val small = it.image.toBitmap(96, 96)
                    ArtworkBitmaps(full.asImageBitmap(), small.asImageBitmap())
                }
            }
    }

    return bitmaps
}

@Composable
fun ArtworkTheme(
    artwork: ArtworkBitmaps?,
    fallbackSeed: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit
) {
    val palette = rememberPaletteState()
    LaunchedEffect(artwork) {
        if (artwork != null) {
            palette.generate(artwork.palette)
        } else {
            palette.reset()
        }
    }

    val scheme = rememberDynamicScheme(
        palette = palette,
        fallback = fallbackSeed,
        isDark = true
    )

    val colorScheme = remember(scheme) {
        scheme.toWearColorScheme()
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

private fun DynamicScheme.toWearColorScheme(): ColorScheme {
    fun TonalPalette.c(tone: Int) = Color(tone(tone))
    return ColorScheme(
        primary = primaryPalette.c(85),
        primaryDim = primaryPalette.c(70),
        onPrimary = primaryPalette.c(10),
        primaryContainer = primaryPalette.c(30),
        onPrimaryContainer = primaryPalette.c(90),
        secondary = secondaryPalette.c(85),
        secondaryDim = secondaryPalette.c(70),
        onSecondary = secondaryPalette.c(10),
        secondaryContainer = secondaryPalette.c(30),
        onSecondaryContainer = secondaryPalette.c(90),
        tertiary = tertiaryPalette.c(85),
        tertiaryDim = tertiaryPalette.c(70),
        onTertiary = tertiaryPalette.c(10),
        tertiaryContainer = tertiaryPalette.c(30),
        onTertiaryContainer = tertiaryPalette.c(90),
        surfaceContainerLow = neutralPalette.c(10),
        surfaceContainer = neutralPalette.c(15),
        surfaceContainerHigh = neutralPalette.c(20),
        onSurface = neutralPalette.c(95),
        onSurfaceVariant = neutralVariantPalette.c(80),
        outline = neutralVariantPalette.c(60),
        outlineVariant = neutralVariantPalette.c(30),
        background = Color.Black,
        onBackground = Color.White
    )
}
