package com.daykit.feature.wallpaper

import android.graphics.*
import android.media.*
import android.os.Handler
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MidnightSignalTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun frame(time: Float, playing: Boolean, effects: Set<SignalEffect>) =
        LiquidGlassWallpaperRenderer.renderBitmap(WallpaperPreset.LIVE_MIDNIGHT_SIGNAL,
            390,844,timeSeconds = time,context = context,signalPlaying = playing,signalEffects = effects)

    @Test fun posesAndEffects() {
        val still = frame(0f,true,emptySet())
        assertTrue(still.sameAs(frame(3f,true,emptySet())))
        assertFalse(still.sameAs(frame(0f,false,emptySet())))
        for (effect in SignalEffect.entries - SignalEffect.SYNC) {
            assertFalse(effect.name,frame(0f,true,setOf(effect)).sameAs(frame(.46f,true,setOf(effect))))
        }
        val beat = setOf(SignalEffect.WAVE,SignalEffect.PULSE,SignalEffect.MIXER)
        assertTrue(frame(0f,false,beat).sameAs(frame(1f,false,beat)))
        val sheet = Bitmap.createBitmap(780,844,Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        c.drawBitmap(frame(1.25f,true,SignalEffect.defaults),0f,0f,null)
        c.drawBitmap(frame(1.25f,false,SignalEffect.defaults),390f,0f,null)
        context.cacheDir.resolve("signal.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG,100,it) }
    }

    @Test fun silentPlaybackEvents() {
        val audio = requireNotNull(context.getSystemService(AudioManager::class.java))
        org.junit.Assume.assumeFalse(audio.isMusicActive)
        val start = CountDownLatch(1)
        val stop = CountDownLatch(1)
        val playback = SignalPlayback(context,Handler(Looper.getMainLooper())) { active ->
            if (active) start.countDown() else if (start.count == 0L) stop.countDown()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(192000).setTransferMode(AudioTrack.MODE_STATIC).build()
        try {
            track.write(ByteArray(192000),0,192000)
            playback.start()
            track.play()
            assertTrue("play",start.await(3,TimeUnit.SECONDS))
            track.pause()
            assertTrue("pause",stop.await(3,TimeUnit.SECONDS))
        } finally {
            playback.stop()
            track.release()
        }
    }
}
