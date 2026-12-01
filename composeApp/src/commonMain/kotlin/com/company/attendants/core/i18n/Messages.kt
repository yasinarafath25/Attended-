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
            { "হাজিরা ও ছুটির জন্য ক্যামেরায় মুখ দেখানো দরকার।" },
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
        Rule(Regex("^Face verification is required for breaks.*"),
            { "বিরতিতে যাওয়া ও ফেরার সময়ও মুখ যাচাই দরকার।" },
            { "التحقق من الوجه مطلوب عند بدء الاستراحة والعودة منها." }),
        Rule(Regex("^Face verification is required for check-out.*"),
            { "চলে যাওয়ার (ছুটি) জন্যও মুখ যাচাই দরকার।" },
            { "التحقق من الوجه مطلوب لتسجيل الانصراف." }),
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

        // ---- sign-in, sync, device
        fixed("""^Enter your employee code and PIN""", "কর্মী কোড ও PIN লিখুন।", "أدخل رمز الموظف ورقم PIN."),
        fixed("""^Please sign in again""", "আবার লগইন করুন।", "سجّل الدخول مجددًا."),
        fixed("""^Account no longer exists""", "এই অ্যাকাউন্টটি আর নেই। এইচআরের সাথে যোগাযোগ করুন।", "هذا الحساب لم يعد موجودًا."),
        fixed("""^This account is deactivated""", "এই অ্যাকাউন্ট বন্ধ করা হয়েছে। এইচআরের সাথে যোগাযোগ করুন।", "تم إيقاف هذا الحساب. تواصل مع الموارد البشرية."),
        fixed("""^(Device id is required|Missing session token)""", "ফোন শনাক্ত করা যায়নি। অ্যাপ বন্ধ করে আবার খুলুন।", "تعذر التعرف على الجهاز. أعد فتح التطبيق."),
        fixed("""^Unsynced changes exist""", "কিছু তথ্য এখনো সার্ভারে যায়নি — আগে সিঙ্ক করুন, তারপর সার্ভার বদলান।", "توجد تغييرات غير مرسلة — زامن أولاً."),
        fixed("""^You have changes not yet synced""", "কিছু তথ্য এখনো সার্ভারে যায়নি। ইন্টারনেটে যুক্ত হয়ে সিঙ্ক করুন, তারপর লগআউট করুন।", "لديك تغييرات غير مرسلة. زامن قبل تسجيل الخروج."),
        fixed("""^Reset is only available in demo mode""", "রিসেট শুধু ডেমো মোডে চলে। সার্ভারের তথ্য সার্ভার থেকেই নিয়ন্ত্রিত হয়।", "إعادة الضبط متاحة في الوضع التجريبي فقط."),
        fixed("""^Too many changes in one request""", "একসাথে অনেক তথ্য — অ্যাপ নিজে ভাগ করে আবার পাঠাবে।", "تغييرات كثيرة دفعة واحدة — سيُعاد الإرسال."),
        fixed("""^Request too large""", "তথ্য খুব বড় — আবার চেষ্টা করুন।", "الطلب كبير جدًا."),
        fixed("""^Device bound""", "এই ফোনটি আপনার অ্যাকাউন্টে যুক্ত হয়েছে।", "تم ربط هذا الهاتف بحسابك."),
        fixed("""^Device verified""", "ফোন যাচাই হয়েছে ✓", "تم التحقق من الهاتف ✓"),
        fixed("""^Device binding reset""", "ফোন-লক রিসেট হয়েছে — কর্মী এখন নতুন ফোনে লগইন করতে পারবেন।", "تمت إعادة ضبط ربط الجهاز."),
        fixed("""^Could not read GPS""", "লোকেশন (GPS) পাওয়া যায়নি। লোকেশন অনুমতি দিন, খোলা জায়গায় বা জানালার কাছে গিয়ে আবার চেষ্টা করুন।", "تعذرت قراءة GPS. اسمح بالموقع وحاول قرب نافذة."),
        fixed("""^Camera unavailable""", "এই ফোনে ক্যামেরা চালু করা যায়নি।", "الكاميرا غير متاحة على هذا الجهاز."),
        fixed("""^No branch configured""", "কোনো ব্রাঞ্চ সেট করা নেই — এইচআরকে জানান।", "لا يوجد فرع مُعد."),
        fixed("""^Invalid check-in time""", "হাজিরার সময় ঠিক নেই।", "وقت الحضور غير صحيح."),
        fixed("""^Shift already checked out""", "আজকের ডিউটি আগেই শেষ হয়েছে।", "انتهت الوردية بالفعل."),

        // ---- face photos
        fixed("""^Face matching is not available""", "সার্ভারে মুখ মেলানো চালু নেই — ছবি এইচআর দেখে যাচাই করবেন।", "مطابقة الوجه غير متاحة على الخادم."),
        fixed("""^Face photo is clear""", "ছবি পরিষ্কার ✓", "الصورة واضحة ✓"),
        fixed("""^(Photo is missing|Photo not found)""", "ছবি পাওয়া যায়নি।", "الصورة غير موجودة."),
        fixed("""^Photo too large""", "ছবি খুব বড়।", "الصورة كبيرة جدًا."),
        fixed("""^(Photo must be a JPEG image|Invalid photo id)""", "ছবিটি গ্রহণ করা যায়নি — আবার তুলুন।", "تعذر قبول الصورة — أعد الالتقاط."),
        fixed("""^This check-in has no selfie""", "এই হাজিরায় কোনো সেলফি নেই।", "لا توجد صورة لهذا الحضور."),

        // ---- not found / not allowed
        fixed("""^(Employee|Record|Request|Task|Shift|Branch) not found""", "তথ্যটি পাওয়া যায়নি — হয়তো মুছে ফেলা হয়েছে।", "العنصر غير موجود."),
        fixed("""^Not allowed""", "এই কাজের অনুমতি আপনার নেই।", "غير مسموح."),
        fixed("""^Request was already reviewed""", "এই আবেদন আগেই দেখা হয়েছে।", "تمت مراجعة هذا الطلب مسبقًا."),
        fixed("""^No change\.""", "কোনো পরিবর্তন নেই।", "لا يوجد تغيير."),
        fixed("""^Payslip unavailable""", "বেতন স্লিপ এখনো তৈরি হয়নি।", "قسيمة الراتب غير متاحة."),

        // ---- HR management results
        Rule(Regex("""^Employee (\S+) added\."""), { "কর্মী ${it.groupValues[1]} যোগ হয়েছে ✓" }, { "تمت إضافة الموظف ${it.groupValues[1]} ✓" }),
        Rule(Regex("""^Saved (\S+)\."""), { "${it.groupValues[1]} সংরক্ষিত ✓" }, { "تم حفظ ${it.groupValues[1]} ✓" }),
        Rule(Regex("""^PIN updated for (\S+)\."""), { "${it.groupValues[1]}-এর PIN বদলানো হয়েছে ✓" }, { "تم تحديث PIN لـ ${it.groupValues[1]} ✓" }),
        fixed("""^Cannot deactivate the last active Super Admin""", "শেষ সুপার অ্যাডমিনকে বন্ধ করা যাবে না।", "لا يمكن إيقاف آخر مسؤول أعلى."),
        Rule(Regex("""^Added new branch: (.+)$"""), { "নতুন ব্রাঞ্চ যোগ হয়েছে: ${it.groupValues[1]}" }, { "تمت إضافة فرع: ${it.groupValues[1]}" }),
        Rule(Regex("""^Branch (.+) saved\.$"""), { "ব্রাঞ্চ ${it.groupValues[1]} সংরক্ষিত ✓" }, { "تم حفظ الفرع ${it.groupValues[1]} ✓" }),
        Rule(Regex("""^Branch (.+) deleted\.$"""), { "ব্রাঞ্চ ${it.groupValues[1]} মুছে ফেলা হয়েছে।" }, { "تم حذف الفرع ${it.groupValues[1]}." }),
        Rule(Regex("""^A branch named (.+) already exists\."""), { "\"${it.groupValues[1]}\" নামে ব্রাঞ্চ আগেই আছে।" }, { "يوجد فرع بالاسم ${it.groupValues[1]}." }),
        Rule(Regex("""^Branch has (\d+) employee"""), { "এই ব্রাঞ্চে ${it.groupValues[1]} জন কর্মী আছেন — আগে তাদের অন্য ব্রাঞ্চে সরান।" }, { "في هذا الفرع ${it.groupValues[1]} موظف — انقلهم أولاً." }),
        Rule(Regex("""^Branch geofence updated to (\d+)m"""), { "হাজিরার সীমা ${it.groupValues[1]} মিটার করা হয়েছে ✓" }, { "تم تحديث النطاق إلى ${it.groupValues[1]} م ✓" }),
        fixed("""^At least one branch must remain""", "অন্তত একটি ব্রাঞ্চ থাকতে হবে।", "يجب أن يبقى فرع واحد على الأقل."),
        Rule(Regex("""^Shift '(.+)' deleted"""), { "শিফট \"${it.groupValues[1]}\" মুছে ফেলা হয়েছে।" }, { "تم حذف الوردية ${it.groupValues[1]}." }),
        Rule(Regex("""^Shift is assigned to (\d+) employee"""), { "এই শিফটে ${it.groupValues[1]} জন কর্মী আছেন — আগে তাদের অন্য শিফটে দিন।" }, { "هذه الوردية لـ ${it.groupValues[1]} موظف — انقلهم أولاً." }),
        fixed("""^At least one shift must remain""", "অন্তত একটি শিফট থাকতে হবে।", "يجب أن تبقى وردية واحدة على الأقل."),
        fixed("""^Company name is required""", "কোম্পানির নাম লিখুন।", "اسم الشركة مطلوب."),
        fixed("""^Company name updated""", "কোম্পানির নাম বদলানো হয়েছে ✓", "تم تحديث اسم الشركة ✓"),
        fixed("""^Attendance overridden""", "হাজিরা সংশোধন হয়েছে ও অডিট লগে রাখা হয়েছে ✓", "تم تعديل الحضور وتسجيله ✓"),
        fixed("""^Amounts must be greater than zero""", "টাকার পরিমাণ শূন্যের বেশি হতে হবে।", "يجب أن تكون المبالغ أكبر من صفر."),
        fixed("""^Salafa advance added""", "অগ্রিম যোগ হয়েছে; মাসিক কিস্তি বেতন থেকে কাটা হবে ✓", "تمت إضافة السلفة ✓"),
        fixed("""^Company asset assigned""", "কোম্পানির জিনিস দেওয়া হয়েছে ও লগে রাখা হয়েছে ✓", "تم تسليم الأصل ✓"),
        fixed("""^Field task assigned""", "ফিল্ডের কাজ দেওয়া হয়েছে ✓", "تم إسناد المهمة ✓"),
        fixed("""^Field task status updated""", "কাজের অবস্থা আপডেট হয়েছে ✓", "تم تحديث حالة المهمة ✓"),
        fixed("""^Notice title is required""", "নোটিশের শিরোনাম লিখুন।", "عنوان الإشعار مطلوب."),
        fixed("""^Notice broadcast""", "নোটিশ পাঠানো হয়েছে ✓", "تم إرسال الإشعار ✓"),
        fixed("""^.+ issued \(.+\)\.$""", "চিঠি তৈরি হয়েছে ✓", "تم إصدار الخطاب ✓"),
        fixed("""^Could not issue letter""", "চিঠি তৈরি করা যায়নি।", "تعذر إصدار الخطاب."),
    )

    private fun fixed(pattern: String, bn: String, ar: String) = Rule(Regex(pattern), { bn }, { ar })

    fun localize(message: String, language: AppLanguage): String {
        if (language == AppLanguage.ENGLISH) return message
        for (rule in rules) {
            val m = rule.match.find(message) ?: continue
            return if (language == AppLanguage.BANGLA) rule.bn(m) else rule.ar(m)
        }
        return message
    }
}
