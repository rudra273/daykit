package com.daykit.feature.dns.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsHostValidationTest {
    @Test
    fun acceptsValidPrivateDnsHostnames() {
        assertTrue(isValidPrivateDnsHost("dns.adguard-dns.com"))
        assertTrue(isValidPrivateDnsHost("one.one.one.one"))
        assertTrue(isValidPrivateDnsHost("dns.google"))
        assertTrue(isValidPrivateDnsHost("1dot1dot1dot1.cloudflare-dns.com"))
        assertTrue(isValidPrivateDnsHost("DNS.QUAD9.NET"))
    }

    @Test
    fun rejectsIpsUrlsAndMalformedHostnames() {
        assertFalse(isValidPrivateDnsHost(""))
        assertFalse(isValidPrivateDnsHost("localhost"))
        assertFalse(isValidPrivateDnsHost("1.1.1.1"))
        assertFalse(isValidPrivateDnsHost("8.8.8.8"))
        assertFalse(isValidPrivateDnsHost("https://dns.google"))
        assertFalse(isValidPrivateDnsHost("dns.google/dns-query"))
        assertFalse(isValidPrivateDnsHost("-bad.example.com"))
        assertFalse(isValidPrivateDnsHost("bad-.example.com"))
        assertFalse(isValidPrivateDnsHost("bad..example.com"))
        assertFalse(isValidPrivateDnsHost("bad host.com"))
        assertFalse(isValidPrivateDnsHost("a.b.123"))
    }
}
