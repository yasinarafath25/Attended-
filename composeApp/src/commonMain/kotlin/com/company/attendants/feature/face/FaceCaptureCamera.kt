package com.company.attendants.feature.face

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Live front-camera view that runs face detection + [LivenessTracker].
 * [onStep] reports the current instruction; [onCaptured] delivers a cropped JPEG of the face
 * once the liveness check passed; [onError] reports camera/permission problems.
 * Android: CameraX + ML Kit. iOS: not available (device Face ID is used instead).
 */
@Composable
expect fun FaceCaptureCamera(
    modifier: Modifier,
    onStep: (LivenessStep) -> Unit,
    onCaptured: (ByteArray) -> Unit,
    onError: (String) -> Unit
)
