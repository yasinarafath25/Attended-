package com.company.attendants.server

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.FaceDetectorYN
import org.opencv.objdetect.FaceRecognizerSF
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/** Result of looking for a face in one photo. */
data class FaceCheck(
    val ok: Boolean,
    val faceCount: Int,
    /** English system message (the app translates it). */
    val message: String
)

enum class FaceOutcome { MATCH, MISMATCH, NO_FACE, MANY_FACES, NO_REFERENCE, UNAVAILABLE }

data class FaceMatchResult(val outcome: FaceOutcome, val score: Double, val message: String) {
    val isMatch get() = outcome == FaceOutcome.MATCH
}

/**
 * Compares a live check-in photo with the reference photo HR registered for the employee.
 * Runs inside this server (no extra service).
 */
interface FaceMatcher {
    val enabled: Boolean

    /** Is this a usable reference photo (exactly one clear face)? */
    fun check(photo: ByteArray): FaceCheck

    /** [referenceKey] identifies the reference photo, so its features are computed only once. */
    fun match(referenceKey: String, reference: ByteArray, live: ByteArray): FaceMatchResult

    companion object {
        const val MSG_NO_FACE = "No face found in the photo. Use a clear, front-facing photo."
        const val MSG_MANY_FACES = "More than one face in the photo. Only the employee should be in it."
        const val MSG_REF_OK = "Face photo is clear."
        const val MSG_MATCH = "Face matched."
        const val MSG_MISMATCH = "Face does not match the registered photo. Attendance not recorded."
        const val MSG_NO_REFERENCE = "No face photo registered yet. Ask HR to add your photo."
        const val MSG_UNAVAILABLE = "Face matching is not available on the server."
        const val MSG_BAD_IMAGE = "The photo could not be read."
    }
}

/** Used when the model files are missing: face matching is off (photos are still kept for review). */
object DisabledFaceMatcher : FaceMatcher {
    override val enabled = false
    override fun check(photo: ByteArray) = FaceCheck(true, 1, FaceMatcher.MSG_UNAVAILABLE)
    override fun match(referenceKey: String, reference: ByteArray, live: ByteArray) =
        FaceMatchResult(FaceOutcome.UNAVAILABLE, 0.0, FaceMatcher.MSG_UNAVAILABLE)
}

/**
 * OpenCV face pipeline: YuNet finds the face + 5 landmarks, SFace turns the aligned face
 * into a 128-number "face print"; two prints are compared with cosine similarity.
 * OpenCV's published threshold for SFace cosine is 0.363 (same person if score >= threshold).
 */
class OpenCvFaceMatcher(
    modelsDir: File,
    private val threshold: Double = DEFAULT_THRESHOLD
) : FaceMatcher {
    override val enabled = true

    private val detector: FaceDetectorYN
    private val recognizer: FaceRecognizerSF
    private val referenceFeatures = ConcurrentHashMap<String, Mat>()
    private val lock = Any()

    init {
        loadNativeLibrary()
        val det = File(modelsDir, DETECTOR_FILE)
        val rec = File(modelsDir, RECOGNIZER_FILE)
        require(det.isFile && rec.isFile) { "Face model files not found in ${modelsDir.absolutePath}" }
        detector = FaceDetectorYN.create(det.absolutePath, "", Size(320.0, 320.0), 0.7f, 0.3f, 20)
        recognizer = FaceRecognizerSF.create(rec.absolutePath, "")
    }

    override fun check(photo: ByteArray): FaceCheck = synchronized(lock) {
        val img = decode(photo) ?: return FaceCheck(false, 0, FaceMatcher.MSG_BAD_IMAGE)
        try {
            val faces = detect(img)
            try {
                val count = prominentFaceCount(faces)
                when (count) {
                    0 -> FaceCheck(false, 0, FaceMatcher.MSG_NO_FACE)
                    1 -> FaceCheck(true, 1, FaceMatcher.MSG_REF_OK)
                    else -> FaceCheck(false, count, FaceMatcher.MSG_MANY_FACES)
                }
            } finally { faces.release() }
        } finally { img.release() }
    }

    override fun match(referenceKey: String, reference: ByteArray, live: ByteArray): FaceMatchResult = synchronized(lock) {
        val refFeature = referenceFeatures[referenceKey] ?: run {
            val img = decode(reference) ?: return FaceMatchResult(FaceOutcome.NO_REFERENCE, 0.0, FaceMatcher.MSG_NO_REFERENCE)
            val f = try { featureOf(img) } finally { img.release() }
                ?: return FaceMatchResult(FaceOutcome.NO_REFERENCE, 0.0, FaceMatcher.MSG_NO_REFERENCE)
            if (referenceFeatures.size > MAX_CACHED) referenceFeatures.clear()
            referenceFeatures[referenceKey] = f
            f
        }
        val liveImg = decode(live) ?: return FaceMatchResult(FaceOutcome.NO_FACE, 0.0, FaceMatcher.MSG_BAD_IMAGE)
        try {
            val faces = detect(liveImg)
            try {
                val count = prominentFaceCount(faces)
                if (count == 0) return FaceMatchResult(FaceOutcome.NO_FACE, 0.0, FaceMatcher.MSG_NO_FACE)
                if (count > 1) return FaceMatchResult(FaceOutcome.MANY_FACES, 0.0, FaceMatcher.MSG_MANY_FACES)
                // The phone camera mirrors selfies; a gallery photo is not mirrored. Try both, keep the best.
                val flipped = Mat()
                Core.flip(liveImg, flipped, 1)
                val score = try {
                    max(
                        scoreAgainst(refFeature, liveImg, faces.row(largestFaceRow(faces))),
                        featureOf(flipped)?.let { f -> try { recognizer.match(refFeature, f, FaceRecognizerSF.FR_COSINE) } finally { f.release() } } ?: -1.0
                    )
                } finally { flipped.release() }
                val rounded = Math.round(score * 1000) / 1000.0
                return if (score >= threshold) FaceMatchResult(FaceOutcome.MATCH, rounded, FaceMatcher.MSG_MATCH)
                else FaceMatchResult(FaceOutcome.MISMATCH, rounded, FaceMatcher.MSG_MISMATCH)
            } finally { faces.release() }
        } finally { liveImg.release() }
    }

    private fun scoreAgainst(refFeature: Mat, img: Mat, faceRow: Mat): Double {
        val f = featureFromBox(img, faceRow)
        return try { recognizer.match(refFeature, f, FaceRecognizerSF.FR_COSINE) } finally { f.release() }
    }

    /** Feature of the largest face in the image, or null if no face. */
    private fun featureOf(img: Mat): Mat? {
        val faces = detect(img)
        try {
            if (faces.rows() == 0) return null
            return featureFromBox(img, faces.row(largestFaceRow(faces)))
        } finally { faces.release() }
    }

    private fun featureFromBox(img: Mat, faceRow: Mat): Mat {
        val aligned = Mat()
        val feature = Mat()
        recognizer.alignCrop(img, faceRow, aligned)
        recognizer.feature(aligned, feature)
        aligned.release()
        return feature.clone().also { feature.release() }
    }

    private fun detect(img: Mat): Mat {
        detector.inputSize = Size(img.cols().toDouble(), img.rows().toDouble())
        val faces = Mat()
        detector.detect(img, faces)
        return faces
    }

    private fun largestFaceRow(faces: Mat): Int {
        var best = 0
        var bestArea = -1.0
        for (i in 0 until faces.rows()) {
            val area = faces.get(i, 2)[0] * faces.get(i, 3)[0]
            if (area > bestArea) { bestArea = area; best = i }
        }
        return best
    }

    /** Faces at least 30% the size of the largest one (tiny faces far in the background are ignored). */
    private fun prominentFaceCount(faces: Mat): Int {
        if (faces.rows() == 0) return 0
        val areas = (0 until faces.rows()).map { faces.get(it, 2)[0] * faces.get(it, 3)[0] }
        val largest = areas.max()
        return areas.count { it >= largest * 0.3 }
    }

    /**
     * Decodes a JPEG, adds a border (a tightly cropped face is found more reliably with some
     * space around it) and scales it to a size the detector handles well.
     */
    private fun decode(bytes: ByteArray): Mat? {
        val raw = Imgcodecs.imdecode(MatOfByte(*bytes), Imgcodecs.IMREAD_COLOR)
        if (raw.empty()) { raw.release(); return null }
        val longest = max(raw.cols(), raw.rows()).toDouble()
        val scale = when {
            longest > 800 -> 800 / longest
            longest < 300 -> 300 / longest
            else -> 1.0
        }
        val sized = if (scale != 1.0) Mat().also { Imgproc.resize(raw, it, Size(), scale, scale, Imgproc.INTER_LINEAR); raw.release() } else raw
        val pad = (max(sized.cols(), sized.rows()) * 0.15).toInt()
        val padded = Mat(sized.rows() + 2 * pad, sized.cols() + 2 * pad, CvType.CV_8UC3)
        Core.copyMakeBorder(sized, padded, pad, pad, pad, pad, Core.BORDER_CONSTANT, Scalar(0.0, 0.0, 0.0))
        sized.release()
        return padded
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.363
        const val DETECTOR_FILE = "face_detection_yunet_2023mar.onnx"
        const val RECOGNIZER_FILE = "face_recognition_sface_2021dec.onnx"
        private const val MAX_CACHED = 5_000

        @Volatile private var nativeLoaded = false

        @Synchronized
        fun loadNativeLibrary() {
            if (nativeLoaded) return
            nu.pattern.OpenCV.loadLocally()
            nativeLoaded = true
        }

        /**
         * Finds the model folder: FACE_MODELS_DIR, or "models" next to the app / working dir.
         * Returns [DisabledFaceMatcher] (with a warning) if models or native libraries are missing.
         */
        fun fromEnvironment(): FaceMatcher {
            if (System.getenv("FACE_MATCHING").equals("off", ignoreCase = true)) return DisabledFaceMatcher
            val candidates = listOfNotNull(
                System.getenv("FACE_MODELS_DIR")?.let(::File),
                System.getenv("APP_HOME")?.let { File(it, "models") },
                File("models"),
                File("server/models")
            )
            val dir = candidates.firstOrNull { File(it, RECOGNIZER_FILE).isFile && File(it, DETECTOR_FILE).isFile }
            if (dir == null) {
                System.err.println("WARNING: face model files not found (looked in ${candidates.joinToString { it.path }}). Face matching is OFF.")
                return DisabledFaceMatcher
            }
            val threshold = System.getenv("FACE_MATCH_THRESHOLD")?.toDoubleOrNull()?.coerceIn(0.2, 0.9) ?: DEFAULT_THRESHOLD
            return runCatching { OpenCvFaceMatcher(dir, threshold) }
                .onSuccess { println("Face matching ON (models: ${dir.absolutePath}, threshold $threshold).") }
                .getOrElse { e ->
                    System.err.println("WARNING: face matching could not start (${e.message}). Face matching is OFF.")
                    DisabledFaceMatcher
                }
        }
    }
}
