package com.joking.jstudio_app.util

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object EventBus {

    data class NamedEvent(val name: String, val text: String, val at: Long)

    private val flow = MutableSharedFlow<NamedEvent>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val events: SharedFlow<NamedEvent> = flow.asSharedFlow()

    fun emit(name: String, text: String) {
        flow.tryEmit(NamedEvent(name, text, System.currentTimeMillis()))
    }
}