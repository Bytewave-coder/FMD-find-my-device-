package com.example.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PhoneNumberDao {
    @Query("SELECT * FROM phone_number ORDER BY name ASC")
    fun observeAll(): Flow<List<PhoneNumber>>

    @Query("SELECT * FROM phone_number")
    suspend fun getAll(): List<PhoneNumber>

    @Insert
    suspend fun insert(item: PhoneNumber): Long

    @Update
    suspend fun update(item: PhoneNumber)

    @Delete
    suspend fun delete(item: PhoneNumber)
}

@Dao
interface SmsPasswordDao {
    @Query("SELECT * FROM sms_password ORDER BY label ASC")
    fun observeAll(): Flow<List<SmsPassword>>

    @Query("SELECT * FROM sms_password WHERE password_hash = :hash LIMIT 1")
    suspend fun findByHash(hash: String): SmsPassword?

    @Insert
    suspend fun insert(item: SmsPassword): Long

    @Update
    suspend fun update(item: SmsPassword)

    @Delete
    suspend fun delete(item: SmsPassword)
}

@Dao
interface TempPhoneNumberDao {
    @Query("SELECT * FROM temp_phone_number WHERE created_at_millis >= :minCreatedAt")
    fun observeActive(minCreatedAt: Long): Flow<List<TempPhoneNumber>>

    @Query("SELECT * FROM temp_phone_number WHERE number = :number AND created_at_millis >= :minCreatedAt LIMIT 1")
    suspend fun findActive(number: String, minCreatedAt: Long): TempPhoneNumber?

    @Insert
    suspend fun insert(item: TempPhoneNumber): Long

    @Query("DELETE FROM temp_phone_number WHERE created_at_millis < :minCreatedAt")
    suspend fun deleteExpired(minCreatedAt: Long)

    @Query("DELETE FROM temp_phone_number WHERE sms_password_id = :passwordId")
    suspend fun deleteForPassword(passwordId: Int)
}

@Dao
interface NotificationPasswordDao {
    @Query("SELECT * FROM notification_password ORDER BY label ASC")
    fun observeAll(): Flow<List<NotificationPassword>>

    @Query("SELECT * FROM notification_password WHERE password_hash = :hash LIMIT 1")
    suspend fun findByHash(hash: String): NotificationPassword?

    @Insert
    suspend fun insert(item: NotificationPassword): Long

    @Update
    suspend fun update(item: NotificationPassword)

    @Delete
    suspend fun delete(item: NotificationPassword)
}
