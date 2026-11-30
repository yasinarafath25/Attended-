package com.company.attendants.feature.face

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

/** iPhone uses Face ID through the system prompt instead (see PlatformBridge.ios.kt). */
@Composable
actual fun FaceCaptureCamera(
    modifier: Modifier,
    onStep: (LivenessStep) -> Unit,
    onCaptured: (ByteArray) -> Unit,
    onError: (String) -> Unit
) {
    LaunchedEffect(Unit) { onError("Camera face check is not available on this device. Use Face ID.") }
}
