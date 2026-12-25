package com.mctech.screentime.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Short sleep effect preview */
object SleepPreview {
    const val SECONDS = 5

    private val _until = MutableStateFlow(0L)
    val until: StateFlow<Long> = _until

    fun start() { _until.value = System.currentTimeMillis() + SECONDS * 1000L }
    fun stop() { _until.value = 0L }
    fun isActive(now: Long = System.currentTimeMillis()) = now < _until.value
}
