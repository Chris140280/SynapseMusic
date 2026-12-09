package com.synapsemusic.dev2

import android.app.Application
import com.synapsemusic.dev2.data.db.AppDatabase
import com.synapsemusic.dev2.data.repository.AudiobookRepository
import com.synapsemusic.dev2.data.repository.MusicRepository
import com.synapsemusic.dev2.data.repository.RadioRepository
import com.synapsemusic.dev2.player.AudioOutputManager

class SynapseApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var repository: MusicRepository
        private set

    lateinit var radioRepository: RadioRepository
        private set

    lateinit var audiobookRepository: AudiobookRepository
        private set

    lateinit var audioOutputManager: AudioOutputManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = AppDatabase.getInstance(this)
        repository = MusicRepository(database.trackDao(), applicationContext)
        radioRepository = RadioRepository(database.radioStationDao())
        audiobookRepository = AudiobookRepository(database.audiobookDao(), applicationContext)
        audioOutputManager = AudioOutputManager(applicationContext)
    }

    companion object {
        lateinit var instance: SynapseApp
            private set
    }
}
