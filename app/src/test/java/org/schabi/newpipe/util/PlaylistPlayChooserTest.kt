package org.schabi.newpipe.util

import android.app.Application
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.schabi.newpipe.R

/** Tapping a video in a playlist offers that video alone or the whole playlist. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PlaylistPlayChooserTest {
    private val played = mutableListOf<String>()

    private fun choose(hasOthers: Boolean) {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
        controller.get().setTheme(R.style.LightTheme)
        val activity = controller.setup().get()
        PlaylistPlayChooser.choose(activity, hasOthers, { played += "single" }, { played += "whole" })
    }

    private fun tap(id: Int) {
        val dialog = ShadowDialog.getLatestDialog()
        assertEquals(emptyList<String>(), played)
        dialog.findViewById<View>(id).performClick()
        assertFalse(dialog.isShowing)
    }

    @Test fun `the first button plays only the tapped video`() {
        choose(true)
        tap(R.id.play_single)
        assertEquals(listOf("single"), played)
    }

    @Test fun `the second button plays the whole playlist`() {
        choose(true)
        tap(R.id.play_playlist)
        assertEquals(listOf("whole"), played)
    }

    @Test fun `a playlist of one video is played without asking`() {
        choose(false)
        assertNull(ShadowDialog.getLatestDialog())
        assertEquals(listOf("single"), played)
    }
}
