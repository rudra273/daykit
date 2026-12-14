package com.daykit.feature.wallpaper

import android.content.Context
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler

/** Active only while Midnight Signal is visible and playback sync is enabled. */
internal class SignalPlayback(context: Context, private val handler: Handler, val onChange: (Boolean) -> Unit) {
    private val audio by lazy { context.getSystemService(AudioManager::class.java) }
    private var listening = false
    private val refresh = Runnable {
        if (listening) onChange(audio?.isMusicActive == true)
    }
    private val callback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            if (!listening) return
            // The audio output may still be draining when Android reports a pause.
            handler.removeCallbacks(refresh)
            handler.postDelayed(refresh, 160L)
            handler.postDelayed(refresh, 800L)
        }
    }

    fun start(): Boolean {
        if (!listening) {
            listening = runCatching {
                requireNotNull(audio).registerAudioPlaybackCallback(callback, handler)
            }.isSuccess
        }
        return audio?.isMusicActive == true
    }

    fun stop() {
        if (!listening) return
        listening = false
        handler.removeCallbacks(refresh)
        audio?.unregisterAudioPlaybackCallback(callback)
    }
}
