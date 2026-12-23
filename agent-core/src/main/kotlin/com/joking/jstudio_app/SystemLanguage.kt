package com.joking.jstudio_app.core

import java.util.Locale

fun localizedText(
    chinese: String,
    english: String,
    locale: Locale = Locale.getDefault(),
): String = if (locale.language.equals("zh", ignoreCase = true)) chinese else english
