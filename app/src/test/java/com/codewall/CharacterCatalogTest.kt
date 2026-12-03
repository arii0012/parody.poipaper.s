package com.codewall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterCatalogTest {
    @Test fun catalogueHasUniqueStableIds() {
        val ids = CharacterCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertFalse(ids.isEmpty())
    }

    @Test fun everyCharacterHasAValidUniverseAndHue() {
        val universes = CharacterCatalog.universes.toSet()
        assertTrue(universes.isNotEmpty())
        CharacterCatalog.all.forEach { character ->
            assertTrue(character.universe in universes)
            assertTrue(character.hue.isFinite())
            assertTrue(character.hue >= 0f && character.hue < 360f)
        }
    }

    @Test fun everyCatalogEntryCanBeResolvedByItsId() {
        CharacterCatalog.all.forEach { character ->
            assertNotNull(CharacterCatalog.find(character.id))
            assertEquals(character, CharacterCatalog.find(character.id))
        }
    }

    @Test fun unknownCharacterIdIsHandledSafely() {
        assertEquals(null, CharacterCatalog.find("missing-character"))
    }
}
