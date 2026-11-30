package com.company.attendants.feature.face

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LivenessTrackerTest {
    private fun face(open: Float, ratio: Float = 0.4f, yaw: Float = 0f) =
        FaceObservation(faceCount = 1, faceWidthRatio = ratio, yawDegrees = yaw, leftEyeOpen = open, rightEyeOpen = open)

    @Test
    fun guidesPositioningBeforeBlink() {
        val t = LivenessTracker()
        assertEquals(LivenessStep.FIND_FACE, t.update(FaceObservation(0)))
        assertEquals(LivenessStep.ONE_FACE_ONLY, t.update(FaceObservation(2)))
        assertEquals(LivenessStep.MOVE_CLOSER, t.update(face(0.9f, ratio = 0.1f)))
        assertEquals(LivenessStep.LOOK_STRAIGHT, t.update(face(0.9f, yaw = 35f)))
        assertEquals(LivenessStep.BLINK, t.update(face(0.9f)))
    }

    @Test
    fun blinkOpenClosedOpenPasses() {
        val t = LivenessTracker()
        t.update(face(0.9f))
        t.update(face(0.1f))
        assertFalse(t.passed)
        assertEquals(LivenessStep.DONE, t.update(face(0.95f)))
        assertTrue(t.passed)
        assertEquals(LivenessStep.DONE, t.update(FaceObservation(0))) // stays done
    }

    @Test
    fun aStillPhotoNeverPasses() {
        val t = LivenessTracker()
        repeat(200) { t.update(face(0.92f)) } // eyes always open, like a printed photo
        assertFalse(t.passed)
        val closedOnly = LivenessTracker()
        repeat(200) { closedOnly.update(face(0.05f)) } // never opened first
        assertFalse(closedOnly.passed)
    }

    @Test
    fun unknownEyesKeepAskingToBlink() {
        val t = LivenessTracker()
        assertEquals(LivenessStep.BLINK, t.update(FaceObservation(1, 0.4f, 0f, null, null)))
        assertFalse(t.passed)
    }
}
