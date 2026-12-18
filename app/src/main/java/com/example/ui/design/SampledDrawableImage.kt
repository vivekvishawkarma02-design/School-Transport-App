package com.example.ui.design

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

/**
 * Computes the largest power-of-two `BitmapFactory.Options.inSampleSize` value that
 * keeps both decoded dimensions at or above [reqWidth] and [reqHeight].
 */
fun calculateInSampleSize(
    srcWidth: Int,
    srcHeight: Int,
    reqWidth: Int,
    reqHeight: Int
): Int {
    if (srcWidth <= 0 || srcHeight <= 0 || reqWidth <= 0 || reqHeight <= 0) return 1
    var inSampleSize = 1
    if (srcHeight > reqHeight || srcWidth > reqWidth) {
        val halfHeight = srcHeight / 2
        val halfWidth = srcWidth / 2
        while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize
}

internal fun decodeSampledBitmapPainterOrNull(
    resources: Resources,
    @DrawableRes resId: Int,
    reqWidthPx: Int,
    reqHeightPx: Int
): BitmapPainter? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(resources, resId, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

    val sampleSize = calculateInSampleSize(
        srcWidth = bounds.outWidth,
        srcHeight = bounds.outHeight,
        reqWidth = reqWidthPx,
        reqHeight = reqHeightPx
    )
    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        // Raster images in res/drawable/ default to mdpi (160 dpi). Disabling density
        // upscaling avoids inflating them 2x-3x before Compose crops to target bounds.
        inScaled = false
    }
    BitmapFactory.decodeResource(resources, resId, decodeOptions)
        ?.let { BitmapPainter(it.asImageBitmap()) }
}.getOrNull()

/**
 * Decodes a bundled raster drawable using `BitmapFactory` `inSampleSize` sized to
 * [targetWidth] x [targetHeight], remembering the result across recompositions and
 * falling back to [painterResource] if bitmap bounds cannot be decoded.
 */
@Composable
fun rememberSampledDrawablePainter(
    @DrawableRes resId: Int,
    targetWidth: Dp,
    targetHeight: Dp
): Painter {
    val resources = LocalContext.current.resources
    val density = LocalDensity.current
    val reqWidthPx = with(density) { targetWidth.roundToPx() }.coerceAtLeast(1)
    val reqHeightPx = with(density) { targetHeight.roundToPx() }.coerceAtLeast(1)
    val sampled = remember(resId, reqWidthPx, reqHeightPx) {
        decodeSampledBitmapPainterOrNull(resources, resId, reqWidthPx, reqHeightPx)
    }
    return sampled ?: painterResource(id = resId)
}
