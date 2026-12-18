package ru.mesh.expressive.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class M3PressMorphShapeTest {
    private val density = Density(density = 1f)

    @Test
    fun circleButtonAt40dpMorphsTo8dpWhenPressed() {
        val size = Size(120f, 40f)

        val rest = M3PressMorphShape(CircleShape, progress = 0f)
            .createOutline(size, LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(20f, rest.roundRect.topLeftCornerRadius.x, 0.01f)

        val pressed = M3PressMorphShape(CircleShape, progress = 1f)
            .createOutline(size, LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(8f, pressed.roundRect.topLeftCornerRadius.x, 0.01f)
        assertEquals(8f, pressed.roundRect.topRightCornerRadius.x, 0.01f)
        assertEquals(8f, pressed.roundRect.bottomRightCornerRadius.x, 0.01f)
        assertEquals(8f, pressed.roundRect.bottomLeftCornerRadius.x, 0.01f)
    }

    @Test
    fun medium56dpAndLarge96dpButtonsFollowM3PressedCornerTokens() {
        val shape = M3PressMorphShape(RoundedCornerShape(percent = 50), progress = 1f)

        val medium = shape.createOutline(Size(180f, 56f), LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(12f, medium.roundRect.topLeftCornerRadius.x, 0.01f)

        val large = shape.createOutline(Size(220f, 96f), LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(16f, large.roundRect.topLeftCornerRadius.x, 0.01f)
    }

    @Test
    fun connectedButtonGroupAsymmetricCornersMorphSmoothly() {
        val firstShape = RoundedCornerShape(
            topStart = CornerSize(50),
            bottomStart = CornerSize(50),
            topEnd = CornerSize(8.dp),
            bottomEnd = CornerSize(8.dp)
        )
        val size = Size(100f, 40f)

        val mid = computeMorphedCorners(firstShape, size, LayoutDirection.Ltr, density, progress = 0.5f)
        assertEquals(14f, mid.topLeft, 0.01f)
        assertEquals(11f, mid.topRight, 0.01f)

        val pressed = computeMorphedCorners(firstShape, size, LayoutDirection.Ltr, density, progress = 1f)
        assertEquals(8f, pressed.topLeft, 0.01f)
        assertEquals(14f, pressed.topRight, 0.01f)
        assertTrue(pressed.topRight > 8f)
    }
}
