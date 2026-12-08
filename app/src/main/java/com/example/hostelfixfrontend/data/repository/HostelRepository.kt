package com.example.hostelfixfrontend.data.repository

import android.content.Context
import android.net.Uri
import androidx.work.*
import com.example.hostelfixfrontend.data.api.*
import com.example.hostelfixfrontend.data.auth.SessionStore
import com.example.hostelfixfrontend.data.local.*
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.IOException
import java.util.UUID

class HostelRepository(
    private val context: Context,
    val api: HostelApi,
    private val dao: HostelDao,
    private val session: SessionStore
) {
    private val gson = Gson()
    val grievances: Flow<List<GrievanceCache>> = dao.observeGrievances()
    val services: Flow<List<ServiceCache>> = dao.observeServices()
    val announcements: Flow<List<AnnouncementCache>> = dao.observeAnnouncements()
    val queuedCount: Flow<Int> = dao.pendingCount()

    suspend fun signIn(email: String, password: String): ProfileDto {
        val token = api.login(AuthPayload(email.trim(), password))
        session.save(token.accessToken, token.refreshToken)
        return api.me()
    }

    suspend fun acceptOidcAccessToken(accessToken: String): ProfileDto {
        session.save(accessToken, "")
        return api.me()
    }

    suspend fun signOut() {
        session.currentRefresh()?.takeIf(String::isNotBlank)?.let { runCatching { api.logout(RefreshPayload(it)) } }
        session.clear()
    }

    suspend fun restoreProfile(): ProfileDto? = if (session.accessToken.first().isNullOrBlank()) null else api.me()

    suspend fun refreshDashboard() {
        runCatching { api.grievances().content.map(GrievanceDto::toCache) }.onSuccess { dao.saveGrievances(it) }
        runCatching { api.services().map { ServiceCache(it.id, it.name, it.description) } }.onSuccess { dao.saveServices(it) }
        runCatching { api.announcements().map { AnnouncementCache(it.id, it.title, it.body, it.publishAt, it.expiresAt) } }.onSuccess { dao.saveAnnouncements(it) }
    }

    suspend fun queueGrievance(payload: CreateGrievancePayload) = queue("GRIEVANCE", payload)
    suspend fun queueLeave(payload: LeavePayload) = queue("LEAVE", payload)

    suspend fun addComment(id: String, message: String) {
        val payload = CommentPayload(message)
        try { api.comment(id, payload) } catch (error: IOException) { queue("COMMENT:$id", payload) }
    }

    suspend fun queueRoomChange(payload: RoomChangePayload) = queue("ROOM_CHANGE", payload)

    suspend fun syncPending() {
        for (action in dao.pendingActions()) {
            try {
                when {
                    action.kind == "GRIEVANCE" -> api.createGrievance(gson.fromJson(action.payloadJson, CreateGrievancePayload::class.java))
                    action.kind == "LEAVE" -> api.createLeaveRequest(gson.fromJson(action.payloadJson, LeavePayload::class.java))
                    action.kind == "ROOM_CHANGE" -> api.requestRoomChange(gson.fromJson(action.payloadJson, RoomChangePayload::class.java))
                    action.kind.startsWith("COMMENT:") -> api.comment(action.kind.substringAfter(':'), gson.fromJson(action.payloadJson, CommentPayload::class.java))
                    else -> Unit
                }
                dao.removeAction(action.id)
            } catch (_: IOException) {
                throw IOException("Waiting for connection")
            }
        }
        refreshDashboard()
    }

    suspend fun uploadPhoto(grievanceId: String, uri: Uri) {
        val file = context.cacheDir.resolve("grievance-${UUID.randomUUID()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use(input::copyTo) }
        val body = okhttp3.MultipartBody.Part.createFormData(
            "file", file.name, file.asRequestBody("image/jpeg".toMediaType())
        )
        try { api.uploadAttachment(grievanceId, body) } finally { file.delete() }
    }

    private suspend fun queue(kind: String, value: Any) {
        dao.enqueue(PendingAction(UUID.randomUUID().toString(), kind, gson.toJson(value)))
        val request = OneTimeWorkRequestBuilder<HostelSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("hostelfix-sync", ExistingWorkPolicy.KEEP, request)
    }
}

private fun GrievanceDto.toCache() = GrievanceCache(id, reference, category, description, building, room, priority, status, createdAt)

class HostelSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val app = applicationContext as HostelFixApplicationAccess
        app.repository().syncPending()
        Result.success()
    } catch (_: IOException) { Result.retry() } catch (_: Exception) { Result.failure() }
}

interface HostelFixApplicationAccess { fun repository(): HostelRepository }
