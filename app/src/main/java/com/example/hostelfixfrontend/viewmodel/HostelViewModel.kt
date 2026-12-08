package com.example.hostelfixfrontend.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hostelfixfrontend.HostelFixApplication
import com.example.hostelfixfrontend.data.api.*
import com.example.hostelfixfrontend.data.local.*
import com.example.hostelfixfrontend.data.repository.HostelRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HostelUiState(
    val restoring: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val profile: ProfileDto? = null,
    val adminUsers: List<AdminUserDto> = emptyList(),
    val staffAssignees: List<StaffAssigneeDto> = emptyList(),
    val grievances: List<GrievanceCache> = emptyList(),
    val categories: List<ServiceCategoryDto> = emptyList(),
    val announcements: List<AnnouncementCache> = emptyList(),
    val notifications: List<NotificationDto> = emptyList(),
    val leaves: List<LeaveRequestDto> = emptyList(),
    val room: MyRoomDto? = null,
    val roomChanges: List<RoomChangeDto> = emptyList(),
    val rooms: List<RoomDto> = emptyList(),
    val contacts: List<HostelContactDto> = emptyList(),
    val faqs: List<HelpArticleDto> = emptyList(),
    val staff: StaffSummaryDto? = null,
    val selected: GrievanceDto? = null,
    val timeline: List<GrievanceEventDto> = emptyList(),
    val queued: Int = 0,
    val locationPin: String? = null
)

class HostelViewModel(application: Application, private val repository: HostelRepository) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(HostelUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch { repository.grievances.collect { rows -> _state.update { it.copy(grievances = rows) } } }
        viewModelScope.launch { repository.services.collect { rows -> _state.update { it.copy(categories = rows.map { c -> ServiceCategoryDto(c.id, c.name, c.description) }) } } }
        viewModelScope.launch { repository.announcements.collect { rows -> _state.update { it.copy(announcements = rows) } } }
        viewModelScope.launch { repository.queuedCount.collect { count -> _state.update { it.copy(queued = count) } } }
        restoreSession()
    }

    fun restoreSession() = viewModelScope.launch {
        try {
            val profile = repository.restoreProfile()
            _state.update { it.copy(restoring = false, profile = profile) }
            if (profile != null) refresh()
        } catch (_: Exception) {
            runCatching { repository.signOut() }
            _state.update { it.copy(restoring = false, profile = null) }
        }
    }

    fun signIn(email: String, password: String) = runBusy { _state.update { it.copy(profile = repository.signIn(email, password), message = null) }; refresh() }
    fun acceptOidcToken(token: String) = runBusy { _state.update { it.copy(profile = repository.acceptOidcAccessToken(token), message = null) }; refresh() }
    fun signOut() = viewModelScope.launch { repository.signOut(); _state.value = HostelUiState(restoring = false) }

    fun requestPasswordReset(email: String) = runBusy {
        repository.api.requestPasswordReset(mapOf("email" to email.trim()))
        _state.update { it.copy(message = "If that account exists, reset instructions are on their way.") }
    }
    fun confirmPasswordReset(token: String, newPassword: String) = runBusy {
        repository.api.confirmPasswordReset(mapOf("token" to token.trim(), "newPassword" to newPassword))
        _state.update { it.copy(message = "Password updated. Sign in with your new password.") }
    }

    fun refresh() = viewModelScope.launch {
        repository.refreshDashboard()
        val profile = runCatching { repository.api.me() }.getOrNull()
        _state.update { it.copy(profile = profile ?: it.profile) }
        viewModelScope.launch { runCatching { _state.update { it.copy(notifications = repository.api.notifications()) } } }
    }

    fun loadServices() = viewModelScope.launch {
        runCatching { repository.api.services().also { /* Room flow updates on refresh below */ } }
        repository.refreshDashboard()
    }

    fun loadRequests() = viewModelScope.launch {
        runCatching {
            val page = repository.api.grievances()
            _state.update { it.copy(grievances = page.content.map { g -> GrievanceCache(g.id, g.reference, g.category, g.description, g.building, g.room, g.priority, g.status, g.createdAt) }) }
        }.onFailure(::showError)
    }

    fun openGrievance(id: String) = runBusy {
        val detail = repository.api.grievance(id)
        val timeline = repository.api.timeline(id)
        _state.update { it.copy(selected = detail, timeline = timeline) }
    }

    fun createGrievance(category: String, description: String, building: String, room: String, priority: String, photo: Uri?) = runBusy {
        val pin = _state.value.locationPin?.let { "\n\nLocation pin: $it" }.orEmpty()
        val payload = CreateGrievancePayload(category, description.trim() + pin, building.trim(), room.trim(), priority)
        val created = try { repository.api.createGrievance(payload) } catch (error: java.io.IOException) { null }
        if (created == null) {
            repository.queueGrievance(payload)
            _state.update { it.copy(message = "Saved for sync. We’ll send this report when you’re back online.", locationPin = null) }
        } else {
            if (photo != null) runCatching { repository.uploadPhoto(created.id, photo) }
            repository.refreshDashboard()
            _state.update { it.copy(message = "Report ${created.reference} submitted.", locationPin = null) }
        }
    }

    fun comment(id: String, message: String) = runBusy { repository.addComment(id, message); openGrievance(id); _state.update { it.copy(message = "Update added") } }
    fun staffNote(id: String, message: String) = runBusy { repository.api.comment(id, CommentPayload(message, true)); openGrievance(id); _state.update { it.copy(message = "Private note added") } }
    fun reopen(id: String, reason: String) = runBusy { repository.api.reopen(id, ReopenPayload(reason)); openGrievance(id); _state.update { it.copy(message = "Request reopened") } }
    fun feedback(id: String, rating: Int, comment: String) = runBusy { repository.api.feedback(id, FeedbackPayload(rating, comment.ifBlank { null })); _state.update { it.copy(message = "Thanks for your feedback") } }
    fun staffUpdate(id: String, status: String, resolution: String = "", assignedTo: String? = null, completionPin: String? = null) = runBusy {
        repository.api.updateGrievance(id, GrievanceUpdatePayload(status, assignedTo = assignedTo, resolution = resolution.ifBlank { null }, reason = resolution.ifBlank { null }, completionPin = completionPin?.takeIf { it.isNotBlank() }))
        openGrievance(id); loadRequests(); _state.update { it.copy(message = "Request updated") }
    }

    fun loadLeave() = viewModelScope.launch { runCatching { _state.update { it.copy(leaves = repository.api.leaveRequests()) } }.onFailure(::showError) }
    fun createLeave(departureAt: String, returnAt: String, destination: String, reason: String) = runBusy {
        val payload = LeavePayload(departureAt, returnAt, destination, reason)
        val online = try { repository.api.createLeaveRequest(payload); true } catch (error: java.io.IOException) { false }
        if (!online) repository.queueLeave(payload)
        loadLeave(); _state.update { it.copy(message = if (online) "Leave request submitted" else "Saved for sync when you’re online") }
    }

    fun loadRoom() = viewModelScope.launch {
        runCatching {
            val rooms = repository.api.myRoom()
            val changes = repository.api.roomChanges()
            _state.update { it.copy(room = rooms.firstOrNull(), roomChanges = changes) }
        }.onFailure(::showError)
    }
    fun requestRoomChange(reason: String, preference: String) = runBusy {
        val payload = RoomChangePayload(reason, preference.ifBlank { null })
        val ok = try { repository.api.requestRoomChange(payload); true } catch (error: java.io.IOException) { false }
        if (!ok) repository.queueRoomChange(payload)
        loadRoom(); _state.update { it.copy(message = if (ok) "Room-change request submitted" else "Saved for sync when you’re online") }
    }

    fun loadHelp() = viewModelScope.launch {
        runCatching {
            val contacts = repository.api.contacts(); val faqs = repository.api.faqs()
            _state.update { it.copy(contacts = contacts, faqs = faqs) }
        }.onFailure(::showError)
    }
    fun loadNotifications() = viewModelScope.launch { runCatching { _state.update { it.copy(notifications = repository.api.notifications()) } }.onFailure(::showError) }
    fun markRead(id: String) = viewModelScope.launch { runCatching { repository.api.markNotificationRead(id); loadNotifications() } }
    fun loadStaff() = viewModelScope.launch {
        runCatching {
            val summary = repository.api.staffDashboard()
            val rooms = if (_state.value.profile?.role in listOf("ADMIN", "WARDEN")) repository.api.rooms() else emptyList()
            val assignees = if (_state.value.profile?.role in listOf("ADMIN", "WARDEN")) repository.api.staffAssignees() else emptyList()
            _state.update { it.copy(staff = summary, rooms = rooms, staffAssignees = assignees) }
        }.onFailure(::showError)
    }
    fun loadAdminUsers() = viewModelScope.launch { runCatching { _state.update { it.copy(adminUsers = repository.api.adminUsers()) } }.onFailure(::showError) }
    fun createAdminUser(name: String, email: String, password: String, role: String) = runBusy { repository.api.createAdminUser(mapOf("fullName" to name, "email" to email, "temporaryPassword" to password, "role" to role)); loadAdminUsers(); _state.update { it.copy(message = "Account created") } }
    fun setUserActive(id: String, active: Boolean) = runBusy { repository.api.updateAdminUser(id, AdminUserUpdatePayload(active = active)); loadAdminUsers() }
    fun createService(name: String, description: String) = runBusy { repository.api.createService(ServiceCategoryPayload(name, description)); loadServices(); _state.update { it.copy(message = "Service added") } }
    fun setServiceActive(id: String, active: Boolean) = runBusy { val service = _state.value.categories.firstOrNull { it.id == id } ?: return@runBusy; repository.api.updateService(id, ServiceCategoryPayload(service.name, service.description, active)); loadServices() }
    fun createAnnouncement(title: String, body: String) = runBusy { repository.api.createAnnouncement(mapOf("title" to title, "body" to body, "publishAt" to null, "expiresAt" to null)); refresh(); _state.update { it.copy(message = "Announcement published") } }
    fun createRoom(building: String, roomNumber: String, capacity: Int) = runBusy { repository.api.createRoom(RoomCreatePayload(building, roomNumber, capacity)); loadStaff(); _state.update { it.copy(message = "Room added") } }
    fun allocateBed(residentId: String, roomId: String, bedNumber: Int) = runBusy { repository.api.allocateBed(BedAssignmentPayload(residentId, roomId, bedNumber)); loadStaff(); _state.update { it.copy(message = "Bed assigned") } }
    fun decideLeave(id: String, status: String, reason: String) = runBusy { repository.api.decideLeave(id, mapOf("status" to status, "reason" to reason)); loadLeave() }
    fun decideRoomChange(id: String, decision: RoomChangeDecision) = runBusy { repository.api.decideRoomChange(id, decision); loadRoom() }
    fun setLocationPin(value: String?) { _state.update { it.copy(locationPin = value) } }
    fun refreshCurrentLocation(location: com.example.hostelfixfrontend.location.CampusLocation) = viewModelScope.launch {
        val point = location.currentCoordinates()
        if (point != null) _state.update { it.copy(locationPin = point, message = "Current location pinned") }
        else _state.update { it.copy(error = "Could not get your location. You can tap the map to place a pin.") }
    }
    fun clearMessage() { _state.update { it.copy(message = null, error = null) } }
    fun registerDevice(token: String) = viewModelScope.launch { runCatching { repository.api.registerDevice(DevicePayload(token)) } }

    private fun runBusy(block: suspend () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = true, error = null, message = null) }
        try { block() } catch (error: Exception) { showError(error) }
        finally { _state.update { it.copy(busy = false) } }
    }
    private fun showError(error: Throwable) { _state.update { it.copy(error = error.message?.take(180) ?: "Something went wrong. Try again.") } }

    class Factory(private val application: Application, private val repository: HostelRepository) : androidx.lifecycle.ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
            HostelViewModel(application, repository) as T
    }
}
