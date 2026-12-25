package com.astroguide.app.data.local
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
@Dao interface AstroDao {
 @Query("SELECT * FROM observations ORDER BY observedAt DESC") fun observeObservations(): Flow<List<ObservationEntity>>
 @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertObservation(observation: ObservationEntity)
 @Query("SELECT * FROM equipment ORDER BY name") fun observeEquipment(): Flow<List<EquipmentEntity>>
 @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertEquipment(item: EquipmentEntity)
}