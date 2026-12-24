package de.zeitplaner.app.domain.reminder

import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.TaskSpec
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DependencyRulesTest {

    private fun spec(
        id: Long,
        recurrence: RecurrenceType = RecurrenceType.ONCE,
        isCompleted: Boolean = false,
        lastCompletedAt: Long? = null,
    ) = TaskSpec(
        id = id,
        name = "Aufgabe $id",
        categoryId = 1L,
        estimatedMinutes = 30,
        recurrence = recurrence,
        isCompleted = isCompleted,
        lastCompletedAt = lastCompletedAt,
    )

    @Test
    fun hasCycle_detectsChainsCyclesAndSelfLoops() {
        assertFalse(DependencyRules.hasCycle(emptyMap()))
        assertFalse(DependencyRules.hasCycle(mapOf(1L to listOf(2L), 2L to listOf(3L))))
        assertTrue(DependencyRules.hasCycle(mapOf(1L to listOf(2L), 2L to listOf(1L))))
        assertTrue(DependencyRules.hasCycle(mapOf(1L to listOf(1L))))
        assertTrue(DependencyRules.hasCycle(mapOf(1L to listOf(2L), 2L to listOf(3L), 3L to listOf(1L))))
        // Diamond without cycle: 4 depends on 2 and 3, both depend on 1.
        assertFalse(
            DependencyRules.hasCycle(
                mapOf(4L to listOf(2L, 3L), 2L to listOf(1L), 3L to listOf(1L)),
            ),
        )
    }

    @Test
    fun wouldCreateCycle_detectsIndirectCycleThroughNewDependency() {
        val existing = mapOf<Long, Collection<Long>>(
            1L to listOf(2L),
            2L to listOf(3L),
        )
        // New: 3 depends on 1 -> 3 -> 1 -> 2 -> 3
        assertTrue(DependencyRules.wouldCreateCycle(taskId = 3L, newDependencies = listOf(1L), existingDependencies = existing))
        // New: 3 depends on 4 -> no cycle
        assertFalse(DependencyRules.wouldCreateCycle(taskId = 3L, newDependencies = listOf(4L), existingDependencies = existing))
        // Self dependency
        assertTrue(DependencyRules.wouldCreateCycle(taskId = 1L, newDependencies = listOf(1L), existingDependencies = emptyMap()))
        // Replacing existing edges of the same task must not keep the old cycle alive
        assertFalse(
            DependencyRules.wouldCreateCycle(
                taskId = 2L,
                newDependencies = emptyList(),
                existingDependencies = mapOf(1L to listOf(2L), 2L to listOf(1L)),
            ),
        )
    }

    @Test
    fun isSatisfied_onceTaskNeedsCompletion() {
        val open = spec(1L)
        val done = spec(1L, isCompleted = true)
        assertFalse(DependencyRules.isSatisfied(listOf(1L), mapOf(1L to open)))
        assertTrue(DependencyRules.isSatisfied(listOf(1L), mapOf(1L to done)))
    }

    @Test
    fun isSatisfied_recurringTaskNeedsAtLeastOneCompletion() {
        val neverDone = spec(2L, recurrence = RecurrenceType.WEEKLY)
        val doneOnce = spec(2L, recurrence = RecurrenceType.WEEKLY, lastCompletedAt = 1_700_000_000_000L)
        assertFalse(DependencyRules.isSatisfied(listOf(2L), mapOf(2L to neverDone)))
        assertTrue(DependencyRules.isSatisfied(listOf(2L), mapOf(2L to doneOnce)))
        // isCompleted flag also satisfies the rule
        assertTrue(
            DependencyRules.isSatisfied(
                listOf(2L),
                mapOf(2L to spec(2L, recurrence = RecurrenceType.WEEKLY, isCompleted = true)),
            ),
        )
    }

    @Test
    fun isSatisfied_requiresAllDependenciesAndTreatsMissingAsSatisfied() {
        val done = spec(1L, isCompleted = true)
        val open = spec(2L)
        assertTrue(DependencyRules.isSatisfied(emptyList(), mapOf(1L to done, 2L to open)))
        assertTrue(DependencyRules.isSatisfied(listOf(99L), mapOf(1L to done)))
        assertFalse(DependencyRules.isSatisfied(listOf(1L, 2L), mapOf(1L to done, 2L to open)))
        assertTrue(DependencyRules.isSatisfied(listOf(1L), mapOf(1L to done, 2L to open)))
    }
}
