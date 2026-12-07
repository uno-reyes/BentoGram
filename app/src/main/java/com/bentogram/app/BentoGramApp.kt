package com.bentogram.app

import android.app.Application
import com.bentogram.app.data.local.SecurePrefs
import com.bentogram.app.data.local.room.BentoDatabase
import com.bentogram.app.data.repository.BentoRepository
import com.bentogram.app.domain.audio.BentoSoundEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BentoGramApp : Application() {

    lateinit var database: BentoDatabase
        private set
    lateinit var repository: BentoRepository
        private set
    lateinit var soundEngine: BentoSoundEngine
        private set
    lateinit var securePrefs: SecurePrefs
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = BentoDatabase.getInstance(this)
        repository = BentoRepository(database)
        soundEngine = BentoSoundEngine(this)
        securePrefs = SecurePrefs(this)

        appScope.launch {
            repository.ensureSeeded()
            val profile = repository.getProfileOnce()
            soundEngine.enabled = profile.sfxEnabled
            soundEngine.volume = profile.sfxVolume
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        soundEngine.release()
    }
}
