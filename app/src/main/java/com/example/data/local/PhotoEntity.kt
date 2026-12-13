package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "photos")
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val originalPath: String,
    val rawPath: String? = null,
    val thumbnailPath: String,
    val createdAtMillis: Long,
    val exifJson: String,
    val recipeJson: String,
    val aspectRatio: String,
    val aiLabel: String? = null
)
