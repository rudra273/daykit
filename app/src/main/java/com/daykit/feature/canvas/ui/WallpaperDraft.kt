package com.daykit.feature.canvas.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import com.daykit.feature.dailywidgets.WallpaperLayoutPrefs
import com.daykit.feature.wallpaper.BlackHolePrefs
import com.daykit.feature.wallpaper.SignalEffect
import com.daykit.feature.wallpaper.OrbitalHorizonPrefs
import com.daykit.feature.wallpaper.ShaderWallpaperPrefs
import com.daykit.feature.wallpaper.SceneMotion
import com.daykit.feature.wallpaper.GarageEffect
import com.daykit.feature.wallpaper.VelvetEffect
import com.daykit.feature.wallpaper.WallpaperPreset
import com.daykit.feature.weather.WeatherPrefs
import java.io.File
import java.util.UUID

/** Only Apply publishes these values to the running wallpaper engine. */
internal class WallpaperDraft(private val context: Context, preview: String?) {
    companion object {
        const val PICK_PHOTO = "pick_photo"
    }

    val preset = mutableStateOf(WallpaperPreset.fromId(
        if (preview == null || preview == PICK_PHOTO) WeatherPrefs.wallpaperPresetId(context) else preview
    ))
    val firstPage = mutableStateOf(WeatherPrefs.onlyOnFirstPage(context))
    val dim = mutableFloatStateOf(WeatherPrefs.wallpaperDim(context))
    val signalEffects = mutableStateOf(SignalEffect.load(context))
    val scenes = mutableStateOf(SceneMotion.groups.keys.associateWith { SceneMotion.load(context, it) })
    val garage = mutableStateOf(GarageEffect.load(context))
    val velvet = mutableStateOf(VelvetEffect.load(context))
    val blackHole = mutableStateOf(BlackHolePrefs.load(context))
    val orbital = mutableStateOf(OrbitalHorizonPrefs.load(context))
    val shaders = mutableStateOf(ShaderWallpaperPrefs.loadAll(context))
    val slots = mutableStateOf(WallpaperLayoutPrefs.loadSlots(context))
    val hasPhoto = mutableStateOf(WeatherPrefs.hasWallpaperPhoto(context))
    private val staged = File(context.cacheDir, "wallpaper-${UUID.randomUUID()}.jpg")
    private var picked = false
    private var clearPhoto = false
    val photoFile get() = if (picked) staged else WeatherPrefs.wallpaperPhotoFile(context)

    suspend fun pick(uri: Uri): Boolean {
        if (!WeatherPrefs.stageWallpaperPhoto(context, uri, staged)) return false
        picked = true
        clearPhoto = false
        hasPhoto.value = true
        preset.value = null
        return true
    }

    fun removePhoto() {
        discard()
        clearPhoto = true
        hasPhoto.value = false
    }

    fun discard() {
        picked = false
        staged.delete()
    }

    fun publish(): Boolean {
        val target = WeatherPrefs.wallpaperPhotoFile(context)
        if (clearPhoto && target.exists() && !target.delete()) return false
        if (picked) {
            target.parentFile?.mkdirs()
            val moved = staged.renameTo(target) || runCatching {
                staged.copyTo(target, overwrite = true)
                staged.delete()
                true
            }.getOrDefault(false)
            if (!moved) return false
        }
        picked = false
        clearPhoto = false
        WeatherPrefs.setOnlyOnFirstPage(context, firstPage.value)
        WeatherPrefs.setWallpaperDim(context, dim.floatValue)
        WallpaperLayoutPrefs.saveSlots(context, slots.value)
        when (val selected = preset.value) {
            WallpaperPreset.LIVE_MIDNIGHT_SIGNAL -> SignalEffect.save(context, signalEffects.value)
            in SceneMotion.groups.keys -> if (selected != null) {
                SceneMotion.save(context, selected, scenes.value.getValue(selected))
            }
            WallpaperPreset.LIVE_MIDNIGHT_GARAGE -> GarageEffect.save(context, garage.value)
            WallpaperPreset.LIVE_VELVET -> VelvetEffect.save(context, velvet.value)
            WallpaperPreset.LIVE_BLACK_HOLE -> BlackHolePrefs.save(context, blackHole.value)
            WallpaperPreset.LIVE_ORBITAL_HORIZON -> OrbitalHorizonPrefs.save(context, orbital.value)
            else -> if (selected != null) shaders.value[selected]?.let {
                ShaderWallpaperPrefs.save(context, selected, it)
            }
        }
        WeatherPrefs.setWallpaperPreset(context, preset.value?.id)
        return true
    }
}
