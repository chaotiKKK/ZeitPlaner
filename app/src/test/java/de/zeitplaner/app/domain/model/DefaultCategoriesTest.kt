package de.zeitplaner.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCategoriesTest {

    @Test
    fun defaultCategoriesHaveSevenFixedSpecsWithExpectedValues() {
        val expected = listOf(
            // name, icon, color, weeklyMinutes, defaultMinutes
            listOf("Aufräumen", "🏠", "#7FD1C1", "240", "30"),
            listOf("Spülen", "🍽️", "#A8E6C1", "180", "20"),
            listOf("Wäsche", "🧺", "#B8E0F2", "180", "45"),
            listOf("Sortieren & Aussortieren", "📦", "#F2D8A8", "120", "60"),
            listOf("Papierkram", "📄", "#D9C8F2", "120", "30"),
            listOf("Kind", "👶", "#F2C8D9", "1200", "120"),
            listOf("Freizeit", "🎉", "#C8F2DC", "600", "60"),
        )
        assertEquals(7, DefaultCategories.ALL.size)
        DefaultCategories.ALL.forEachIndexed { index, category ->
            val row = expected[index]
            assertEquals((index + 1).toLong(), category.id)
            assertEquals(row[0], category.name)
            assertEquals(row[1], category.icon)
            assertEquals(row[2], category.colorHex)
            assertEquals(row[3].toInt(), category.weeklyMinutes)
            assertEquals(row[4].toInt(), category.defaultMinutes)
            assertEquals((index + 1), category.sortOrder)
            assertTrue(category.isDefault)
            assertTrue(Regex("^#[0-9A-F]{6}$").matches(category.colorHex))
            assertTrue(category.weeklyMinutes in 0..(7 * 24 * 60))
            assertTrue(category.defaultMinutes in 5..600)
        }
    }

    @Test
    fun defaultCategoriesStayWithinDocumentedBounds() {
        // 7 categories with 4/3/3/2/2/20/10 hours per week (44 h/week) and 30/20/45/60/30/120/60 min.
        assertEquals(44 * 60, DefaultCategories.ALL.sumOf { it.weeklyMinutes })
        assertEquals(listOf(30, 20, 45, 60, 30, 120, 60), DefaultCategories.ALL.map { it.defaultMinutes })
        assertEquals(7, DefaultCategories.ALL.map { it.name }.distinct().size)
    }
}
