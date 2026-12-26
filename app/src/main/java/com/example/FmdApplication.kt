package com.example

import android.app.Application
import com.example.utils.Notifications

class FmdApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
    }
}
