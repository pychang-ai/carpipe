package org.schabi.newpipe.views

import android.app.Application
import android.view.ContextThemeWrapper
import android.widget.RadioButton
import androidx.preference.PreferenceManager
import com.google.android.exoplayer2.Player.REPEAT_MODE_ALL
import com.google.android.exoplayer2.Player.REPEAT_MODE_OFF
import com.google.android.exoplayer2.Player.REPEAT_MODE_ONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.schabi.newpipe.R
import org.schabi.newpipe.player.helper.PlayerHelper

/** Tapping a video in a playlist plays the whole playlist unless the user switched to one video. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PlaylistPlayModeViewTest {
    private val context =
        ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.LightTheme)

    private fun play(hasOthers: Boolean = true): String {
        var played = ""
        PlaylistPlayModeView.play(context, hasOthers, { played += "single" }, { played += "whole" })
        return played
    }

    private fun select(id: Int) {
        PlaylistPlayModeView(context, null).findViewById<RadioButton>(id).performClick()
    }

    @Test fun `the whole playlist is played without having chosen anything`() {
        assertTrue(
            PlaylistPlayModeView(context, null)
                .findViewById<RadioButton>(R.id.play_playlist).isChecked
        )
        assertEquals("whole", play())
    }

    @Test fun `choosing one video is remembered by the next playlist`() {
        select(R.id.play_single)
        assertTrue(
            PlaylistPlayModeView(context, null)
                .findViewById<RadioButton>(R.id.play_single).isChecked
        )
        assertEquals("single", play())
    }

    @Test fun `switching back plays the whole playlist again`() {
        select(R.id.play_single)
        select(R.id.play_playlist)
        assertEquals("whole", play())
    }

    @Test fun `a playlist of one video plays that video`() {
        assertEquals("single", play(hasOthers = false))
    }

    @Test fun `the whole playlist is not held up by repeating one video`() {
        assertEquals(REPEAT_MODE_OFF, modeAfterPlaying(REPEAT_MODE_ONE))
    }

    @Test fun `repeating everything stays on for the whole playlist`() {
        assertEquals(REPEAT_MODE_ALL, modeAfterPlaying(REPEAT_MODE_ALL))
    }

    @Test fun `repeating one video stays on when only that video is played`() {
        select(R.id.play_single)
        assertEquals(REPEAT_MODE_ONE, modeAfterPlaying(REPEAT_MODE_ONE))
    }

    private fun modeAfterPlaying(mode: Int): Int {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        PlayerHelper.saveRepeatModeToPrefs(context, prefs, mode)
        play()
        return PlayerHelper.retrieveRepeatModeFromPrefs(context, prefs)
    }
}
