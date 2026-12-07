package com.mctech.screentime.core

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.view.ContextThemeWrapper
import androidx.appcompat.app.AppCompatDelegate
import com.mctech.screentime.R
import com.mctech.screentime.graph

/**
 * The per-app language is applied to activities, but not to the accessibility service's
 * context (its resources follow the display configuration). Services, notifications and
 * the block overlay therefore wrap their context with the chosen language explicitly.
 * A ContextThemeWrapper keeps the wrapped context "visual", so it can host overlay views.
 */
fun Context.localized(): Context {
    val tag = graph.settings.current.language.ifBlank {
        runCatching { AppCompatDelegate.getApplicationLocales().toLanguageTags() }.getOrDefault("")
    }
    if (tag.isBlank()) return this
    val cfg = Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) }
    return ContextThemeWrapper(this, R.style.Theme_ScreenTime).apply { applyOverrideConfiguration(cfg) }
}
