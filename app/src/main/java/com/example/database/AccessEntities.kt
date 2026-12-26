package com.example.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.commands.FmdPermission

@Entity(tableName = "phone_number")
data class PhoneNumber(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val number: String,
    @ColumnInfo(defaultValue = "0") val permissions: Long = FmdPermission.DEFAULT
)

@Entity(tableName = "sms_password")
data class SmsPassword(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val label: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(defaultValue = "0") val permissions: Long = FmdPermission.DEFAULT
)

@Entity(tableName = "temp_phone_number")
data class TempPhoneNumber(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val number: String,
    @ColumnInfo(name = "sms_password_id") val smsPasswordId: Int,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
    @ColumnInfo(defaultValue = "0") val permissions: Long = FmdPermission.DEFAULT
)

@Entity(tableName = "notification_password")
data class NotificationPassword(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val label: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(defaultValue = "0") val permissions: Long = FmdPermission.DEFAULT
)
