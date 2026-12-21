package com.astrex.ui

/** Keeps text labels from overlapping: the first label to claim a spot wins. */
class LabelPlacer(private val capacity: Int = 160) {
    private val rects = FloatArray(capacity * 4)
    private var count = 0

    fun reset() { count = 0 }

    /** Box from (x, y) to (x + w, y + h). Returns true and reserves the box if it is free. */
    fun tryPlace(x: Float, y: Float, w: Float, h: Float): Boolean {
        if (count >= capacity) return false
        for (i in 0 until count) {
            val o = i * 4
            if (x < rects[o + 2] && x + w > rects[o] && y < rects[o + 3] && y + h > rects[o + 1]) return false
        }
        val o = count * 4
        rects[o] = x; rects[o + 1] = y; rects[o + 2] = x + w; rects[o + 3] = y + h
        count++
        return true
    }
}
