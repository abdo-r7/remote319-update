package com.noor.launcher.core.data

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.BrightnessCurve
import com.noor.launcher.core.data.controls.MediaSessions
import android.media.session.PlaybackState
import org.junit.Test

class BrightnessCurveTest {

    @Test
    fun `the ends of the slider are the ends of the range`() {
        assertThat(BrightnessCurve.level(0f)).isEqualTo(Brightness.MIN_LEVEL)
        assertThat(BrightnessCurve.level(1f)).isEqualTo(Brightness.MAX_LEVEL)
        assertThat(BrightnessCurve.position(Brightness.MIN_LEVEL)).isEqualTo(0f)
        assertThat(BrightnessCurve.position(Brightness.MAX_LEVEL)).isWithin(0.001f).of(1f)
    }

    @Test
    fun `positions outside the slider are held to it`() {
        assertThat(BrightnessCurve.level(-0.5f)).isEqualTo(Brightness.MIN_LEVEL)
        assertThat(BrightnessCurve.level(1.7f)).isEqualTo(Brightness.MAX_LEVEL)
        assertThat(BrightnessCurve.position(0)).isEqualTo(0f)
        assertThat(BrightnessCurve.position(400)).isWithin(0.001f).of(1f)
    }

    @Test
    fun `half the slider is the dim end, as on Android's own slider`() {
        // HLG: the middle of the travel is 1/12 of the light, so the dark end gets the room.
        assertThat(BrightnessCurve.level(0.5f)).isEqualTo(22)
        assertThat(BrightnessCurve.position(22)).isWithin(0.01f).of(0.5f)
    }

    @Test
    fun `every level comes back from its own position, and the curve only rises`() {
        var previous = -1f
        for (level in Brightness.MIN_LEVEL..Brightness.MAX_LEVEL) {
            val position = BrightnessCurve.position(level)
            assertThat(position).isGreaterThan(previous)
            assertThat(BrightnessCurve.level(position)).isEqualTo(level)
            previous = position
        }
    }

    @Test
    fun `a playing session is shown before more recent paused ones`() {
        val sessions = listOf("radio" to PlaybackState.STATE_PAUSED, "podcast" to PlaybackState.STATE_PLAYING, "music" to null)
        assertThat(MediaSessions.pick(sessions) { it.second }?.first).isEqualTo("podcast")
        assertThat(MediaSessions.pick(sessions.filter { it.first != "podcast" }) { it.second }?.first).isEqualTo("radio")
        assertThat(MediaSessions.pick(emptyList<Pair<String, Int?>>()) { it.second }).isNull()
    }

    @Test
    fun `buffering and skipping count as playing, paused and stopped do not`() {
        assertThat(MediaSessions.isPlaying(PlaybackState.STATE_BUFFERING)).isTrue()
        assertThat(MediaSessions.isPlaying(PlaybackState.STATE_SKIPPING_TO_NEXT)).isTrue()
        assertThat(MediaSessions.isPlaying(PlaybackState.STATE_PAUSED)).isFalse()
        assertThat(MediaSessions.isPlaying(PlaybackState.STATE_STOPPED)).isFalse()
        assertThat(MediaSessions.isPlaying(null)).isFalse()
    }
}
