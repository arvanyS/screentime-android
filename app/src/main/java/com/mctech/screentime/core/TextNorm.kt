package com.mctech.screentime.core

import java.text.Normalizer
import java.util.Locale

private val MARKS = Regex("\\p{Mn}+")

/** Ignores case and accents in any language */
fun String.norm(): String {
    // Upper first folds special lowercase letters
    val folded = uppercase(Locale.ROOT).lowercase(Locale.ROOT).replace('\u00A0', ' ')
    if (folded.all { it.code < 128 }) return folded
    return Normalizer.normalize(folded, Normalizer.Form.NFD).replace(MARKS, "")
}
