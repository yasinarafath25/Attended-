package com.company.attendants.server

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfInt
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Uses the real OpenCV models from server/models and sample photos from OpenCV's own repository. */
class FaceMatcherTest {
    private val matcher = OpenCvFaceMatcher(File("models"))

    private fun resource(name: String) = File("src/test/resources/faces/$name").readBytes()

    private fun jpeg(m: Mat, quality: Int = 80): ByteArray {
        val out = MatOfByte()
        Imgcodecs.imencode(".jpg", m, out, MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, quality))
        return out.toArray()
    }

    private fun decode(bytes: ByteArray) = Imgcodecs.imdecode(MatOfByte(*bytes), Imgcodecs.IMREAD_COLOR)

    /** A different "shot" of the same face: mirrored (like a selfie), smaller, darker, lower quality. */
    private fun liveShotOf(bytes: ByteArray): ByteArray {
        val src = decode(bytes)
        val flipped = Mat().also { Core.flip(src, it, 1) }
        val small = Mat().also { Imgproc.resize(flipped, it, Size(), 0.6, 0.6, Imgproc.INTER_AREA) }
        val darker = Mat().also { small.convertTo(it, -1, 0.85, -12.0) }
        return jpeg(darker, quality = 60)
    }

    @Test
    fun referencePhotoWithOneFaceIsAccepted() {
        val result = matcher.check(resource("lena.jpg"))
        assertTrue(result.ok, result.message)
        assertEquals(1, result.faceCount)
    }

    @Test
    fun photoWithoutFaceIsRejected() {
        val blank = Mat(400, 400, CvType.CV_8UC3, Scalar(200.0, 180.0, 160.0))
        val result = matcher.check(jpeg(blank))
        assertFalse(result.ok)
        assertEquals(FaceMatcher.MSG_NO_FACE, result.message)
        assertEquals(FaceOutcome.NO_FACE, matcher.match("PH-lena", resource("lena.jpg"), jpeg(blank)).outcome)
    }

    @Test
    fun samePersonMatches() {
        val ref = resource("lena.jpg")
        val result = matcher.match("PH-lena", ref, liveShotOf(ref))
        assertEquals(FaceOutcome.MATCH, result.outcome, "score ${result.score}")
        assertTrue(result.score > 0.6, "score ${result.score}")

        val messi = resource("messi5.jpg")
        assertEquals(FaceOutcome.MATCH, matcher.match("PH-messi", messi, liveShotOf(messi)).outcome)
    }

    @Test
    fun differentPersonDoesNotMatch() {
        val result = matcher.match("PH-lena", resource("lena.jpg"), liveShotOf(resource("messi5.jpg")))
        assertEquals(FaceOutcome.MISMATCH, result.outcome, "score ${result.score}")
        assertTrue(result.score < OpenCvFaceMatcher.DEFAULT_THRESHOLD)

        val reverse = matcher.match("PH-messi", resource("messi5.jpg"), liveShotOf(resource("lena.jpg")))
        assertEquals(FaceOutcome.MISMATCH, reverse.outcome, "score ${reverse.score}")
    }
}
