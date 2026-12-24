package de.zeitplaner.app.data.repository

import androidx.room.withTransaction
import de.zeitplaner.app.data.local.AppDatabase
import de.zeitplaner.app.data.local.PlanDao
import de.zeitplaner.app.data.local.PlanEntity
import de.zeitplaner.app.data.local.PlanTaskEntity
import de.zeitplaner.app.data.local.TaskDao
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.planner.WeekSpan
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlanRepository @Inject constructor(
    private val database: AppDatabase,
    private val planDao: PlanDao,
    private val taskDao: TaskDao,
) {
    val plans: Flow<List<PlanEntity>> = planDao.observePlans()
    val planTasks: Flow<List<PlanTaskEntity>> = planDao.observePlanTasks()

    /**
     * Saves a plan snapshot. Returns the new plan id, or null when no valid task is selected.
     */
    suspend fun savePlan(
        name: String,
        mode: PlanMode,
        span: WeekSpan,
        taskIds: Collection<Long>,
    ): Long? {
        if (taskIds.isEmpty()) return null
        return database.withTransaction {
            val existingIds = taskDao.getAll().map { it.id }.toSet()
            val validTaskIds = taskIds.filter { it in existingIds }.distinct()
            if (validTaskIds.isEmpty()) return@withTransaction null
            val plan = PlanEntity(
                name = name.trim().ifBlank { defaultPlanName(mode, span) }.take(80),
                mode = mode,
                startYear = span.start.year,
                startWeek = span.start.week,
                endYear = span.end.year,
                endWeek = span.end.week,
            )
            val planId = planDao.insertPlan(plan)
            planDao.insertPlanTasks(validTaskIds.map { PlanTaskEntity(planId = planId, taskId = it) })
            planId
        }
    }

    suspend fun deletePlan(planId: Long) {
        planDao.deletePlan(planId)
    }

    private fun defaultPlanName(mode: PlanMode, span: WeekSpan): String {
        val weeks = if (span.start.week == span.end.week) "KW ${span.start.week}" else "KW ${span.start.week}–${span.end.week}"
        return if (mode == PlanMode.EARLIEST) "Berechnet ab $weeks" else "Plan $weeks"
    }
}
