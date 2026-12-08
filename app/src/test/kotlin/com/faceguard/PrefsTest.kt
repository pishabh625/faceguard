package com.faceguard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsTest {
    @Test fun codeMustBeFourToEightDigits() {
        assertTrue(Prefs.validCode("1234"))
        assertTrue(Prefs.validCode("12345678"))
        assertFalse(Prefs.validCode("123"))
        assertFalse(Prefs.validCode("123456789"))
    }

    @Test fun codeMustBeDigitsOnly() {
        assertFalse(Prefs.validCode("12a4"))
        assertFalse(Prefs.validCode("12 4"))
        assertFalse(Prefs.validCode("12.4"))
        assertFalse(Prefs.validCode(""))
    }

    @Test fun everyWatchedPackageBelongsToOneGroup() {
        val all = Targets.GROUPS.flatMap { it.packages }
        assertTrue(all.size == all.toSet().size)
        assertTrue(Targets.group("com.instagram.android")?.id == "instagram")
    }
}
