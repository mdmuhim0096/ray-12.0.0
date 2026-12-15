package com.example

import com.example.domain.model.VideoEffectPreset
import com.example.engine.video.PlaybackPlayPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPlayPolicyTest {

    @Test
    fun `explicit preview seek preserves target even when player ended or playhead near end`() {
        assertFalse(
            PlaybackPlayPolicy.shouldRestartFromZero(
                isPlaybackEnded = true,
                playheadMs = 5000L,
                videoTotalDurationMs = 5000L,
                totalDurationMs = 5000L,
                hasExplicitSeekTarget = true
            )
        )
        assertFalse(
            PlaybackPlayPolicy.shouldRestartFromZero(
                isPlaybackEnded = false,
                playheadMs = 4990L,
                videoTotalDurationMs = 5000L,
                totalDurationMs = 5000L,
                hasExplicitSeekTarget = true
            )
        )
    }

    @Test
    fun `normal play restarts from zero when ended or near end`() {
        assertTrue(
            PlaybackPlayPolicy.shouldRestartFromZero(
                isPlaybackEnded = true,
                playheadMs = 1200L,
                videoTotalDurationMs = 5000L,
                totalDurationMs = 5000L,
                hasExplicitSeekTarget = false
            )
        )
        assertTrue(
            PlaybackPlayPolicy.shouldRestartFromZero(
                isPlaybackEnded = false,
                playheadMs = 4970L,
                videoTotalDurationMs = 5000L,
                totalDurationMs = 5000L,
                hasExplicitSeekTarget = false
            )
        )
    }

    @Test
    fun `mid-timeline play resumes without resetting to zero`() {
        assertFalse(
            PlaybackPlayPolicy.shouldRestartFromZero(
                isPlaybackEnded = false,
                playheadMs = 2000L,
                videoTotalDurationMs = 5000L,
                totalDurationMs = 5000L,
                hasExplicitSeekTarget = false
            )
        )
    }

    @Test
    fun `isBlurPreset identifies blur GL effects without flagging overlay effects`() {
        assertTrue(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.BLUR))
        assertTrue(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.GAUSSIAN_BLUR))
        assertTrue(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.MOTION_BLUR))
        assertTrue(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.HALO_BLUR))
        assertTrue(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.ZOOM_BLUR))

        assertFalse(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.NONE))
        assertFalse(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.FLASH))
        assertFalse(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.GLITCH))
        assertFalse(PlaybackPlayPolicy.isBlurPreset(VideoEffectPreset.VHS))
    }
}
