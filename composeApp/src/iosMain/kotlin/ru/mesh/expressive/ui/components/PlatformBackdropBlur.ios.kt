package ru.mesh.expressive.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

actual class LiveBackdropBlurState

@Composable
actual fun rememberLiveBackdropBlurState(blurRadiusDp: Float): LiveBackdropBlurState? = null

actual fun Modifier.liveBackdropSource(state: LiveBackdropBlurState?): Modifier = this

actual fun Modifier.liveDockBackdropBlur(shape: Shape): Modifier = this.cardBackdropBlur(shape)

actual fun supportsNativePrivacyBlur(): Boolean = true
