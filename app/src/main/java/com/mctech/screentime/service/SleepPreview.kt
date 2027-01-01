package com.mctech.screentime.service

import com.mctech.screentime.data.SleepConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Short preview of unsaved sleep effects */
object SleepPreview {
    const val SECONDS = 5
    private const val AFTER_DRAG_MS = 2_000L

    /** [until] null = held by a finger */
    data class State(val config: SleepConfig, val until: Long?, val countdown: Boolean = false) {
        fun isActive(now: Long) = until == null || now < until
    }

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state

    fun start(config: SleepConfig) { _state.value = State(config, System.currentTimeMillis() + SECONDS * 1000L, countdown = true) }

    /** While a slider moves */
    fun hold(config: SleepConfig) { _state.value = State(config, null) }

    /** Slider released */
    fun release(config: SleepConfig) { _state.value = State(config, System.currentTimeMillis() + AFTER_DRAG_MS) }

    fun stop() { _state.value = null }
}
