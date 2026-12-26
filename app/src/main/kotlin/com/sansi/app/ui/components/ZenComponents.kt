package com.sansi.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sansi.app.data.LocalGuardStore
import com.sansi.app.ui.theme.LocalZenPalette

@Composable
fun ZenBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    borderHighlight: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalZenPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val base = modifier
        .clip(shape)
        .background(palette.bg)
        .border(1.dp, if (borderHighlight) palette.fg else palette.border, shape)
    val finalModifier = if (onClick != null) base.clickable(onClick = onClick) else base
    Column(
        modifier = finalModifier,
        content = content,
    )
}

@Composable
fun ZenDivider(modifier: Modifier = Modifier) {
    val palette = LocalZenPalette.current
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = palette.border,
    )
}

@Composable
fun ZenSectionLabel(text: String, modifier: Modifier = Modifier) {
    val palette = LocalZenPalette.current
    Text(
        text = text,
        color = palette.muted,
        fontSize = 12.sp,
        letterSpacing = 1.2.sp,
        fontFamily = FontFamily.SansSerif,
        modifier = modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
fun ZenSerifTitle(
    text: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val palette = LocalZenPalette.current
    Text(
        text = text,
        color = palette.fg,
        style = if (large) {
            MaterialTheme.typography.headlineLarge
        } else {
            MaterialTheme.typography.headlineMedium
        },
        modifier = modifier,
    )
}

@Composable
fun ZenMutedDesc(
    text: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    val palette = LocalZenPalette.current
    Text(
        text = text,
        color = palette.muted,
        fontSize = 12.sp,
        lineHeight = 22.sp,
        letterSpacing = 1.0.sp,
        fontFamily = FontFamily.SansSerif,
        textAlign = textAlign,
        modifier = modifier,
    )
}

@Composable
fun ZenPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
) {
    val palette = LocalZenPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.28f)
            .clip(shape)
            .background(palette.primaryBg)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = palette.primaryFg,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            fontFamily = FontFamily.SansSerif,
        )
    }
}

@Composable
fun ZenOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
) {
    val palette = LocalZenPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(palette.bg)
            .border(1.dp, palette.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = palette.fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.7.sp,
            fontFamily = FontFamily.SansSerif,
        )
    }
}

@Composable
fun ZenPillToggle(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current
    val shape = RoundedCornerShape(50)
    val bgColor = if (active) palette.primaryBg else palette.bg
    val borderColor = if (active) palette.primaryBg else palette.border
    val textColor = if (active) palette.primaryFg else palette.muted

    Box(
        modifier = modifier
            .height(28.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            fontFamily = FontFamily.SansSerif,
        )
    }
}

@Composable
fun ZenOptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current
    val shape = RoundedCornerShape(50)
    val bgColor = if (selected) palette.primaryBg else palette.bg
    val borderColor = if (selected) palette.primaryBg else palette.border
    val textColor = if (selected) palette.primaryFg else palette.muted

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            letterSpacing = 0.6.sp,
            fontFamily = FontFamily.SansSerif,
        )
    }
}

@Composable
fun ZenRadioDot(checked: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalZenPalette.current
    Box(
        modifier = modifier
            .size(18.dp)
            .border(1.dp, if (checked) palette.fg else palette.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(palette.fg),
            )
        }
    }
}

@Composable
fun ZenPermCheck(granted: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalZenPalette.current
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (granted) palette.primaryBg else palette.bg)
            .border(1.dp, if (granted) palette.primaryBg else palette.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (granted) {
            Text(
                text = "✓",
                color = palette.primaryFg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun ZenAppIconBox(
    packageName: String,
    appName: String,
    store: LocalGuardStore,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current
    val shape = RoundedCornerShape(12.dp)
    val imageBitmap by produceState<ImageBitmap?>(
        initialValue = store.getCachedIconBitmap(packageName),
        key1 = packageName,
    ) {
        if (value == null) {
            value = store.loadAppIconBitmap(packageName)
        }
    }

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(shape)
            .background(palette.bg)
            .border(1.dp, palette.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = imageBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = appName,
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
        } else {
            Text(
                text = appName.take(1),
                color = palette.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
            )
        }
    }
}

@Composable
fun ZenRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalZenPalette.current
    val rowMod = modifier
        .fillMaxWidth()
        .background(palette.bg)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 18.dp, vertical = 16.dp)

    Row(
        modifier = rowMod,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = verticalAlignment,
    ) {
        content()
    }
}
