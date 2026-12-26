package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PhoneNumber::class,
        SmsPassword::class,
        TempPhoneNumber::class,
        NotificationPassword::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AccessDatabase : RoomDatabase() {
    abstract fun phoneNumberDao(): PhoneNumberDao
    abstract fun smsPasswordDao(): SmsPasswordDao
    abstract fun tempPhoneNumberDao(): TempPhoneNumberDao
    abstract fun notificationPasswordDao(): NotificationPasswordDao

    companion object {
        private const val DB_FILENAME = "access.db"

        @Volatile
        private var instance: AccessDatabase? = null

        fun getInstance(context: Context): AccessDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AccessDatabase::class.java,
                    DB_FILENAME
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
    }
}
