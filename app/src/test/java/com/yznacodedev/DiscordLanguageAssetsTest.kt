package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiscordLanguageAssetsTest {
    @Test
    fun mapsEverySupportedLanguageToItsOwnPresenceAsset() {
        val names = listOf("HTML", "CSS", "JavaScript", "TypeScript", "Python", "Java", "Kotlin", "Rust", "Go", "C", "C++", "C#", "Dart", "JSON", "SQL", "Shell", "Ruby", "PHP", "Swift")
        val keys = names.mapNotNull(DiscordLanguageAssets::keyFor)
        assertEquals(names.size, keys.size)
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun textUsesDefaultAppArtwork() {
        assertNull(DiscordLanguageAssets.keyFor("TEXT"))
    }
}
