package com.vbm.money.tracker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vbm.money.tracker.core.designsystem.icon.ScribbleGlyph
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons

/** "#E53935" -> Color, or null when the text isn't a colour. */
fun parseHexColor(hex: String?): Color? {
    val digits = hex?.removePrefix("#") ?: return null
    val value = digits.toLongOrNull(16) ?: return null
    return when (digits.length) {
        6 -> Color(0xFF000000 or value)
        8 -> Color(value)
        else -> null
    }
}

/** Colour of a category or source in the current theme: its own colour, softened for dark mode. */
@Composable
fun accentFor(hex: String?): Color {
    val base = parseHexColor(hex) ?: MaterialTheme.colorScheme.primary
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (dark) Color.White.copy(alpha = 0.35f).compositeOver(base) else base
}

/** A scribble icon on a soft circle of the category's colour. */
@Composable
fun CategoryIcon(
    iconKey: String?,
    colorHex: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    glyph: ScribbleGlyph = ScribbleIcons.forKey(iconKey),
) {
    val accent = accentFor(colorHex)
    Box(
        modifier.size(size).background(accent.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        ScribbleIcon(glyph, contentDescription = null, tint = accent, size = size * 0.55f)
    }
}
