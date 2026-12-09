package com.example.sleeptimer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Состояние таймера, общее для сервиса и экрана (один процесс). */
object TimerState {
    var running by mutableStateOf(false)
    var remainingMs by mutableLongStateOf(0L)
    var totalMs by mutableLongStateOf(0L)
}

fun formatTime(ms: Long): String {
    val s = (ms + 999) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (s >= 6000) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(s / 60, sec)
}
