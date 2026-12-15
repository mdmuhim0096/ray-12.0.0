package com.example.feature.editor

import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframePoint
import com.example.domain.model.KeyframeProperty
import kotlin.math.pow

object KeyframeEvaluator {

    fun evaluate(
        keyframes: List<KeyframePoint>,
        property: KeyframeProperty,
        localTimeMs: Long,
        defaultValue: Float
    ): Float {
        val points = keyframes
            .filter { it.property == property }
            .sortedBy { it.timeOffsetMs }

        if (points.isEmpty()) return defaultValue
        if (localTimeMs <= points.first().timeOffsetMs) return points.first().value
        if (localTimeMs >= points.last().timeOffsetMs) return points.last().value

        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            if (localTimeMs in a.timeOffsetMs..b.timeOffsetMs) {
                val span = (b.timeOffsetMs - a.timeOffsetMs).coerceAtLeast(1L).toFloat()
                val rawT = ((localTimeMs - a.timeOffsetMs) / span).coerceIn(0f, 1f)
                val easedT = applyEasing(rawT, b.easing)
                return a.value + (b.value - a.value) * easedT
            }
        }
        return defaultValue
    }

    private fun applyEasing(t: Float, easing: KeyframeEasing): Float = when (easing) {
        KeyframeEasing.LINEAR -> t
        KeyframeEasing.EASE_IN -> t * t
        KeyframeEasing.EASE_OUT -> 1f - (1f - t).pow(2)
        KeyframeEasing.EASE_IN_OUT -> {
            if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).pow(2) / 2f
        }
    }
}
