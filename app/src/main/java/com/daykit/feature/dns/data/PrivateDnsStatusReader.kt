package com.daykit.feature.dns.data

import android.content.Context
import android.provider.Settings
import java.util.Locale

enum class PrivateDnsMode {
    Custom,
    Automatic,
    Off,
    Unknown,
}

data class PrivateDnsStatus(
    val mode: PrivateDnsMode,
    val hostname: String? = null,
)

object PrivateDnsStatusReader {
    private const val KEY_MODE = "private_dns_mode"
    private const val KEY_SPECIFIER = "private_dns_specifier"

    fun parse(rawMode: String?, rawSpecifier: String?): PrivateDnsStatus {
        val mode = rawMode?.trim()?.lowercase(Locale.ROOT)
        val host = rawSpecifier?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        return when (mode) {
            "hostname" -> if (host != null) {
                PrivateDnsStatus(PrivateDnsMode.Custom, host)
            } else {
                PrivateDnsStatus(PrivateDnsMode.Unknown, null)
            }
            "opportunistic" -> PrivateDnsStatus(PrivateDnsMode.Automatic, null)
            "off" -> PrivateDnsStatus(PrivateDnsMode.Off, null)
            else -> PrivateDnsStatus(PrivateDnsMode.Unknown, null)
        }
    }

    fun read(context: Context): PrivateDnsStatus = runCatching {
        val resolver = context.contentResolver
        val rawMode = Settings.Global.getString(resolver, KEY_MODE)
        val rawSpecifier = Settings.Global.getString(resolver, KEY_SPECIFIER)
        parse(rawMode, rawSpecifier)
    }.getOrDefault(PrivateDnsStatus(PrivateDnsMode.Unknown, null))
}
