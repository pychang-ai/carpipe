package org.schabi.newpipe.ringtone

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.media.AudioFocusRequestCompat
import androidx.media.AudioManagerCompat
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.ActivityRingtoneBinding
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.util.PermissionHelper
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.util.UiScaleHelper

/** Lets the user pick a part of a song by hand, listen to it and make it the ringtone. */
class RingtoneActivity : AppCompatActivity() {
    private lateinit var binding: ActivityRingtoneBinding
    private lateinit var songTitle: String
    private lateinit var range: ClipRange

    private val folder by lazy { File(cacheDir, "ringtone").apply { mkdirs() } }
    private val song by lazy { File(folder, "song.m4a") }
    private val clip by lazy { File(folder, "clip.m4a") }

    private var player: MediaPlayer? = null
    private var playJob: Job? = null
    private var playhead = -1L

    /** Set while the user is in the system settings to allow changing the ringtone. */
    private var waitingForPermission = false

    // the player of the app pauses when it loses the audio focus, so both are never heard at once
    private val focusRequest by lazy {
        AudioFocusRequestCompat.Builder(AudioManagerCompat.AUDIOFOCUS_GAIN)
            .setOnAudioFocusChangeListener { if (it < 0) stopPlaying() }
            .build()
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(UiScaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityRingtoneBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbarLayout.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(R.string.ringtone_make)

        songTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        binding.songTitle.text = songTitle
        binding.retry.setOnClickListener { load() }
        load()
    }

    private fun load() {
        val serviceId = intent.getIntExtra(EXTRA_SERVICE_ID, 0)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        binding.retry.isVisible = false
        binding.progress.isVisible = true
        binding.status.setText(R.string.ringtone_loading)
        lifecycleScope.launch {
            try {
                val duration = withContext(Dispatchers.IO) {
                    RingtoneAudio.download(serviceId, url, song) { share ->
                        ensureActive()
                        binding.progress.post { binding.progress.progress = (share * 100).toInt() }
                    }
                    RingtoneAudio.durationMillis(song)
                }
                // files made of fragments may only tell the length of the first one; the length the
                // site gives is rounded to seconds, so it is only used when it is clearly longer
                val announced = intent.getLongExtra(EXTRA_DURATION, 0)
                showEditor(if (duration < announced - 2000) announced else duration)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                binding.progress.isVisible = false
                binding.retry.isVisible = e !is UnsupportedAudioException
                binding.status.text = if (e is UnsupportedAudioException) {
                    getString(R.string.ringtone_unsupported)
                } else {
                    describe(e)
                }
                return@launch
            }
            drawWaveform()
        }
    }

    private fun describe(e: Exception): CharSequence = ErrorInfo(e, UserAction.DOWNLOAD_OPEN_DIALOG, "Making a ringtone").getMessage(this)

    private suspend fun drawWaveform() {
        try {
            withContext(Dispatchers.Default) {
                RingtoneAudio.readLoudness(song, range.durationMillis, binding.waveform.loudness) {
                    ensureActive()
                    binding.waveform.postInvalidate()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // the picture is only a help, choosing and listening work without it
            Toast.makeText(this, R.string.ringtone_no_waveform, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showEditor(durationMillis: Long) {
        range = ClipRange(durationMillis, intent.getLongExtra(EXTRA_POSITION, 0))
        binding.loading.isVisible = false
        binding.editor.isVisible = true
        binding.waveform.range = range
        binding.waveform.onRangeChanged = {
            stopPlaying()
            showRange()
        }
        binding.waveform.onPlaceTapped = { play(it, range.durationMillis) }
        binding.play.setOnClickListener {
            if (playJob == null) play(range.start, range.end) else stopPlaying()
        }

        val start = { millis: Long -> range.moveStart(range.start + millis) }
        val end = { millis: Long -> range.moveEnd(range.end + millis) }
        binding.startBackMore.setOnClickListener { adjust { start(-1000) } }
        binding.startBack.setOnClickListener { adjust { start(-100) } }
        binding.startForward.setOnClickListener { adjust { start(100) } }
        binding.startForwardMore.setOnClickListener { adjust { start(1000) } }
        binding.endBackMore.setOnClickListener { adjust { end(-1000) } }
        binding.endBack.setOnClickListener { adjust { end(-100) } }
        binding.endForward.setOnClickListener { adjust { end(100) } }
        binding.endForwardMore.setOnClickListener { adjust { end(1000) } }
        binding.startHere.setOnClickListener {
            val here = playhead
            adjust { range.moveStart(here) }
        }
        binding.endHere.setOnClickListener {
            val here = playhead
            adjust { range.moveEnd(here) }
        }

        binding.useForCalls.setOnClickListener { askThenUseForCalls() }
        binding.saveOnly.setOnClickListener {
            save { report(R.string.ringtone_saved, R.string.ringtone_saved_hint) }
        }
        showRange()
        showPlaying(false)
    }

    private fun adjust(change: () -> Unit) {
        change()
        stopPlaying()
        showRange()
    }

    private fun showRange() {
        binding.startTime.text = getString(R.string.ringtone_start, ClipRange.format(range.start))
        binding.endTime.text = getString(R.string.ringtone_end, ClipRange.format(range.end))
        binding.length.text = getString(R.string.ringtone_length, ClipRange.format(range.length))
        binding.waveform.invalidate()
    }

    private fun showPlaying(playing: Boolean) {
        binding.play.setText(if (playing) R.string.ringtone_stop else R.string.ringtone_listen)
        binding.startHere.isEnabled = playing
        binding.endHere.isEnabled = playing
    }

    /** Plays exactly what would be saved, so that there are no surprises when the phone rings. */
    private fun play(from: Long, to: Long) {
        stopPlaying()
        AudioManagerCompat.requestAudioFocus(audioManager(), focusRequest)
        showPlaying(true)
        playJob = lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { RingtoneAudio.cut(song, clip, from, to) }
                val current = MediaPlayer()
                player = current
                current.setDataSource(clip.path)
                current.prepare()
                current.start()
                while (isActive && current.isPlaying) {
                    playhead = from + current.currentPosition
                    binding.waveform.playhead = playhead
                    delay(50)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@RingtoneActivity, describe(e), Toast.LENGTH_LONG).show()
            }
            stopPlaying()
        }
    }

    private fun stopPlaying() {
        playJob?.cancel()
        playJob = null
        player?.release()
        player = null
        playhead = -1
        binding.waveform.playhead = playhead
        showPlaying(false)
        AudioManagerCompat.abandonAudioFocusRequest(audioManager(), focusRequest)
    }

    private fun audioManager() = getSystemService(AUDIO_SERVICE) as android.media.AudioManager

    private fun askThenUseForCalls() {
        if (Settings.System.canWrite(this)) {
            saveAndUseForCalls()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.ringtone_permission_title)
            .setMessage(R.string.ringtone_permission_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                waitingForPermission = true
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (waitingForPermission) {
            waitingForPermission = false
            if (Settings.System.canWrite(this)) {
                saveAndUseForCalls()
            }
        }
    }

    private fun saveAndUseForCalls() = save { uri ->
        if (RingtoneSaver.useForCalls(this, uri)) {
            report(R.string.ringtone_set, R.string.ringtone_set_hint)
        } else {
            report(R.string.ringtone_saved, R.string.ringtone_not_set_hint)
        }
    }

    private fun save(then: (Uri) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            !PermissionHelper.checkWriteStoragePermissions(this, 0)
        ) {
            return // the user presses the button again once it is allowed
        }
        stopPlaying()
        binding.useForCalls.isEnabled = false
        binding.saveOnly.isEnabled = false
        lifecycleScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    RingtoneAudio.cut(song, clip, range.start, range.end)
                    RingtoneSaver.save(applicationContext, clip, songTitle)
                }
                then(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@RingtoneActivity, describe(e), Toast.LENGTH_LONG).show()
            }
            binding.useForCalls.isEnabled = true
            binding.saveOnly.isEnabled = true
        }
    }

    private fun report(title: Int, message: Int) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    override fun onStop() {
        super.onStop()
        if (binding.editor.isVisible) {
            stopPlaying()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            folder.deleteRecursively()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        private const val EXTRA_SERVICE_ID = "service_id"
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_DURATION = "duration"
        private const val EXTRA_POSITION = "position"

        /** @param positionMillis where the song is playing now, which is where the part begins */
        @JvmStatic
        fun open(
            context: Context,
            serviceId: Int,
            url: String,
            title: String,
            durationSeconds: Long,
            positionMillis: Long
        ) {
            context.startActivity(
                Intent(context, RingtoneActivity::class.java)
                    .putExtra(EXTRA_SERVICE_ID, serviceId)
                    .putExtra(EXTRA_URL, url)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_DURATION, durationSeconds * 1000)
                    .putExtra(EXTRA_POSITION, positionMillis)
            )
        }
    }
}
