package com.daykit.feature.filelocker

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Exercises the Media3 runtime after applying the transitive Guava security constraint. */
@RunWith(AndroidJUnit4::class)
class MediaPlaybackTest {
    @Test
    fun localAudioPlaysToCompletion() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("playback-test", ".wav", context.cacheDir)
        val completed = CountDownLatch(1)
        var failure: PlaybackException? = null
        var player: ExoPlayer? = null
        try {
            // 250 ms of silent PCM, 8 kHz mono, 16 bits per sample.
            file.writeBytes(ByteBuffer.allocate(4044).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()).putInt(4036).put("WAVEfmt ".toByteArray())
                putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000)
                putShort(2).putShort(16).put("data".toByteArray()).putInt(4000)
            }.array())
            instrumentation.runOnMainSync {
                player = ExoPlayer.Builder(context).build()
                val instance = checkNotNull(player)
                instance.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) completed.countDown()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        failure = error
                        completed.countDown()
                    }
                })
                instance.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                instance.prepare()
                instance.play()
            }
            assertTrue("Playback timed out", completed.await(15, TimeUnit.SECONDS))
            failure?.let { throw it }
        } finally {
            instrumentation.runOnMainSync { player?.release() }
            file.delete()
        }
    }
}
