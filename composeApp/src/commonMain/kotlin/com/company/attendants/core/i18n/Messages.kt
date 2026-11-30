package com.company.attendants.core.i18n

import com.company.attendants.domain.model.AppLanguage

/**
 * Turns the system's result messages (English, from the shared rules/server) into plain-language
 * text in the user's language. Unknown messages are shown as they are.
 */
object Messages {
    private data class Rule(val match: Regex, val bn: (MatchResult) -> String, val ar: (MatchResult) -> String)

    private val rules = listOf(
        Rule(Regex("^Checked in at (.+?)( \\(Saved offline\\))?$"),
            { "হাজিরা সম্পন্ন ✓ সময়: ${it.groupValues[1]}" + if (it.groupValues[2].isNotEmpty()) " (ইন্টারনেট এলে পাঠানো হবে)" else "" },
            { "تم تسجيل الحضور ✓ ${it.groupValues[1]}" }),
        Rule(Regex("^Checked out at (.+?) • Worked (.+)$"),
            { "ছুটি নেওয়া হলো ✓ ${it.groupValues[1]} • আজ কাজ করেছেন ${it.groupValues[2]}" },
            { "تم تسجيل الانصراف ✓ ${it.groupValues[1]} • ساعات العمل ${it.groupValues[2]}" }),
        Rule(Regex("^Outside branch geofence \\((.+?)m > (\\d+)m\\)\\.$"),
            { "আপনি অফিসের এলাকার বাইরে আছেন (দূরত্ব ${it.groupValues[1]} মিটার, অনুমতি ${it.groupValues[2]} মিটার)। অফিসে এসে আবার চেষ্টা করুন।" },
            { "أنت خارج نطاق الفرع (${it.groupValues[1]} م). اقترب من المكتب وحاول مجددًا." }),
        Rule(Regex("^Fake / Mock GPS detected.*"),
            { "নকল লোকেশন (Fake GPS) ধরা পড়েছে — হাজিরা বাতিল, অ্যাডমিনকে জানানো হয়েছে।" },
            { "تم اكتشاف موقع مزيف — تم رفض التسجيل وإبلاغ المسؤول." }),
        Rule(Regex("^No face photo registered yet.*"),
            { "এইচআর এখনো আপনার মুখের ছবি যোগ করেননি — তাই হাজিরা নেওয়া যাচ্ছে না। এইচআরকে জানান।" },
            { "لم تُسجَّل صورة وجهك بعد — اطلب من الموارد البشرية إضافتها." }),
        Rule(Regex("^Face does not match.*"),
            { "মুখ মেলেনি ✗ — হাজিরা নেওয়া হয়নি। নিজে ক্যামেরার সামনে এসে ভালো আলোতে আবার চেষ্টা করুন।" },
            { "الوجه غير مطابق ✗ — لم يُسجَّل الحضور. حاول مجددًا بإضاءة جيدة." }),
        Rule(Regex("^No face found in the photo.*"),
            { "ছবিতে কোনো মুখ পাওয়া যায়নি। সামনাসামনি, পরিষ্কার একটি ছবি দিন।" },
            { "لم يُعثر على وجه في الصورة. استخدم صورة أمامية واضحة." }),
        Rule(Regex("^More than one face in the photo.*"),
            { "ছবিতে একাধিক মুখ আছে। শুধু কর্মী নিজে থাকবেন।" },
            { "يوجد أكثر من وجه في الصورة. يجب أن يظهر الموظف فقط." }),
        Rule(Regex("^A live face photo is required.*"),
            { "হাজিরার জন্য ক্যামেরায় মুখ দেখানো দরকার।" },
            { "يلزم التقاط صورة حية للوجه لتسجيل الحضور." }),
        Rule(Regex("^The photo did not reach the server.*"),
            { "ছবি সার্ভারে পৌঁছায়নি। ইন্টারনেট দেখে আবার চেষ্টা করুন।" },
            { "لم تصل الصورة إلى الخادم. حاول مجددًا." }),
        Rule(Regex("^The photo could not be read.*"),
            { "ছবিটি পড়া যায়নি। অন্য ছবি দিন।" },
            { "تعذرت قراءة الصورة." }),
        Rule(Regex("^Face photo saved\\.$"),
            { "মুখের ছবি সংরক্ষিত হয়েছে ✓ এখন থেকে হাজিরা এই ছবির সাথে মেলানো হবে।" },
            { "تم حفظ صورة الوجه ✓" }),
        Rule(Regex("^Face photo removed.*"),
            { "মুখের ছবি মুছে ফেলা হয়েছে। নতুন ছবি যোগ করুন।" },
            { "تم حذف صورة الوجه. أضف صورة جديدة." }),
        Rule(Regex("^Face matched\\.$"), { "মুখ মিলেছে ✓" }, { "تم التطابق ✓" }),
        Rule(Regex("^Face verification is required.*"),
            { "হাজিরার জন্য মুখ যাচাই (ফেস ভেরিফিকেশন) দরকার।" },
            { "التحقق من الوجه مطلوب لتسجيل الحضور." }),
        Rule(Regex("^(Front camera not available|Camera unavailable).*"),
            { "ফোনের সামনের ক্যামেরা চালু করা যায়নি। অন্য অ্যাপে ক্যামেরা খোলা থাকলে বন্ধ করে আবার চেষ্টা করুন; না হলে এইচআরকে জানান।" },
            { "تعذر تشغيل الكاميرا الأمامية. أغلق التطبيقات الأخرى وحاول مجددًا، أو أبلغ الموارد البشرية." }),
        Rule(Regex("^Camera permission is needed.*"),
            { "মুখ যাচাইয়ের জন্য ক্যামেরার অনুমতি দরকার। ফোনের Settings → Apps → Attendants → Permissions থেকে Camera চালু করুন।" },
            { "يلزم إذن الكاميرا للتحقق من الوجه. فعّله من الإعدادات." }),
        Rule(Regex("^Already checked in today\\.$"), { "আজ আপনি আগেই হাজিরা দিয়েছেন।" }, { "لقد سجلت حضورك اليوم بالفعل." }),
        Rule(Regex("^Already checked out today\\.$"), { "আজ আপনি আগেই ছুটি নিয়েছেন।" }, { "لقد سجلت انصرافك اليوم بالفعل." }),
        Rule(Regex("^(Please check in first\\.|No active check-in found for today\\.)$"), { "আগে হাজিরা দিন।" }, { "سجّل حضورك أولاً." }),
        Rule(Regex("^Break started at (.+)$"), { "বিরতি শুরু ${it.groupValues[1]}" }, { "بدأت الاستراحة ${it.groupValues[1]}" }),
        Rule(Regex("^Break ended \\((\\d+) min\\)$"), { "বিরতি শেষ (${it.groupValues[1]} মিনিট)" }, { "انتهت الاستراحة (${it.groupValues[1]} د)" }),
        Rule(Regex("^Request submitted.*"), { "আবেদন জমা হয়েছে ✓ ম্যানেজার/এইচআর দেখবেন।" }, { "تم إرسال الطلب ✓" }),
        Rule(Regex("^Request approved.*"), { "আবেদন অনুমোদন করা হয়েছে ✓" }, { "تمت الموافقة على الطلب ✓" }),
        Rule(Regex("^Request rejected.*"), { "আবেদন বাতিল করা হয়েছে।" }, { "تم رفض الطلب." }),
        Rule(Regex("^Biometric verification failed: (.*)$"), { "যাচাই হয়নি: ${it.groupValues[1]}" }, { "فشل التحقق: ${it.groupValues[1]}" }),
        Rule(Regex("^Signed in as (.+?) \\(.+\\)$"), { "স্বাগতম, ${it.groupValues[1]}" }, { "مرحبًا، ${it.groupValues[1]}" }),
        Rule(Regex("^Invalid credentials or PIN.*"), { "কোড বা PIN ভুল। আবার চেষ্টা করুন।" }, { "الرمز أو رقم PIN غير صحيح." }),
        Rule(Regex("^Too many wrong attempts\\. Try again in (\\d+) minute.*"),
            { "অনেকবার ভুল PIN দেওয়া হয়েছে। ${it.groupValues[1]} মিনিট পর আবার চেষ্টা করুন।" },
            { "محاولات خاطئة كثيرة. حاول بعد ${it.groupValues[1]} دقيقة." }),
        Rule(Regex("^Proxy Blocked.*"),
            { "এই অ্যাকাউন্ট অন্য একটি ফোনে চালু আছে। নতুন ফোনে চালাতে এইচআরকে ডিভাইস রিসেট করতে বলুন।" },
            { "هذا الحساب مرتبط بجهاز آخر. اطلب من الموارد البشرية إعادة التعيين." }),
        Rule(Regex("^Session expired.*"), { "সেশন শেষ হয়েছে, আবার লগইন করুন।" }, { "انتهت الجلسة، سجّل الدخول مجددًا." }),
        Rule(Regex("^Offline — .*"), { "ইন্টারনেট নেই — তথ্য ফোনে জমা আছে, নেট এলে নিজে থেকেই পাঠানো হবে।" }, { "لا يوجد اتصال — سيتم الإرسال تلقائيًا لاحقًا." }),
        Rule(Regex("^Synced (\\d+) change.*"), { "সার্ভারে পাঠানো হয়েছে ✓" }, { "تمت المزامنة ✓" }),
        Rule(Regex("^Up to date\\.$"), { "সব তথ্য হালনাগাদ ✓" }, { "كل البيانات محدثة ✓" }),
        Rule(Regex("^Marked as verified\\.$"), { "ঠিক আছে বলে চিহ্নিত ✓" }, { "تم التأكيد ✓" }),
        Rule(Regex("^Marked as suspicious.*"), { "সন্দেহজনক হিসেবে চিহ্নিত ও লগে রাখা হয়েছে।" }, { "تم وضع علامة مشبوه." }),
    )

    fun localize(message: String, language: AppLanguage): String {
        if (language == AppLanguage.ENGLISH) return message
        for (rule in rules) {
            val m = rule.match.find(message) ?: continue
            return if (language == AppLanguage.BANGLA) rule.bn(m) else rule.ar(m)
        }
        return message
    }
}
