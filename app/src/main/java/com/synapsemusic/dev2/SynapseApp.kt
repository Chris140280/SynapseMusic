package com.synapsemusic.dev2

import android.app.Application
import com.synapsemusic.dev2.data.db.AppDatabase
import com.synapsemusic.dev2.data.repository.MusicRepository
import com.synapsemusic.dev2.data.repository.RadioRepository

class SynapseApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var repository: MusicRepository
        private set

    lateinit var radioRepository: RadioRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = AppDatabase.getInstance(this)
        repository = MusicRepository(database.trackDao(), applicationContext)
        radioRepository = RadioRepository(database.radioStationDao())
    }

    companion object {
        lateinit var instance: SynapseApp
            private set
    }
}
