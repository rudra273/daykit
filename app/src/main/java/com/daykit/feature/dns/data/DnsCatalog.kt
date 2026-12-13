package com.daykit.feature.dns.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class DnsCategory(val label: String) {
    All("All"),
    AdBlock("Ad Block"),
    Privacy("Privacy"),
    Family("Family"),
    Speed("Speed"),
}

enum class DnsAccentKey {
    Green,
    Teal,
    Blue,
    Orange,
    Purple,
    Cyan,
    Pink,
    Indigo,
}

data class DnsProviderEntry(
    val id: String,
    val name: String,
    val hostname: String,
    val note: String,
    val categories: Set<DnsCategory>,
    val accent: DnsAccentKey,
    val aliases: Set<String> = emptySet(),
)

data class SavedCustomDns(
    val label: String,
    val hostname: String,
)

object DnsCatalog {
    val providers: List<DnsProviderEntry> = listOf(
        DnsProviderEntry(
            id = "adguard",
            name = "AdGuard DNS",
            hostname = "dns.adguard-dns.com",
            note = "Blocks ads, trackers, and malicious domains across apps.",
            categories = setOf(DnsCategory.AdBlock, DnsCategory.Privacy),
            accent = DnsAccentKey.Green,
            aliases = setOf("dns.adguard.com"),
        ),
        DnsProviderEntry(
            id = "mullvad-adblock",
            name = "Mullvad Adblock",
            hostname = "adblock.dns.mullvad.net",
            note = "Strict no-logs privacy DNS with built-in ad & tracker blocking.",
            categories = setOf(DnsCategory.AdBlock, DnsCategory.Privacy),
            accent = DnsAccentKey.Teal,
        ),
        DnsProviderEntry(
            id = "quad9",
            name = "Quad9",
            hostname = "dns.quad9.net",
            note = "Swiss non-profit DNS blocking malware and phishing domains.",
            categories = setOf(DnsCategory.Privacy),
            accent = DnsAccentKey.Indigo,
        ),
        DnsProviderEntry(
            id = "cloudflare",
            name = "Cloudflare DNS",
            hostname = "one.one.one.one",
            note = "Fast, low-latency encrypted DNS without ad filtering.",
            categories = setOf(DnsCategory.Speed, DnsCategory.Privacy),
            accent = DnsAccentKey.Orange,
            aliases = setOf("1dot1dot1dot1.cloudflare-dns.com"),
        ),
        DnsProviderEntry(
            id = "controld-adblock",
            name = "Control D Adblock",
            hostname = "p2.freedns.controld.com",
            note = "Free encrypted resolver blocking ads, trackers, and malware.",
            categories = setOf(DnsCategory.AdBlock, DnsCategory.Privacy),
            accent = DnsAccentKey.Purple,
        ),
        DnsProviderEntry(
            id = "adguard-family",
            name = "AdGuard Family",
            hostname = "family.adguard-dns.com",
            note = "Blocks ads, trackers, and adult content with Safe Search.",
            categories = setOf(DnsCategory.Family, DnsCategory.AdBlock),
            accent = DnsAccentKey.Cyan,
            aliases = setOf("dns-family.adguard.com"),
        ),
        DnsProviderEntry(
            id = "cloudflare-family",
            name = "Cloudflare Family",
            hostname = "family.cloudflare-dns.com",
            note = "Fast DNS filtering malware and adult content for families.",
            categories = setOf(DnsCategory.Family, DnsCategory.Speed),
            accent = DnsAccentKey.Pink,
        ),
        DnsProviderEntry(
            id = "mullvad-base",
            name = "Mullvad Base",
            hostname = "dns.mullvad.net",
            note = "No-logs encrypted DNS without ad or content filtering.",
            categories = setOf(DnsCategory.Privacy),
            accent = DnsAccentKey.Teal,
        ),
        DnsProviderEntry(
            id = "google",
            name = "Google DNS",
            hostname = "dns.google",
            note = "High-availability global public DNS from Google.",
            categories = setOf(DnsCategory.Speed),
            accent = DnsAccentKey.Blue,
        ),
    )

    fun filter(category: DnsCategory): List<DnsProviderEntry> =
        if (category == DnsCategory.All) providers else providers.filter { category in it.categories }

    fun findByHostname(hostname: String?): DnsProviderEntry? {
        val normalized = hostname?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return null
        return providers.firstOrNull { entry ->
            entry.hostname.equals(normalized, ignoreCase = true) ||
                entry.aliases.any { it.equals(normalized, ignoreCase = true) }
        }
    }

    fun serializeCustomHosts(items: List<SavedCustomDns>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("label", item.label)
                    .put("hostname", item.hostname),
            )
        }
        return array.toString()
    }

    fun parseCustomHosts(raw: String?): List<SavedCustomDns> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val seen = HashSet<String>()
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val host = obj.optString("hostname").trim().lowercase(Locale.ROOT)
                    if (host.isBlank() || !seen.add(host)) continue
                    val label = obj.optString("label").trim().ifBlank { host }
                    add(SavedCustomDns(label = label, hostname = host))
                }
            }
        }.getOrDefault(emptyList())
    }
}
