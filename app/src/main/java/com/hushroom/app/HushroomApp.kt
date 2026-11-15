package com.hushroom.app

import android.app.Application
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.remote.ApiClient
import com.hushroom.app.data.remote.SocketService
import com.hushroom.app.data.repository.ContactRepository

class HushroomApp : Application() {

    lateinit var sessionManager: SessionManager
        private set

    lateinit var apiClient: ApiClient
        private set

    lateinit var socketService: SocketService
        private set

    lateinit var contactRepository: ContactRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        sessionManager = SessionManager(this)
        sessionManager.ensureLocalSession()

        apiClient = ApiClient(sessionManager)
        socketService = SocketService(sessionManager)
        contactRepository = ContactRepository(this, apiClient.apiService, sessionManager)

        // Connect socket on startup
        socketService.connect()
    }

    companion object {
        lateinit var instance: HushroomApp
            private set
    }
}
