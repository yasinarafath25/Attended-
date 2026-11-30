package com.company.attendants.core.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.company.attendants.domain.model.AppLanguage

/** Current UI language, provided once in App(). */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.BANGLA }

/** Inline translation for screen text: `tr("হাজিরা দিন", "Check in", "تسجيل الحضور")`. */
@Composable
@ReadOnlyComposable
fun tr(bn: String, en: String, ar: String = en): String = pick(LocalAppLanguage.current, bn, en, ar)

fun pick(language: AppLanguage, bn: String, en: String, ar: String = en): String = when (language) {
    AppLanguage.BANGLA -> bn
    AppLanguage.ENGLISH -> en
    AppLanguage.ARABIC -> ar
}

private val BN_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

/** Shows numbers in Bangla digits when the UI is Bangla. */
fun localDigits(text: String, language: AppLanguage): String =
    if (language != AppLanguage.BANGLA) text else text.map { if (it in '0'..'9') BN_DIGITS[it - '0'] else it }.joinToString("")
