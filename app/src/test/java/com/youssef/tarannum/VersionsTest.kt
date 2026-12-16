package com.youssef.tarannum

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {

    @Test
    fun aLaterPatchIsNewer() {
        assertTrue(Versions.isNewer("1.0.1", "1.0.0"))
        assertTrue(Versions.isNewer("1.0.10", "1.0.9"))
        assertTrue(Versions.isNewer("1.2.0", "1.1.9"))
        assertTrue(Versions.isNewer("2.0.0", "1.99.99"))
    }

    @Test
    fun theSameVersionIsNotNewer() {
        assertFalse(Versions.isNewer("1.0.0", "1.0.0"))
        assertFalse(Versions.isNewer("v1.0.0", "1.0.0"))
    }

    @Test
    fun anOlderVersionIsNotNewer() {
        assertFalse(Versions.isNewer("1.0.0", "1.0.1"))
        assertFalse(Versions.isNewer("0.9.9", "1.0.0"))
    }

    @Test
    fun aTagWithASuffixStillCompares() {
        assertTrue(Versions.isNewer("v1.1.0-beta", "1.0.9"))
        assertFalse(Versions.isNewer("1.0.0-rc1", "1.0.0"))
    }
}
