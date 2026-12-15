package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

class EqConverters {
  @TypeConverter
  fun fromIntList(value: List<Int>): String = value.joinToString(",")

  @TypeConverter
  fun toIntList(value: String): List<Int> =
    if (value.isBlank()) listOf(0, 0, 0, 0, 0)
    else value.split(",").mapNotNull { it.trim().toIntOrNull() }
}

@Entity(tableName = "presets")
data class PresetEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val bandLevelsMb: List<Int>,
  val bassBoost: Int,
  val virtualizer: Int,
  val volumeBoostMb: Int,
  val isBuiltIn: Boolean = false,
  val deviceCategoryTag: String = "BALANCED",
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "device_rules")
data class DeviceRuleEntity(
  @PrimaryKey val deviceSignature: String,
  val displayName: String,
  val deviceCategory: String,
  val presetId: Long,
  val autoApply: Boolean = true,
  val lastConnectedAt: Long = System.currentTimeMillis(),
)
