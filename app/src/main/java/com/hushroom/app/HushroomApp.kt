package com.hushroom.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.util.DebugLogger
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.remote.ApiClient
import com.hushroom.app.data.remote.SocketService
import com.hushroom.app.data.repository.ContactRepository
import com.hushroom.app.utils.AudioCallManager

class HushroomApp : Application(), ImageLoaderFactory {

    lateinit var sessionManager: SessionManager
        private set

    lateinit var apiClient: ApiClient
        private set

    lateinit var socketService: SocketService
        private set

    lateinit var contactRepository: ContactRepository
        private set

    lateinit var audioCallManager: AudioCallManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        sessionManager = SessionManager(this)
        sessionManager.ensureLocalSession()

        apiClient = ApiClient(sessionManager)
        socketService = SocketService(sessionManager)
        contactRepository = ContactRepository(this, apiClient.apiService, sessionManager)
        audioCallManager = AudioCallManager(this, socketService, apiClient.apiService, sessionManager)

        // Connect socket on startup
        socketService.connect()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .logger(DebugLogger())
            .crossfade(true)
            .build()
    }

    companion object {
        lateinit var instance: HushroomApp
            private set
    }
}
