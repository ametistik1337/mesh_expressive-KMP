package ru.mesh.expressive.ui.components

import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

actual class LiveBackdropBlurState {
    var contentNode: Any? = null
    var blurredNode: Any? = null
    var sourcePosInRoot: Offset = Offset.Zero
    var blurRadiusPx: Float = 0f
}

@Composable
actual fun rememberLiveBackdropBlurState(blurRadiusDp: Float): LiveBackdropBlurState? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || blurRadiusDp <= 0.5f) {
        return null
    }
    val density = LocalDensity.current
    val radiusPx = with(density) { blurRadiusDp.dp.toPx() }.coerceIn(1f, 80f)
    val state = remember {
        LiveBackdropBlurState().apply {
            contentNode = RenderNode("liveBackdropContent")
            blurredNode = RenderNode("liveBackdropBlurred")
        }
    }
    state.blurRadiusPx = radiusPx
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (state.blurredNode as? RenderNode)?.setRenderEffect(
            RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
        )
    }
    return state
}

actual fun Modifier.liveBackdropSource(state: LiveBackdropBlurState?): Modifier = composed {
    if (state == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@composed this
    this
        .onGloballyPositioned { coords ->
            state.sourcePosInRoot = coords.positionInRoot()
        }
        .drawWithContent {
            val cNode = state.contentNode as? RenderNode
            val bNode = state.blurredNode as? RenderNode
            if (cNode == null || bNode == null) {
                drawContent()
                return@drawWithContent
            }
            val w = size.width.roundToInt().coerceAtLeast(1)
            val h = size.height.roundToInt().coerceAtLeast(1)
            cNode.setPosition(0, 0, w, h)
            val recCanvas = cNode.beginRecording(w, h)
            val composeRecCanvas = androidx.compose.ui.graphics.Canvas(recCanvas)
            val prevCanvas = drawContext.canvas
            drawContext.canvas = composeRecCanvas
            try {
                drawContent()
            } finally {
                drawContext.canvas = prevCanvas
                cNode.endRecording()
            }
            bNode.setPosition(0, 0, w, h)
            val bCanvas = bNode.beginRecording(w, h)
            try {
                bCanvas.drawRenderNode(cNode)
            } finally {
                bNode.endRecording()
            }
            drawContext.canvas.nativeCanvas.drawRenderNode(cNode)
        }
}

actual fun Modifier.liveDockBackdropBlur(shape: Shape): Modifier = composed {
    val liveState = LocalLiveBackdropBlur.current
    val base = this.cardBackdropBlur(shape)
    if (liveState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        var posInRoot by remember { mutableStateOf(Offset.Zero) }
        return@composed base
            .onGloballyPositioned { coords ->
                posInRoot = coords.positionInRoot()
            }
            .clip(shape)
            .drawBehind {
                val bNode = liveState.blurredNode as? RenderNode ?: return@drawBehind
                val nc = drawContext.canvas.nativeCanvas
                if (nc.isHardwareAccelerated) {
                    nc.save()
                    nc.translate(
                        liveState.sourcePosInRoot.x - posInRoot.x,
                        liveState.sourcePosInRoot.y - posInRoot.y
                    )
                    nc.drawRenderNode(bNode)
                    nc.restore()
                }
            }
    }
    base
}

actual fun supportsNativePrivacyBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
