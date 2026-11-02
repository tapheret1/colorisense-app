package com.colorisense.app.di

import android.content.Context
import androidx.room.Room
import com.colorisense.app.data.local.AppDatabase
import com.colorisense.app.data.local.dao.CalibrationDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "colorisense_db"
        ).addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3,AppDatabase.MIGRATION_3_4).build()
    }

    @Provides
    @Singleton
    fun provideCalibrationDao(db: AppDatabase): CalibrationDao {
        return db.calibrationDao()
    }
}
