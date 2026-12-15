package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Dao
interface PresetDao {
  @Query("SELECT * FROM presets ORDER BY isBuiltIn DESC, createdAt DESC")
  fun observeAllPresets(): Flow<List<PresetEntity>>

  @Query("SELECT * FROM presets ORDER BY isBuiltIn DESC, createdAt DESC")
  suspend fun getAllPresets(): List<PresetEntity>

  @Query("SELECT * FROM presets WHERE id = :id LIMIT 1")
  suspend fun getPresetById(id: Long): PresetEntity?

  @Query("SELECT * FROM presets WHERE LOWER(name) = LOWER(:name) LIMIT 1")
  suspend fun getPresetByName(name: String): PresetEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPreset(preset: PresetEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertPresets(presets: List<PresetEntity>)

  @Update suspend fun updatePreset(preset: PresetEntity)

  @Query("DELETE FROM presets WHERE id = :id AND isBuiltIn = 0")
  suspend fun deleteCustomPreset(id: Long)
}

@Dao
interface DeviceRuleDao {
  @Query("SELECT * FROM device_rules ORDER BY lastConnectedAt DESC")
  fun observeAllRules(): Flow<List<DeviceRuleEntity>>

  @Query("SELECT * FROM device_rules ORDER BY lastConnectedAt DESC")
  suspend fun getAllRules(): List<DeviceRuleEntity>

  @Query("SELECT * FROM device_rules WHERE deviceSignature = :signature LIMIT 1")
  suspend fun getRule(signature: String): DeviceRuleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRule(rule: DeviceRuleEntity)

  @Query("DELETE FROM device_rules WHERE deviceSignature = :signature")
  suspend fun deleteRule(signature: String)
}

@Database(
  entities = [PresetEntity::class, DeviceRuleEntity::class],
  version = 1,
  exportSchema = false,
)
@TypeConverters(EqConverters::class)
abstract class MyEqDatabase : RoomDatabase() {
  abstract fun presetDao(): PresetDao

  abstract fun deviceRuleDao(): DeviceRuleDao

  companion object {
    @Volatile private var instance: MyEqDatabase? = null

    fun getInstance(context: Context): MyEqDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                MyEqDatabase::class.java,
                "myeq.db",
              )
              .addCallback(
                object : Callback() {
                  override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    CoroutineScope(Dispatchers.IO).launch {
                      getInstance(context).presetDao().insertPresets(BuiltInPresets.defaults)
                    }
                  }
                }
              )
              .build()
              .also { instance = it }
        }
    }
  }
}
