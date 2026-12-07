package com.feedcontroller.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreferencesRepositoryTest {

    @Test
    fun `normalizeHandle adds at-prefix lowercases and rejects blanks`() {
        assertEquals("@kotlin_dev", PreferencesRepository.normalizeHandle("Kotlin_Dev"))
        assertEquals("@android", PreferencesRepository.normalizeHandle("  @Android  "))
        assertNull(PreferencesRepository.normalizeHandle("   "))
        assertNull(PreferencesRepository.normalizeHandle("@"))
    }
}
