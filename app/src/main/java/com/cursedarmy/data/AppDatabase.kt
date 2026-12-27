package com.cursedarmy.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [VmProfile::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() { abstract fun vmDao(): VmDao }
