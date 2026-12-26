package com.sansi.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sansi.app.data.DreamFitMode
import com.sansi.app.data.DreamOrientation
import com.sansi.app.data.DreamTone
import com.sansi.app.ui.theme.LocalZenPalette
import kotlin.math.roundToInt

fun resolveComposeToneFilter(tone: DreamTone): ColorFilter? {
    return when (tone) {
        DreamTone.VIVID -> null
        DreamTone.MUTED -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.68f) })
        DreamTone.MONO -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
}

/**
 * Editorial Mat Frame supporting:
 * - Landscape 16:9 postcard
 * - Square 1:1 Polaroid
 * - Portrait 3:4 Polaroid bookmark (with vertical focalY crop offset)
 * - Uncropped full-fit (CONTAIN) for tall 9:16 text screenshots / countdown cards
 * Plus optional Serif motto in the lower mat.
 */
@Composable
fun ZenDreamFrame(
    bitmap: Bitmap?,
    motto: String,
    orientation: DreamOrientation,
    fitMode: DreamFitMode,
    focalY: Int,
    tone: DreamTone,
    modifier: Modifier = Modifier,
    showMotto: Boolean = true,
) {
    val palette = LocalZenPalette.current
    val trimmedMotto = motto.trim()

    if (bitmap == null) {
        if (showMotto && trimmedMotto.isNotEmpty()) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ZenDivider()
                Text(
                    text = "“$trimmedMotto”",
                    color = palette.fg,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    lineHeight = 29.sp,
                    letterSpacing = 0.9.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                )
                ZenDivider()
            }
        }
        return
    }

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val colorFilter = remember(tone) { resolveComposeToneFilter(tone) }
    val outerShape = RoundedCornerShape(18.dp)
    val innerShape = RoundedCornerShape(10.dp)

    val frameWidthMod = when {
        fitMode == DreamFitMode.CONTAIN -> Modifier.widthIn(max = 320.dp)
        orientation == DreamOrientation.PORTRAIT -> Modifier.width(196.dp)
        orientation == DreamOrientation.SQUARE -> Modifier.width(216.dp)
        else -> Modifier.fillMaxWidth()
    }

    Column(
        modifier = modifier
            .then(frameWidthMod)
            .clip(outerShape)
            .background(palette.bg)
            .border(1.dp, palette.border, outerShape)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (fitMode == DreamFitMode.CONTAIN) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "梦想目标图",
                contentScale = ContentScale.Fit,
                colorFilter = colorFilter,
                modifier = Modifier
                    .heightIn(max = 220.dp)
                    .clip(innerShape)
                    .border(1.dp, palette.border, innerShape),
            )
        } else {
            val slotMod = when (orientation) {
                DreamOrientation.PORTRAIT -> Modifier.size(width = 162.dp, height = 216.dp)
                DreamOrientation.SQUARE -> Modifier.size(192.dp)
                DreamOrientation.LANDSCAPE -> Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            }
            Box(
                modifier = slotMod
                    .clip(innerShape)
                    .border(1.dp, palette.border, innerShape),
            ) {
                FocalCroppedBitmapCanvas(
                    imageBitmap = imageBitmap,
                    focalYPercent = focalY,
                    colorFilter = colorFilter,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }

        if (showMotto && trimmedMotto.isNotEmpty()) {
            Text(
                text = trimmedMotto,
                color = palette.fg,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.8.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, start = 6.dp, end = 6.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun FocalCroppedBitmapCanvas(
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap,
    focalYPercent: Int,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val srcW = imageBitmap.width.toFloat()
        val srcH = imageBitmap.height.toFloat()
        val dstW = size.width
        val dstH = size.height
        if (srcW <= 0f || srcH <= 0f || dstW <= 0f || dstH <= 0f) return@Canvas

        val scale = maxOf(dstW / srcW, dstH / srcH)
        val cropW = (dstW / scale).coerceAtMost(srcW)
        val cropH = (dstH / scale).coerceAtMost(srcH)

        val srcX = ((srcW - cropW) * 0.5f).roundToInt().coerceAtLeast(0)
        val fy = (focalYPercent.coerceIn(0, 100) / 100f)
        val srcY = ((srcH - cropH) * fy).roundToInt().coerceAtLeast(0)

        drawIntoCanvas {
            drawImage(
                image = imageBitmap,
                srcOffset = IntOffset(srcX, srcY),
                srcSize = IntSize(cropW.roundToInt().coerceAtLeast(1), cropH.roundToInt().coerceAtLeast(1)),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                colorFilter = colorFilter,
            )
        }
    }
}
