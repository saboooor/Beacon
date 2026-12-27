package com.hilight.studio

/** The ambient window the user started: an id and its original elapsed-realtime deadline. */
data class AmbientWindow(val id: Long, val untilElapsed: Long)
