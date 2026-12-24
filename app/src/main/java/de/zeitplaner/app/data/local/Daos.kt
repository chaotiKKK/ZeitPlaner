package de.zeitplaner.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM categories")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("SELECT COUNT(*) FROM tasks WHERE categoryId = :categoryId")
    suspend fun countTasks(categoryId: Long): Int
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observeById(id: Long): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND reminderEnabled = 1 AND channels != 0 AND reminderAt IS NOT NULL")
    suspend fun getPendingReminders(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND isReminderActive = 1")
    suspend fun getActiveReminders(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND reminderEnabled = 1 AND channels != 0 AND (channels & 16) != 0")
    suspend fun getGeofenceCandidates(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: Long)

    /**
     * Atomically moves a due pending reminder into the active state.
     * Returns 1 when this caller claimed it, 0 otherwise (already claimed or not due).
     */
    @Query(
        "UPDATE tasks SET reminderAt = NULL, isReminderActive = 1 " +
            "WHERE id = :taskId AND isCompleted = 0 AND reminderAt IS NOT NULL AND reminderAt <= :now",
    )
    suspend fun claimReminder(taskId: Long, now: Long): Int

    @Query("UPDATE tasks SET reminderAt = :triggerAt WHERE id = :taskId")
    suspend fun updateReminderAt(taskId: Long, triggerAt: Long?)

    @Query("UPDATE tasks SET isReminderActive = 0, reminderAt = :triggerAt WHERE id = :taskId")
    suspend fun deactivateAndSchedule(taskId: Long, triggerAt: Long)
}

@Dao
interface TaskDependencyDao {
    @Query("SELECT * FROM task_dependencies")
    fun observeAll(): Flow<List<TaskDependencyEntity>>

    @Query("SELECT * FROM task_dependencies")
    suspend fun getAll(): List<TaskDependencyEntity>

    @Query("SELECT * FROM task_dependencies WHERE taskId = :taskId")
    suspend fun getForTask(taskId: Long): List<TaskDependencyEntity>

    @Query("SELECT * FROM task_dependencies WHERE dependsOnTaskId = :dependsOnTaskId")
    suspend fun getDependents(dependsOnTaskId: Long): List<TaskDependencyEntity>

    @Query("DELETE FROM task_dependencies WHERE taskId = :taskId")
    suspend fun deleteForTask(taskId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(dependencies: List<TaskDependencyEntity>)
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM plans ORDER BY createdAt DESC, id DESC")
    fun observePlans(): Flow<List<PlanEntity>>

    @Query("SELECT * FROM plan_tasks")
    fun observePlanTasks(): Flow<List<PlanTaskEntity>>

    @Query("SELECT * FROM plans ORDER BY createdAt DESC, id DESC")
    suspend fun getPlans(): List<PlanEntity>

    @Query("SELECT taskId FROM plan_tasks WHERE planId = :planId")
    suspend fun getTaskIds(planId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlan(plan: PlanEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlanTasks(refs: List<PlanTaskEntity>)

    @Query("DELETE FROM plans WHERE id = :planId")
    suspend fun deletePlan(planId: Long)

    @Query("DELETE FROM plans WHERE id NOT IN (SELECT DISTINCT planId FROM plan_tasks)")
    suspend fun deleteEmptyPlans()
}

@Dao
interface TaskStepDao {
    @Query("SELECT * FROM task_steps ORDER BY taskId ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<TaskStepEntity>>

    @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    suspend fun getForTask(taskId: Long): List<TaskStepEntity>

    @Query("SELECT * FROM task_steps WHERE id = :stepId")
    suspend fun getById(stepId: Long): TaskStepEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(step: TaskStepEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(steps: List<TaskStepEntity>)

    @Update
    suspend fun update(step: TaskStepEntity)

    @Query("DELETE FROM task_steps WHERE taskId = :taskId")
    suspend fun deleteForTask(taskId: Long)

    @Query("UPDATE task_steps SET isDone = 0, doneAt = NULL WHERE taskId = :taskId")
    suspend fun resetForTask(taskId: Long)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY startMinute ASC, name COLLATE NOCASE ASC, id ASC")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routine_checkins ORDER BY epochDay ASC")
    fun observeCheckins(): Flow<List<RoutineCheckinEntity>>

    @Query("SELECT * FROM routines ORDER BY startMinute ASC, name COLLATE NOCASE ASC, id ASC")
    suspend fun getAll(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun getById(id: Long): RoutineEntity?

    @Query("SELECT * FROM routines WHERE reminderEnabled = 1 AND channels != 0 AND reminderAt IS NOT NULL")
    suspend fun getPendingReminders(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE reminderEnabled = 1 AND isReminderActive = 1")
    suspend fun getActiveReminders(): List<RoutineEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(routine: RoutineEntity): Long

    @Update
    suspend fun update(routine: RoutineEntity)

    @Delete
    suspend fun delete(routine: RoutineEntity)

    @Query("SELECT * FROM routine_checkins WHERE routineId = :routineId AND epochDay = :epochDay LIMIT 1")
    suspend fun getCheckin(routineId: Long, epochDay: Long): RoutineCheckinEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCheckin(checkin: RoutineCheckinEntity)

    @Query("DELETE FROM routine_checkins WHERE routineId = :routineId AND epochDay = :epochDay")
    suspend fun deleteCheckin(routineId: Long, epochDay: Long)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY createdAt DESC, id DESC")
    fun observeDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM document_pages ORDER BY documentId ASC, pageIndex ASC, id ASC")
    fun observePages(): Flow<List<DocumentPageEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getDocument(id: Long): DocumentEntity?

    @Query("SELECT * FROM document_pages WHERE documentId = :documentId ORDER BY pageIndex ASC, id ASC")
    suspend fun getPages(documentId: Long): List<DocumentPageEntity>

    @Query("SELECT * FROM document_pages WHERE id = :pageId")
    suspend fun getPage(pageId: Long): DocumentPageEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocument(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPage(page: DocumentPageEntity): Long

    @Update
    suspend fun updatePage(page: DocumentPageEntity)

    @Query("DELETE FROM document_pages WHERE id = :pageId")
    suspend fun deletePage(pageId: Long)
}

@Dao
interface GlucoseReadingDao {
    @Query("SELECT * FROM glucose_readings ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<GlucoseReadingEntity>>

    @Query("SELECT * FROM glucose_readings ORDER BY timestamp DESC, id DESC LIMIT 1")
    fun observeLatest(): Flow<GlucoseReadingEntity?>

    @Query("SELECT * FROM glucose_readings ORDER BY timestamp DESC, id DESC")
    suspend fun getAllDescending(): List<GlucoseReadingEntity>

    @Query("SELECT * FROM glucose_readings ORDER BY timestamp ASC, id ASC")
    suspend fun getAllAscending(): List<GlucoseReadingEntity>

    @Query("SELECT * FROM glucose_readings ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun getLatest(): GlucoseReadingEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(reading: GlucoseReadingEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(readings: List<GlucoseReadingEntity>): List<Long>

    @Query("DELETE FROM glucose_readings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM glucose_readings")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM glucose_readings")
    suspend fun count(): Int
}
