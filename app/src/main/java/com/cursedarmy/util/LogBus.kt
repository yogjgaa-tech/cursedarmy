package com.cursedarmy.util
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
object LogBus {
    private val mutable = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 512)
    val lines = mutable.asSharedFlow()
    fun emit(vmId: String, line: String) { mutable.tryEmit(vmId to line) }
}
