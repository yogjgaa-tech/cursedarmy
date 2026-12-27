package com.cursedarmy.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vm_profiles")
data class VmProfile(
    @PrimaryKey val id: String,
    val name: String,
    val distroId: String,
    val desktopId: String,
    val ramMb: Int,
    val cpuCores: Int,
    val rootfsPath: String,
    val status: String = "NOT_INSTALLED",
    val vncPort: Int = 5901,
    val createdAt: Long = System.currentTimeMillis()
)
