package com.mctech.screentime.core

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.view.ContextThemeWrapper
import androidx.appcompat.app.AppCompatDelegate
import com.mctech.screentime.R
import com.mctech.screentime.graph

/** Context in the chosen app language */
fun Context.localized(): Context {
    val tag = graph.settings.current.language.ifBlank {
        runCatching { AppCompatDelegate.getApplicationLocales().toLanguageTags() }.getOrDefault("")
    }
    if (tag.isBlank()) return this
    val cfg = Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) }
    return ContextThemeWrapper(this, R.style.Theme_ScreenTime).apply { applyOverrideConfiguration(cfg) }
}
