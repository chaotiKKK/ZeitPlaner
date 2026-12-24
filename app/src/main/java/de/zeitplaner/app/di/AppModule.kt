package de.zeitplaner.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.zeitplaner.app.data.local.AppDatabase
import de.zeitplaner.app.data.local.CategoryDao
import de.zeitplaner.app.data.local.DocumentDao
import de.zeitplaner.app.data.local.GlucoseReadingDao
import de.zeitplaner.app.data.local.PlanDao
import de.zeitplaner.app.data.local.RoutineDao
import de.zeitplaner.app.data.local.TaskDao
import de.zeitplaner.app.data.local.TaskDependencyDao
import de.zeitplaner.app.data.local.TaskStepDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addCallback(AppDatabase.SEED_CALLBACK)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .build()

    @Provides
    fun provideCategoryDao(database: AppDatabase): CategoryDao = database.categoryDao()

    @Provides
    fun provideTaskDao(database: AppDatabase): TaskDao = database.taskDao()

    @Provides
    fun provideTaskDependencyDao(database: AppDatabase): TaskDependencyDao = database.dependencyDao()

    @Provides
    fun providePlanDao(database: AppDatabase): PlanDao = database.planDao()

    @Provides
    fun provideTaskStepDao(database: AppDatabase): TaskStepDao = database.taskStepDao()

    @Provides
    fun provideRoutineDao(database: AppDatabase): RoutineDao = database.routineDao()

    @Provides
    fun provideDocumentDao(database: AppDatabase): DocumentDao = database.documentDao()

    @Provides
    fun provideGlucoseReadingDao(database: AppDatabase): GlucoseReadingDao = database.glucoseReadingDao()
}
