package com.example

import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframePoint
import com.example.domain.model.KeyframeProperty
import com.example.feature.editor.KeyframeEvaluator
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyframeEvaluatorTest {

    @Test
    fun `returns fallback when no keyframes exist for property`() {
        val result = KeyframeEvaluator.evaluate(
            keyframes = emptyList(),
            property = KeyframeProperty.SCALE,
            localTimeMs = 500L,
            defaultValue = 1.25f
        )
        assertEquals(1.25f, result, 0.001f)
    }

    @Test
    fun `interpolates linearly between two keyframes`() {
        val points = listOf(
            KeyframePoint("k1", 0L, KeyframeProperty.OPACITY, 0f, KeyframeEasing.LINEAR),
            KeyframePoint("k2", 1_000L, KeyframeProperty.OPACITY, 1f, KeyframeEasing.LINEAR)
        )
        val mid = KeyframeEvaluator.evaluate(points, KeyframeProperty.OPACITY, 500L, 1f)
        assertEquals(0.5f, mid, 0.001f)
    }

    @Test
    fun `ease in produces slower initial value than linear at quarter time`() {
        val points = listOf(
            KeyframePoint("k1", 0L, KeyframeProperty.SCALE, 1f, KeyframeEasing.LINEAR),
            KeyframePoint("k2", 1_000L, KeyframeProperty.SCALE, 2f, KeyframeEasing.EASE_IN)
        )
        val quarter = KeyframeEvaluator.evaluate(points, KeyframeProperty.SCALE, 250L, 1f)
        assertEquals(1.0625f, quarter, 0.001f)
    }
}
