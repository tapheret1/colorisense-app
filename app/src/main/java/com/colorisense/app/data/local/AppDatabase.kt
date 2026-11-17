package com.colorisense.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity

@Database(entities = [CalibrationEntity::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun calibrationDao(): CalibrationDao

    companion object {
        val MIGRATION_3_4 = object: Migration(3,4) {
            override fun migrate(db:SupportSQLiteDatabase) {db.execSQL("ALTER TABLE calibrations ADD COLUMN deletedAt INTEGER DEFAULT NULL")}
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE calibrations_v3 (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, targetAnalyte TEXT NOT NULL, featureName TEXT NOT NULL, slope REAL, intercept REAL, rSquared REAL, lod REAL, loq REAL, createdAt INTEGER NOT NULL, snapshotJson TEXT DEFAULT NULL, imageFileName TEXT DEFAULT NULL)")
                db.execSQL("INSERT INTO calibrations_v3 SELECT id,title,targetAnalyte,featureName,slope,intercept,rSquared,lod,loq,createdAt,snapshotJson,imageFileName FROM calibrations")
                db.execSQL("DROP TABLE calibrations")
                db.execSQL("ALTER TABLE calibrations_v3 RENAME TO calibrations")
            }
        }
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE calibrations ADD COLUMN snapshotJson TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE calibrations ADD COLUMN imageFileName TEXT DEFAULT NULL")
            }
        }
    }
}
