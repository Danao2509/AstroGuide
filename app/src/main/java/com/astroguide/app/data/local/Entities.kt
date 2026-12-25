package com.astroguide.app.data.local
import androidx.room.Entity
import androidx.room.PrimaryKey
@Entity(tableName = "observations")
data class ObservationEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val objectName: String, val observedAt: String, val location: String, val telescope: String, val eyepiece: String, val magnification: String, val rating: Int, val comments: String)
@Entity(tableName = "equipment")
data class EquipmentEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val category: String, val details: String)