package com.example.hostelfixfrontend

import android.app.Application
import com.example.hostelfixfrontend.data.api.ApiClient
import com.example.hostelfixfrontend.data.auth.SessionStore
import com.example.hostelfixfrontend.data.local.HostelDatabase
import com.example.hostelfixfrontend.data.repository.HostelFixApplicationAccess
import com.example.hostelfixfrontend.data.repository.HostelRepository

class HostelFixApplication : Application(), HostelFixApplicationAccess {
    private val database by lazy { HostelDatabase.create(this) }
    private val session by lazy { SessionStore(this) }
    private val api by lazy { ApiClient.create(session) }
    private val dataRepository by lazy { HostelRepository(this, api, database.hostelDao(), session) }
    override fun repository(): HostelRepository = dataRepository
}
