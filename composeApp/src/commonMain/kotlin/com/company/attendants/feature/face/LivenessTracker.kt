package com.company.attendants.feature.face

/** What the camera's face detector saw in one frame (all values from the upright image). */
data class FaceObservation(
    val faceCount: Int,
    /** Face width / image width (0..1). */
    val faceWidthRatio: Float = 0f,
    /** Left-right head turn in degrees (0 = looking straight). */
    val yawDegrees: Float = 0f,
    /** Eye-open probabilities 0..1, or null when the detector can't tell. */
    val leftEyeOpen: Float? = null,
    val rightEyeOpen: Float? = null
)

/** The instruction currently shown to the employee. */
enum class LivenessStep {
    FIND_FACE,
    ONE_FACE_ONLY,
    MOVE_CLOSER,
    LOOK_STRAIGHT,
    BLINK,
    DONE
}

/**
 * Liveness check: the face must be framed correctly, then the person must blink
 * (eyes open -> closed -> open). A printed photo or a still image on a screen cannot blink.
 * Pure logic, so it is unit-tested; the camera code only feeds it [FaceObservation]s.
 */
class LivenessTracker(
    private val minFaceWidthRatio: Float = 0.28f,
    private val maxYawDegrees: Float = 18f,
    private val openThreshold: Float = 0.6f,
    private val closedThreshold: Float = 0.25f
) {
    private enum class BlinkPhase { WAIT_OPEN, WAIT_CLOSED, WAIT_REOPEN }

    private var phase = BlinkPhase.WAIT_OPEN

    var step: LivenessStep = LivenessStep.FIND_FACE
        private set

    val passed: Boolean get() = step == LivenessStep.DONE

    fun update(o: FaceObservation): LivenessStep {
        if (passed) return step
        step = when {
            o.faceCount == 0 -> LivenessStep.FIND_FACE
            o.faceCount > 1 -> LivenessStep.ONE_FACE_ONLY
            o.faceWidthRatio < minFaceWidthRatio -> LivenessStep.MOVE_CLOSER
            kotlin.math.abs(o.yawDegrees) > maxYawDegrees -> LivenessStep.LOOK_STRAIGHT
            else -> blink(o)
        }
        return step
    }

    private fun blink(o: FaceObservation): LivenessStep {
        val left = o.leftEyeOpen ?: return LivenessStep.BLINK
        val right = o.rightEyeOpen ?: return LivenessStep.BLINK
        val open = left >= openThreshold && right >= openThreshold
        val closed = left <= closedThreshold && right <= closedThreshold
        phase = when (phase) {
            BlinkPhase.WAIT_OPEN -> if (open) BlinkPhase.WAIT_CLOSED else phase
            BlinkPhase.WAIT_CLOSED -> if (closed) BlinkPhase.WAIT_REOPEN else phase
            BlinkPhase.WAIT_REOPEN -> if (open) return LivenessStep.DONE else phase
        }
        return LivenessStep.BLINK
    }

    fun reset() {
        phase = BlinkPhase.WAIT_OPEN
        step = LivenessStep.FIND_FACE
    }
}
