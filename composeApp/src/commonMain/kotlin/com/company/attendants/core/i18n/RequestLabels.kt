package com.company.attendants.core.i18n

import androidx.compose.runtime.Composable
import com.company.attendants.domain.model.RequestType

/** Plain-language name of a request type (shared by employee and HR screens). */
@Composable
fun requestTypeLabel(type: RequestType): String = when (type) {
    RequestType.LEAVE_ANNUAL -> tr("বার্ষিক ছুটি", "Annual leave", "إجازة سنوية")
    RequestType.LEAVE_SICK -> tr("অসুস্থতার ছুটি", "Sick leave", "إجازة مرضية")
    RequestType.LEAVE_CASUAL -> tr("নৈমিত্তিক ছুটি", "Casual leave", "إجازة عارضة")
    RequestType.LEAVE_UNPAID -> tr("বিনা বেতনে ছুটি", "Unpaid leave", "إجازة بدون راتب")
    RequestType.SHORT_PERMISSION -> tr("কয়েক ঘণ্টার অনুমতি", "Leave for a few hours", "استئذان")
    RequestType.WORK_MISSION -> tr("অফিসের কাজে বাইরে", "Work outside (mission)", "مهمة عمل")
    RequestType.MISSED_PUNCH -> tr("হাজিরা সংশোধন", "Attendance correction", "تصحيح الحضور")
    RequestType.EXPENSE_CLAIM -> tr("খরচের টাকা ফেরত", "Expense refund", "استرداد مصاريف")
}
