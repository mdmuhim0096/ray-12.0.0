package com.example

import com.example.core.model.MediaType
import com.example.data.media.MediaStorageManager
import com.example.domain.model.TimelineRangeGuards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorSafetyGuardsTest {

    @Test
    fun `resolveEffectBounds handles clips longer than 30 seconds without inverted range`() {
        val longClipMs = 220_770L // 3:40 video clip
        val edgeStart = TimelineRangeGuards.resolveEffectBounds(
            clipDurationMs = longClipMs,
            requestedStartMs = 220_570L,
            requestedDurationMs = 2_000L
        )
        assertTrue(edgeStart.minEndMs < edgeStart.maxEndMs)
        assertTrue(edgeStart.startMs in 0L..edgeStart.maxStartMs)
        assertTrue(edgeStart.endMs in edgeStart.minEndMs..edgeStart.maxEndMs)
        assertTrue(edgeStart.durationMs >= 300L)

        val midStart = TimelineRangeGuards.resolveEffectBounds(
            clipDurationMs = longClipMs,
            requestedStartMs = 60_000L,
            requestedDurationMs = 90_000L
        )
        assertEquals(60_000L, midStart.startMs)
        assertEquals(150_000L, midStart.endMs)
        assertTrue(midStart.maxEndMs >= longClipMs)
    }

    @Test
    fun `resolveEffectBounds handles zero and short clip durations safely`() {
        listOf(0L, 100L, 450L, 500L, 1_200L).forEach { dur ->
            val bounds = TimelineRangeGuards.resolveEffectBounds(
                clipDurationMs = dur,
                requestedStartMs = 999L,
                requestedDurationMs = 5_000L
            )
            assertTrue("Expected positive maxStartMs for $dur", bounds.maxStartMs >= 100L)
            assertTrue("Expected minEndMs < maxEndMs for $dur", bounds.minEndMs < bounds.maxEndMs)
            assertTrue(bounds.startMs in 0L..bounds.maxStartMs)
            assertTrue(bounds.endMs in bounds.minEndMs..bounds.maxEndMs)
        }
    }

    @Test
    fun `resolveTrimBounds recovers from inverted or undersized clip bounds`() {
        val inverted = TimelineRangeGuards.resolveTrimBounds(
            originalDurationMs = 400L,
            trimStartMs = 9_000L,
            trimEndMs = 100L
        )
        assertTrue(inverted.maxStartMs >= 100L)
        assertTrue(inverted.startMs in 0L..inverted.maxStartMs)
        assertTrue(inverted.endMs >= inverted.minEndMs)
        assertTrue(inverted.minEndMs < inverted.maxDurationMs)
    }

    @Test
    fun `resolveSourceSplitPoint handles slow motion and too-short clips without throwing`() {
        val tooShort = TimelineRangeGuards.resolveSourceSplitPoint(
            trimStartMs = 1_000L,
            trimEndMs = 1_350L,
            localOffsetMs = 175L,
            speed = 1f,
            minSegmentMs = 200L
        )
        assertNull(tooShort)

        val slowMo = TimelineRangeGuards.resolveSourceSplitPoint(
            trimStartMs = 0L,
            trimEndMs = 2_000L,
            localOffsetMs = 4_000L,
            speed = 0.25f,
            minSegmentMs = 200L
        )
        assertNotNull(slowMo)
        assertTrue(slowMo!! in 200L..1_800L)
    }

    @Test
    fun `resolveTimelineLayout caps max width and bounds ruler labels for very long videos`() {
        val oneHourMetrics = TimelineRangeGuards.resolveTimelineLayout(
            totalDurationMs = 3_600_000L,
            zoom = 4.0f
        )
        assertTrue(oneHourMetrics.widthDp <= 40_000f)
        assertTrue(oneHourMetrics.widthDp >= 360f)
        assertTrue(oneHourMetrics.pxPerMs > 0f)
        assertTrue(oneHourMetrics.maxSeconds / oneHourMetrics.labelStepSec <= 180)
        assertTrue(oneHourMetrics.maxSeconds / oneHourMetrics.tickStepSec <= 600)

        val shortMetrics = TimelineRangeGuards.resolveTimelineLayout(
            totalDurationMs = 1_500L,
            zoom = 1.0f
        )
        assertEquals(6_000L, shortMetrics.totalMs)
        assertTrue(shortMetrics.widthDp >= 360f)
    }

    @Test
    fun `sanitizeExtension strips unsafe characters and falls back by media type`() {
        assertEquals("mp4", MediaStorageManager.sanitizeExtension("mp4", "clip.mov", MediaType.VIDEO))
        assertEquals("mov", MediaStorageManager.sanitizeExtension(null, "vacation.mov?token=123", MediaType.VIDEO))
        assertEquals("mp4", MediaStorageManager.sanitizeExtension("///", "no_extension", MediaType.VIDEO))
        assertEquals("jpg", MediaStorageManager.sanitizeExtension("", "photo", MediaType.IMAGE))
        assertEquals("m4a", MediaStorageManager.sanitizeExtension(null, "audio..!!!", MediaType.AUDIO))
    }
}
