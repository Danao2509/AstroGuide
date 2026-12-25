package com.astroguide.app.data.local
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
@Database(entities = [ObservationEntity::class, EquipmentEntity::class], version = 1, exportSchema = false)
abstract class AstroDatabase : RoomDatabase() {
 abstract fun astroDao(): AstroDao
 companion object {
  @Volatile private var INSTANCE: AstroDatabase? = null
  fun get(context: Context): AstroDatabase = INSTANCE ?: synchronized(this) {
   INSTANCE ?: Room.databaseBuilder(context.applicationContext, AstroDatabase::class.java, "astroguide.db").build().also { INSTANCE = it }
  }
 }
}