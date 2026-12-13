package com.daykit.feature.dns.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsCatalogTest {
    @Test
    fun filterReturnsMatchingCategories() {
        assertEquals(DnsCatalog.providers.size, DnsCatalog.filter(DnsCategory.All).size)
        val adBlock = DnsCatalog.filter(DnsCategory.AdBlock)
        assertTrue(adBlock.isNotEmpty())
        assertTrue(adBlock.all { DnsCategory.AdBlock in it.categories })
        val family = DnsCatalog.filter(DnsCategory.Family)
        assertTrue(family.isNotEmpty())
        assertTrue(family.all { DnsCategory.Family in it.categories })
    }

    @Test
    fun findByHostnameMatchesPrimaryAndAliasesCaseInsensitively() {
        assertEquals("AdGuard DNS", DnsCatalog.findByHostname("DNS.ADGUARD-DNS.COM")?.name)
        assertEquals("AdGuard DNS", DnsCatalog.findByHostname("dns.adguard.com")?.name)
        assertEquals("Cloudflare DNS", DnsCatalog.findByHostname("1dot1dot1dot1.cloudflare-dns.com")?.name)
        assertNull(DnsCatalog.findByHostname("custom.example.org"))
        assertNull(DnsCatalog.findByHostname(null))
    }

    @Test
    fun customHostsRoundTripDeduplicatesAndNormalizes() {
        val items = listOf(
            SavedCustomDns("NextDNS Personal", "abc123.dns.nextdns.io"),
            SavedCustomDns("Home Pi", "dns.home.example.com"),
        )
        val json = DnsCatalog.serializeCustomHosts(items)
        val parsed = DnsCatalog.parseCustomHosts(json)
        assertEquals(items, parsed)

        val dupJson = """[{"label":"A","hostname":"DNS.EXAMPLE.COM"},{"label":"B","hostname":"dns.example.com"}]"""
        val deduped = DnsCatalog.parseCustomHosts(dupJson)
        assertEquals(1, deduped.size)
        assertEquals("dns.example.com", deduped.first().hostname)

        assertTrue(DnsCatalog.parseCustomHosts("bad-json").isEmpty())
    }

    @Test
    fun privateDnsStatusParserHandlesAllModes() {
        val custom = PrivateDnsStatusReader.parse("hostname", "DNS.ADGUARD-DNS.COM")
        assertEquals(PrivateDnsMode.Custom, custom.mode)
        assertEquals("dns.adguard-dns.com", custom.hostname)

        val auto = PrivateDnsStatusReader.parse("opportunistic", null)
        assertEquals(PrivateDnsMode.Automatic, auto.mode)
        assertNull(auto.hostname)

        val off = PrivateDnsStatusReader.parse("off", "dns.google")
        assertEquals(PrivateDnsMode.Off, off.mode)
        assertNull(off.hostname)

        val unknown = PrivateDnsStatusReader.parse("hostname", "   ")
        assertEquals(PrivateDnsMode.Unknown, unknown.mode)
        assertNotNull(DnsCatalog.findByHostname(custom.hostname))
    }
}
