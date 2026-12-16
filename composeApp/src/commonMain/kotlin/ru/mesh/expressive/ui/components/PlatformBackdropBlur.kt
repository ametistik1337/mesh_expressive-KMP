package ru.mesh.expressive.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

expect class LiveBackdropBlurState

val LocalLiveBackdropBlur = compositionLocalOf<LiveBackdropBlurState?> { null }

@Composable
expect fun rememberLiveBackdropBlurState(blurRadiusDp: Float): LiveBackdropBlurState?

expect fun Modifier.liveBackdropSource(state: LiveBackdropBlurState?): Modifier

expect fun Modifier.liveDockBackdropBlur(shape: Shape): Modifier

expect fun supportsNativePrivacyBlur(): Boolean
