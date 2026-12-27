package com.cursedarmy

import android.app.Application
import androidx.room.Room
import com.cursedarmy.data.AppDatabase

class CursedArmyApp : Application() {
    val database by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "cursedarmy.db")
            .fallbackToDestructiveMigration().build()
    }
}
