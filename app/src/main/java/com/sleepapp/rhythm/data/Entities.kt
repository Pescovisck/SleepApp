package com.sleepapp.rhythm.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val startMillis: Long,
    val endMillis: Long,
    val source: String,
    val syncedAtMillis: Long?,
)

@Entity(tableName = "signals")
data class SignalEntity(
    @PrimaryKey val atMillis: Long,
    val screenOn: Boolean,
    val moving: Boolean,
    val dark: Boolean,
    val charging: Boolean,
)
