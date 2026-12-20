package com.chosenplayer.tv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chosenplayer.tv.ui.theme.*

@Composable
fun TvMarqueeText(
    text: String,
    isFocused: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight? = null
) {
    val mod = if (isFocused) {
        modifier.basicMarquee(
            iterations = Int.MAX_VALUE,
            initialDelayMillis = 450,
            velocity = 42.dp
        )
    } else {
        modifier
    }
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
        modifier = mod
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvFocusCardStateful(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    selected: Boolean = false,
    containerColor: Color = NavySurface,
    focusedContainerColor: Color = FocusBg,
    cornerRadius: Dp = 12.dp,
    focusedScale: Float = 1.0f,
    content: @Composable BoxScope.(isFocused: Boolean) -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bg = if (selected) SelectedBg else containerColor
    val border = if (selected) {
        BorderStroke(1.8.dp, TurqBright)
    } else {
        BorderStroke(1.dp, NavyBorder.copy(alpha = 0.8f))
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        color = bg,
        contentColor = TextPrimary,
        border = border
    ) {
        CompositionLocalProvider(LocalContentColor provides TextPrimary) {
            Box {
                content(selected)
            }
        }
    }
}

@Composable
fun TvFocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    selected: Boolean = false,
    containerColor: Color = NavySurface,
    focusedContainerColor: Color = FocusBg,
    cornerRadius: Dp = 12.dp,
    focusedScale: Float = 1.0f,
    content: @Composable BoxScope.() -> Unit
) {
    TvFocusCardStateful(
        onClick = onClick,
        modifier = modifier,
        onLongClick = onLongClick,
        onFocused = onFocused,
        selected = selected,
        containerColor = containerColor,
        focusedContainerColor = focusedContainerColor,
        cornerRadius = cornerRadius,
        focusedScale = focusedScale
    ) { _ ->
        content()
    }
}

@Composable
fun TvActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = TurqAccent,
    contentColor: Color = Color.White,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(10.dp)
    val bg = if (enabled) accentColor else NavySurface.copy(alpha = 0.5f)
    val fg = when {
        !enabled -> TextMuted
        accentColor == RoyalGold && activeThemePreset == AppThemePreset.OBSIDIAN -> Color.White
        else -> contentColor
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 40.dp),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, Color.White.copy(alpha = if (enabled) 0.22f else 0.08f))
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (icon != null) {
                    Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                }
                if (text.isNotEmpty()) {
                    Text(
                        text = text,
                        color = fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun TvNavRailButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badge: String? = null,
    collapsed: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val bg = if (selected) TurqAccent.copy(alpha = 0.55f) else NavyCardIdle
    val fg = if (selected) Color.White else TextSecondary
    val border = if (selected) {
        BorderStroke(1.8.dp, TurqBright)
    } else {
        BorderStroke(1.dp, NavyBorder.copy(alpha = 0.7f))
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .defaultMinSize(minHeight = 44.dp),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = border
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            if (collapsed) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
                    Text(
                        text = label,
                        color = fg,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!badge.isNullOrBlank()) {
                        Text(
                            text = badge,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalGoldLight
                        )
                    }
                }
            }
        }
    }
}
