package com.example.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import com.example.data.preferences.AppLanguage

val LocalAppLanguage = compositionLocalOf { AppLanguage.VI }

@Composable
@ReadOnlyComposable
fun tr(vi: String, en: String): String =
    if (LocalAppLanguage.current == AppLanguage.EN) en else vi
