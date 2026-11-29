package com.galaxybuds.client.model.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.galaxybuds.client.core.DevicesInverted
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.core.PlacementState

@Entity(
    tableName = "history",
    indices = [Index("timestamp")]
)
data class HistoryRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val placementL: Int,
    val placementR: Int,
    val batteryL: Int?,
    val batteryR: Int?,
    val batteryCase: Int?,
    val isChargingL: Boolean?,
    val isChargingR: Boolean?,
    val isChargingCase: Boolean?,
    val hostDevice: Int?,
    val noiseControlMode: Int?,
    val timestamp: Long = System.currentTimeMillis()
)
