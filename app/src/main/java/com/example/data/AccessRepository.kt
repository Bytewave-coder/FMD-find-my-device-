package com.example.data

import android.content.Context
import android.telephony.PhoneNumberUtils
import com.example.commands.FmdPermission
import com.example.database.AccessDatabase
import com.example.database.NotificationPassword
import com.example.database.PhoneNumber
import com.example.database.SmsPassword
import com.example.database.TempPhoneNumber
import kotlinx.coroutines.flow.Flow

const val TEMP_CONTACT_TTL_MILLIS = 10 * 60 * 1000L

class AccessRepository private constructor(context: Context) {
    private val db = AccessDatabase.getInstance(context)
    private val settings = SettingsRepository.getInstance(context)

    fun observePhoneNumbers(): Flow<List<PhoneNumber>> = db.phoneNumberDao().observeAll()
    fun observeSmsPasswords(): Flow<List<SmsPassword>> = db.smsPasswordDao().observeAll()
    fun observeNotificationPasswords(): Flow<List<NotificationPassword>> =
        db.notificationPasswordDao().observeAll()
    fun observeActiveTempNumbers(): Flow<List<TempPhoneNumber>> =
        db.tempPhoneNumberDao().observeActive(System.currentTimeMillis() - TEMP_CONTACT_TTL_MILLIS)

    suspend fun addPhoneNumber(name: String, number: String, permissions: Long = FmdPermission.DEFAULT) {
        db.phoneNumberDao().insert(PhoneNumber(name = name.trim(), number = number.trim(), permissions = permissions))
    }

    suspend fun updatePhoneNumber(item: PhoneNumber) = db.phoneNumberDao().update(item)
    suspend fun deletePhoneNumber(item: PhoneNumber) = db.phoneNumberDao().delete(item)

    suspend fun addSmsPassword(label: String, rawPassword: String, permissions: Long = FmdPermission.DEFAULT) {
        val hash = settings.hashLocalPassword(rawPassword)
        db.smsPasswordDao().insert(SmsPassword(label = label.trim(), passwordHash = hash, permissions = permissions))
    }

    suspend fun updateSmsPassword(item: SmsPassword) = db.smsPasswordDao().update(item)
    suspend fun deleteSmsPassword(item: SmsPassword) {
        db.tempPhoneNumberDao().deleteForPassword(item.id)
        db.smsPasswordDao().delete(item)
    }

    suspend fun addNotificationPassword(label: String, rawPassword: String, permissions: Long = FmdPermission.DEFAULT) {
        val hash = settings.hashLocalPassword(rawPassword)
        db.notificationPasswordDao().insert(
            NotificationPassword(label = label.trim(), passwordHash = hash, permissions = permissions)
        )
    }

    suspend fun updateNotificationPassword(item: NotificationPassword) = db.notificationPasswordDao().update(item)
    suspend fun deleteNotificationPassword(item: NotificationPassword) = db.notificationPasswordDao().delete(item)

    suspend fun checkSmsAccess(senderNumber: String, passwordHash: String?): Long? {
        val minTime = System.currentTimeMillis() - TEMP_CONTACT_TTL_MILLIS
        db.tempPhoneNumberDao().deleteExpired(minTime)

        // Allowlisted phone number check
        val numbers = db.phoneNumberDao().getAll()
        val matched = numbers.firstOrNull { PhoneNumberUtils.compare(it.number, senderNumber) }
        if (matched != null) return matched.permissions

        // SMS password check (adds temporary 10-minute access)
        if (!passwordHash.isNullOrEmpty()) {
            val smsPw = db.smsPasswordDao().findByHash(passwordHash)
            if (smsPw != null) {
                db.tempPhoneNumberDao().insert(
                    TempPhoneNumber(
                        number = senderNumber,
                        smsPasswordId = smsPw.id,
                        createdAtMillis = System.currentTimeMillis(),
                        permissions = smsPw.permissions
                    )
                )
                return smsPw.permissions
            }
        }

        // Active temporary phone number check
        val temp = db.tempPhoneNumberDao().findActive(senderNumber, minTime)
        if (temp != null) return temp.permissions

        return null
    }

    suspend fun checkNotificationAccess(passwordHash: String?): Long? {
        if (passwordHash.isNullOrEmpty()) return null
        return db.notificationPasswordDao().findByHash(passwordHash)?.permissions
    }

    companion object {
        @Volatile
        private var instance: AccessRepository? = null

        fun getInstance(context: Context): AccessRepository =
            instance ?: synchronized(this) {
                instance ?: AccessRepository(context.applicationContext).also { instance = it }
            }
    }
}
