package com.meloberry.android.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Crisp geometric shape hierarchy matching Meloberry Desktop's calm hairline aesthetic
 * while staying touch-friendly on Android phones and tablets.
 */
object MeloberryShapeTokens {
    val Chip = RoundedCornerShape(6.dp)
    val Control = RoundedCornerShape(10.dp)
    val SegmentedTrack = RoundedCornerShape(10.dp)
    val SegmentedItem = RoundedCornerShape(7.dp)
    val IconTile = RoundedCornerShape(10.dp)
    val Card = RoundedCornerShape(14.dp)
    val StudyCard = RoundedCornerShape(18.dp)
    val TopEdgeTab = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
    val Dialog = RoundedCornerShape(16.dp)
    val Sheet = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val Pill = RoundedCornerShape(999.dp)
}

val MeloberryShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(18.dp)
)
