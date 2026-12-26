package com.example.stolen

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StoredAudioMeta(
    val path: String,
    val displayName: String
)

/**
 * Copies user-picked audio files into app-private storage and plays two audio
 * slots in a continuous alternating loop: Audio 1 -> Audio 2 -> Audio 1 -> ...
 */
class DualAudioLoopPlayer(
    private val context: Context,
    private val onTrackChanged: (slot: Int, name: String) -> Unit = { _, _ -> },
    private val onFallbackRequired: () -> Unit = {}
) {
    private var mediaPlayer: MediaPlayer? = null
    private var activePlaylist: List<Pair<Int, StoredAudioMeta>> = emptyList()
    private var currentIndex = 0
    private var isPlayingLoop = false

    fun startFromSettings(): Boolean {
        val settings = SettingsRepository.getInstance(context)
        val playlist = buildList {
            val p1 = settings.getStolenAudio1Path()
            if (p1.isNotBlank() && File(p1).exists()) {
                add(1 to StoredAudioMeta(p1, settings.getStolenAudio1Name().ifBlank { "Audio 1" }))
            }
            val p2 = settings.getStolenAudio2Path()
            if (p2.isNotBlank() && File(p2).exists()) {
                add(2 to StoredAudioMeta(p2, settings.getStolenAudio2Name().ifBlank { "Audio 2" }))
            }
        }
        return startPlaylist(playlist)
    }

    fun startSingleSlotPreview(slot: Int): Boolean {
        val settings = SettingsRepository.getInstance(context)
        val path = if (slot == 1) settings.getStolenAudio1Path() else settings.getStolenAudio2Path()
        val name = if (slot == 1) settings.getStolenAudio1Name() else settings.getStolenAudio2Name()
        if (path.isBlank() || !File(path).exists()) return false
        return startPlaylist(listOf(slot to StoredAudioMeta(path, name.ifBlank { "Audio $slot" })))
    }

    private fun startPlaylist(playlist: List<Pair<Int, StoredAudioMeta>>): Boolean {
        stop()
        if (playlist.isEmpty()) {
            return false
        }
        activePlaylist = playlist
        currentIndex = 0
        isPlayingLoop = true
        playCurrent(consecutiveErrors = 0)
        return true
    }

    private fun playCurrent(consecutiveErrors: Int) {
        if (!isPlayingLoop || activePlaylist.isEmpty()) return
        if (consecutiveErrors >= activePlaylist.size) {
            context.fmdLog().add("ERROR", TAG, "All custom audio slots failed; falling back to default alarm.")
            stop()
            onFallbackRequired()
            return
        }

        val (slot, meta) = activePlaylist[currentIndex]
        val file = File(meta.path)
        if (!file.exists()) {
            advanceIndex()
            playCurrent(consecutiveErrors + 1)
            return
        }

        releasePlayer()
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    if (!isPlayingLoop) return@setOnCompletionListener
                    advanceIndex()
                    playCurrent(consecutiveErrors = 0)
                }
                setOnErrorListener { _, what, extra ->
                    context.fmdLog().add("WARN", TAG, "Audio slot $slot playback error (what=$what extra=$extra)")
                    if (isPlayingLoop) {
                        advanceIndex()
                        playCurrent(consecutiveErrors + 1)
                    }
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            onTrackChanged(slot, meta.displayName)
            context.fmdLog().add("DEBUG", TAG, "Playing Audio $slot/${activePlaylist.size}: ${meta.displayName}")
        }.onFailure { err ->
            context.fmdLog().add("WARN", TAG, "Failed to start Audio $slot: ${err.message}")
            advanceIndex()
            playCurrent(consecutiveErrors + 1)
        }
    }

    private fun advanceIndex() {
        if (activePlaylist.isEmpty()) return
        currentIndex = (currentIndex + 1) % activePlaylist.size
    }

    fun stop() {
        isPlayingLoop = false
        releasePlayer()
    }

    private fun releasePlayer() {
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        }
        mediaPlayer = null
    }

    companion object {
        private const val TAG = "DualAudioLoop"

        suspend fun importAudioToPrivateStorage(
            context: Context,
            slot: Int,
            uri: Uri
        ): Result<StoredAudioMeta> = withContext(Dispatchers.IO) {
            runCatching {
                require(slot == 1 || slot == 2) { "Audio slot must be 1 or 2." }
                val displayName = resolveDisplayName(context, uri) ?: "Audio $slot"
                val dest = File(context.filesDir, "stolen_audio_slot_$slot.audio")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to open selected audio file.")
                if (dest.length() == 0L) {
                    dest.delete()
                    error("Selected audio file is empty.")
                }
                context.fmdLog().add("INFO", TAG, "Saved Audio $slot: $displayName (${dest.length()} bytes)")
                StoredAudioMeta(dest.absolutePath, displayName)
            }
        }

        fun deleteSlotFile(path: String) {
            if (path.isNotBlank()) {
                runCatching { File(path).delete() }
            }
        }

        private fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }
}
