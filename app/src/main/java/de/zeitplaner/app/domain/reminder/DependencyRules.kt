package de.zeitplaner.app.domain.reminder

import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.TaskSpec

/**
 * Dependency rules ("B erst nach A").
 *
 * A dependency is satisfied when the prerequisite is a completed one-time task, or when a recurring
 * prerequisite has been completed at least once (lastCompletedAt != null).
 */
object DependencyRules {

    /** Detects cycles in a graph where key = task and values = tasks it depends on. */
    fun hasCycle(dependencies: Map<Long, Collection<Long>>): Boolean {
        val state = mutableMapOf<Long, Int>() // 1 = visiting, 2 = done

        fun visit(node: Long): Boolean {
            when (state[node]) {
                1 -> return true
                2 -> return false
            }
            state[node] = 1
            for (dependency in dependencies[node].orEmpty()) {
                if (visit(dependency)) return true
            }
            state[node] = 2
            return false
        }

        for (node in dependencies.keys) {
            if (state[node] != 2 && visit(node)) return true
        }
        return false
    }

    fun wouldCreateCycle(
        taskId: Long,
        newDependencies: Collection<Long>,
        existingDependencies: Map<Long, Collection<Long>>,
    ): Boolean {
        if (taskId in newDependencies) return true
        val merged = HashMap<Long, Collection<Long>>()
        for ((key, value) in existingDependencies) {
            merged[key] = value
        }
        merged[taskId] = newDependencies.toSet()
        return hasCycle(merged)
    }

    fun isSatisfied(dependsOnIds: Collection<Long>, tasksById: Map<Long, TaskSpec>): Boolean =
        dependsOnIds.all { dependencyId ->
            val dependency = tasksById[dependencyId] ?: return@all true
            when {
                dependency.isCompleted -> true
                dependency.recurrence != RecurrenceType.ONCE && dependency.lastCompletedAt != null -> true
                else -> false
            }
        }
}
