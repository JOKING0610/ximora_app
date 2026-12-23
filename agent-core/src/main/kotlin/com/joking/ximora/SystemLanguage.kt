package com.joking.ximora.core

import java.util.Locale

fun localizedText(
    chinese: String,
    english: String,
    locale: Locale = Locale.getDefault(),
): String = if (locale.language.equals("zh", ignoreCase = true)) chinese else english
