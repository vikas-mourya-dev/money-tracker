package com.vbm.money.tracker.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val MoneyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp), // cards
    large = RoundedCornerShape(24.dp), // bottom sheets
    extraLarge = RoundedCornerShape(32.dp),
)
