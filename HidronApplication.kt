package com.nayron.hidronsounds

import android.app.Application
import com.nayron.hidronsounds.data.LocalRepository

class HidronApplication : Application() {
    lateinit var repository: LocalRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = LocalRepository(this)
    }
}
