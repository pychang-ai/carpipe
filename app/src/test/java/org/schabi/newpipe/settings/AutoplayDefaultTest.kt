package org.schabi.newpipe.settings

import android.app.Application
import androidx.preference.PreferenceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.schabi.newpipe.R
import org.schabi.newpipe.player.helper.PlayerHelper

/** A tapped video starts by itself, on mobile data too, without a second tap. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AutoplayDefaultTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val key get() = context.getString(R.string.autoplay_key)

    private fun store(value: Int) {
        prefs.edit().putString(key, context.getString(value)).commit()
    }

    private fun stored() = prefs.getString(key, null)

    @Before fun clear() {
        prefs.edit().clear().commit()
    }

    @Test fun `without a setting autoplay is always on`() {
        assertTrue(PlayerHelper.isAutoplayAllowedByUser(context))
        assertEquals(
            context.getString(R.string.autoplay_always_key),
            context.getString(R.string.autoplay_value)
        )
    }

    @Test fun `the old Wi-Fi default is moved to always`() {
        store(R.string.autoplay_wifi_key)
        NewPipeSettings.applyAutoplayAlwaysOnce(context)
        assertEquals(context.getString(R.string.autoplay_always_key), stored())
    }

    @Test fun `never is left alone`() {
        store(R.string.autoplay_never_key)
        NewPipeSettings.applyAutoplayAlwaysOnce(context)
        assertEquals(context.getString(R.string.autoplay_never_key), stored())
    }

    @Test fun `Wi-Fi only chosen afterwards is kept`() {
        NewPipeSettings.applyAutoplayAlwaysOnce(context)
        store(R.string.autoplay_wifi_key)
        NewPipeSettings.applyAutoplayAlwaysOnce(context)
        assertEquals(context.getString(R.string.autoplay_wifi_key), stored())
    }
}
