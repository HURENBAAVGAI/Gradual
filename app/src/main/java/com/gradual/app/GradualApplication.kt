package com.gradual.app

import android.app.Application
import com.gradual.app.data.WordRepository

class GradualApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        WordRepository.getInstance(this)
    }
}