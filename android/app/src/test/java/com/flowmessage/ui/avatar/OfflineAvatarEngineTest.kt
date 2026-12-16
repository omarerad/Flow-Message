package com.flowmessage.ui.avatar

import com.flowmessage.data.model.ContactAvatarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAvatarEngineTest {

    @Test
    fun `ContactAvatarStyle preserves 4 existing styles and adds 7 new offline styles plus Randomized`() {
        assertEquals(12, ContactAvatarStyle.entries.size)

        val existing = listOf(
            ContactAvatarStyle.INITIALS,
            ContactAvatarStyle.ABSTRACT,
            ContactAvatarStyle.ILLUSTRATED,
            ContactAvatarStyle.MINIMAL
        )
        assertEquals(listOf("Initials", "Abstract", "Illustrated", "Minimal"), existing.map { it.label })
        existing.forEach { assertFalse(it.isGeneratedIllustrationStyle) }

        val additional = ContactAvatarStyle.ADDITIONAL_ILLUSTRATION_STYLES
        assertEquals(
            listOf("Avataaars", "Lorelei", "Personas", "Notionists", "Adventurer", "Bottts", "Pixel Art"),
            additional.map { it.label }
        )
        additional.forEach { assertTrue(it.isGeneratedIllustrationStyle) }
        assertTrue(ContactAvatarStyle.RANDOMIZED.isGeneratedIllustrationStyle)
    }

    @Test
    fun `randomized style deterministically maps contacts across additional illustration styles`() {
        val pool = ContactAvatarStyle.ADDITIONAL_ILLUSTRATION_STYLES
        val assigned = (1..25).map { i ->
            val seed = OfflineAvatarCache.hashToSeed("tel:155500000$i")
            val resolved = OfflineAvatarCache.resolveEffectiveStyle(ContactAvatarStyle.RANDOMIZED, seed)
            assertTrue(resolved in pool)
            assertEquals(resolved, OfflineAvatarCache.resolveEffectiveStyle(ContactAvatarStyle.RANDOMIZED, seed))
            resolved
        }.toSet()
        assertTrue("Expected multiple distinct styles across contacts", assigned.size >= 4)
    }

    @Test
    fun `normalizeContactKey and hashToSeed remain stable across name changes and number formats`() {
        val k1 = OfflineAvatarCache.normalizeContactKey("+8801712345678", "Alice")
        val k2 = OfflineAvatarCache.normalizeContactKey("01712345678", "Alice Renamed")
        assertEquals(k1, k2)
        assertEquals(OfflineAvatarCache.hashToSeed(k1), OfflineAvatarCache.hashToSeed(k2))

        val anonKey = OfflineAvatarCache.normalizeContactKey(null, null)
        assertEquals("anon:default", anonKey)
    }

    @Test
    fun `resolveTraits and cache keys are deterministic per seed and distinct across styles`() {
        val seed = OfflineAvatarCache.hashToSeed("tel:15551234567")

        val t1 = OfflineAvatarEngine.resolveTraits(seed, ContactAvatarStyle.AVATAAARS)
        val t2 = OfflineAvatarEngine.resolveTraits(seed, ContactAvatarStyle.AVATAAARS)
        assertEquals(t1, t2)

        val cacheKeys = ContactAvatarStyle.entries
            .filter { it.isGeneratedIllustrationStyle }
            .map { OfflineAvatarCache.buildCacheKey(seed, it, isMonochrome = false) }
            .toSet()
        assertEquals(7, cacheKeys.size)

        val monoKey = OfflineAvatarCache.buildCacheKey(seed, ContactAvatarStyle.BOTTTS, isMonochrome = true)
        val colorKey = OfflineAvatarCache.buildCacheKey(seed, ContactAvatarStyle.BOTTTS, isMonochrome = false)
        assertNotEquals(monoKey, colorKey)
    }
}
