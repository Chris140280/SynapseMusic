package dev.chf.synapsemusic

import android.app.Application
import dev.chf.synapsemusic.data.db.AppDatabase
import dev.chf.synapsemusic.data.repository.MusicRepository

class SynapseApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var repository: MusicRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = AppDatabase.getInstance(this)
        repository = MusicRepository(database.trackDao(), applicationContext)
    }

    companion object {
        lateinit var instance: SynapseApp
            private set
    }
}
