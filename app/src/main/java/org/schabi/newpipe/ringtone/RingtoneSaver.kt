package org.schabi.newpipe.ringtone

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/** Puts ringtones where the phone looks for them. */
object RingtoneSaver {
    private const val MIME_TYPE = "audio/mp4"

    /** Adds a file to the ringtones of the phone, where its sound settings list it too. */
    @Suppress("DEPRECATION")
    fun save(context: Context, file: File, title: String): Uri {
        val name = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").take(80)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.TITLE, title)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Audio.AudioColumns.IS_RINGTONE, true)
            put(MediaStore.Audio.AudioColumns.IS_MUSIC, false)
        }
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val folder =
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES)
            folder.mkdirs()
            val copy = File(folder, "$name-${System.currentTimeMillis()}.m4a")
            file.copyTo(copy)
            values.put(MediaStore.MediaColumns.DATA, copy.path)
            return resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not add $copy")
        }

        values.put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.m4a")
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
        values.put(MediaStore.MediaColumns.IS_PENDING, 1)
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not add $name")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Could not write $uri")
            output.use { file.inputStream().use { input -> input.copyTo(it) } }
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
        val finished = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, finished, null, null)
        return uri
    }

    /**
     * Makes a saved ringtone the one for incoming calls. Needs the permission to change system
     * settings.
     *
     * @return whether the phone really took it over, which some phones silently do not
     */
    fun useForCalls(context: Context, ringtone: Uri): Boolean {
        val type = RingtoneManager.TYPE_RINGTONE
        RingtoneManager.setActualDefaultRingtoneUri(context, type, ringtone)
        val current = RingtoneManager.getActualDefaultRingtoneUri(context, type)
        return current?.lastPathSegment == ContentUris.parseId(ringtone).toString()
    }
}
