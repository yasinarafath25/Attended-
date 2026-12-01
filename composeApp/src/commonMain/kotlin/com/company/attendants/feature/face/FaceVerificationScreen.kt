package com.company.attendants.feature.face

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.i18n.tr

/** Full-screen live face camera: check-in selfie, or (with [enrollName]) HR taking an employee's face photo. */
@Composable
fun FaceVerificationScreen(
    isFieldVisit: Boolean,
    isCheckOut: Boolean = false,
    /** null = not a break; true = going on a break; false = coming back. */
    breakStart: Boolean? = null,
    onCaptured: (ByteArray) -> Unit,
    onFailed: (String) -> Unit,
    onCancel: () -> Unit,
    enrollName: String? = null
) {
    var step by remember { mutableStateOf(LivenessStep.FIND_FACE) }
    val positioned = step == LivenessStep.BLINK || step == LivenessStep.DONE

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        FaceCaptureCamera(
            modifier = Modifier.fillMaxSize(),
            onStep = { step = it },
            onCaptured = onCaptured,
            onError = onFailed
        )

        // Dim everything except an oval where the face should be.
        val ovalColor = if (positioned) BrandColors.SuccessGreen else Color.White
        Canvas(
            modifier = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            val ovalW = size.width * 0.68f
            val ovalH = ovalW * 1.3f
            val topLeft = Offset((size.width - ovalW) / 2, size.height * 0.40f - ovalH / 2)
            drawRect(Color.Black.copy(alpha = 0.55f))
            drawOval(Color.Transparent, topLeft, Size(ovalW, ovalH), blendMode = BlendMode.Clear)
            drawOval(ovalColor, topLeft, Size(ovalW, ovalH), style = Stroke(width = 4.dp.toPx()))
        }

        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, contentDescription = tr("বাতিল", "Cancel", "إلغاء"), tint = Color.White) }
                Text(
                    when {
                        enrollName != null -> tr("মুখের ছবি: ", "Face photo: ", "صورة الوجه: ") + enrollName
                        isCheckOut -> tr("ছুটি (চলে যাওয়া) — মুখ যাচাই", "Check-out — face check", "الانصراف — التحقق من الوجه")
                        breakStart == true -> tr("বিরতিতে যাচ্ছেন — মুখ যাচাই", "Starting break — face check", "بدء الاستراحة — التحقق من الوجه")
                        breakStart == false -> tr("বিরতি শেষে ফিরছেন — মুখ যাচাই", "Back from break — face check", "العودة من الاستراحة — التحقق من الوجه")
                        isFieldVisit -> tr("ফিল্ড হাজিরা — মুখ যাচাই", "Field check-in — face check", "حضور ميداني — التحقق من الوجه")
                        else -> tr("হাজিরা — মুখ যাচাই", "Check-in — face check", "الحضور — التحقق من الوجه")
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.weight(1f))
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    instruction(step),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    StepDot(tr("মুখ ফ্রেমে", "Face in frame", "الوجه في الإطار"), done = positioned)
                    StepDot(tr("চোখের পলক", "Blink", "رمش العين"), done = step == LivenessStep.DONE)
                }
                Text(
                    if (enrollName != null) tr(
                        "ফোনটি কর্মীর মুখের দিকে ধরুন। ভালো আলো, চশমা/মাস্ক ছাড়া — প্রতিদিনের হাজিরা এই ছবির সাথে মেলানো হবে।",
                        "Point the phone at the employee's face. Good light, no mask — daily check-ins are matched with this photo.",
                        "وجّه الهاتف إلى وجه الموظف. إضاءة جيدة وبدون كمامة — سيُطابق الحضور اليومي مع هذه الصورة."
                    ) else tr(
                        "ভালো আলোতে থাকুন। আপনার মুখ এইচআরের দেওয়া ছবির সাথে মেলানো হবে।",
                        "Use good light. Your face is matched with the photo HR registered.",
                        "استخدم إضاءة جيدة. سيُطابق وجهك مع الصورة المسجلة."
                    ),
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun instruction(step: LivenessStep): String = when (step) {
    LivenessStep.FIND_FACE -> tr("মুখটি ডিম্বাকৃতির ভিতরে আনুন", "Put your face inside the oval", "ضع وجهك داخل الإطار")
    LivenessStep.ONE_FACE_ONLY -> tr("ফ্রেমে শুধু একজন থাকুন", "Only one person in the frame", "شخص واحد فقط في الإطار")
    LivenessStep.MOVE_CLOSER -> tr("ফোনটি একটু কাছে আনুন", "Bring the phone a little closer", "قرّب الهاتف قليلاً")
    LivenessStep.LOOK_STRAIGHT -> tr("সোজা ক্যামেরার দিকে তাকান", "Look straight at the camera", "انظر مباشرة إلى الكاميرا")
    LivenessStep.BLINK -> tr("এখন একবার চোখের পলক ফেলুন 👁", "Now blink once 👁", "الآن ارمش مرة واحدة 👁")
    LivenessStep.DONE -> tr("ধন্যবাদ! যাচাই হচ্ছে…", "Thanks! Verifying…", "شكرًا! جارٍ التحقق…")
}

@Composable
private fun StepDot(label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.size(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}
