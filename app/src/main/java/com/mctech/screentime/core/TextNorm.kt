package com.mctech.screentime.core

import java.util.Locale

/** Locale independent normalisation so Turkish İ/ı don't break comparisons. */
fun String.norm(): String = lowercase(Locale.ROOT)
    .replace('ı', 'i')
    .replace("i̇", "i")
    .replace('ş', 's').replace('ğ', 'g').replace('ü', 'u')
    .replace('ö', 'o').replace('ç', 'c')
    .replace(' ', ' ')
