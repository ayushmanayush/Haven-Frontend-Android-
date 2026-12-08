package com.example.hostelfixfrontend.data.api

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.*

interface HostelApi {
    @POST("api/v1/auth/login") suspend fun login(@Body body: AuthPayload): TokenResponse
    @POST("api/v1/auth/refresh") suspend fun refresh(@Body body: RefreshPayload): TokenResponse
    @POST("api/v1/auth/logout") suspend fun logout(@Body body: RefreshPayload): Response<Unit>
    @POST("api/v1/auth/password-reset/request") suspend fun requestPasswordReset(@Body body: Map<String, String>): Map<String, String>
    @POST("api/v1/auth/password-reset/confirm") suspend fun confirmPasswordReset(@Body body: Map<String, String>): Map<String, String>
    @GET("api/v1/me") suspend fun me(): ProfileDto
    @GET("api/v1/admin/users") suspend fun adminUsers(): List<AdminUserDto>
    @GET("api/v1/staff/assignees") suspend fun staffAssignees(): List<StaffAssigneeDto>
    @POST("api/v1/admin/users") suspend fun createAdminUser(@Body body: Map<String, String>): AdminUserDto
    @PATCH("api/v1/admin/users/{id}") suspend fun updateAdminUser(@Path("id") id: String, @Body body: AdminUserUpdatePayload): AdminUserDto

    @GET("api/v1/services") suspend fun services(): List<ServiceCategoryDto>
    @POST("api/v1/services") suspend fun createService(@Body body: ServiceCategoryPayload): ServiceCategoryDto
    @PATCH("api/v1/services/{id}") suspend fun updateService(@Path("id") id: String, @Body body: ServiceCategoryPayload): ServiceCategoryDto
    @GET("api/v1/grievances") suspend fun grievances(@Query("page") page: Int = 0, @Query("size") size: Int = 50): PageDto<GrievanceDto>
    @POST("api/v1/grievances") suspend fun createGrievance(@Body body: CreateGrievancePayload): GrievanceDto
    @PATCH("api/v1/grievances/{id}") suspend fun updateGrievance(@Path("id") id: String, @Body body: GrievanceUpdatePayload): GrievanceDto
    @GET("api/v1/grievances/{id}") suspend fun grievance(@Path("id") id: String): GrievanceDto
    @GET("api/v1/grievances/{id}/timeline") suspend fun timeline(@Path("id") id: String): List<GrievanceEventDto>
    @POST("api/v1/grievances/{id}/comments") suspend fun comment(@Path("id") id: String, @Body body: CommentPayload): GrievanceEventDto
    @POST("api/v1/grievances/{id}/feedback") suspend fun feedback(@Path("id") id: String, @Body body: FeedbackPayload): Map<String, Any>
    @POST("api/v1/grievances/{id}/reopen") suspend fun reopen(@Path("id") id: String, @Body body: ReopenPayload): GrievanceDto
    @Multipart @POST("api/v1/grievances/{id}/attachments") suspend fun uploadAttachment(@Path("id") id: String, @Part file: MultipartBody.Part): Map<String, Any>
    @GET("api/v1/grievances/attachments/{attachmentId}") suspend fun downloadAttachment(@Path("attachmentId") id: String): okhttp3.ResponseBody

    @GET("api/v1/leave-requests") suspend fun leaveRequests(): List<LeaveRequestDto>
    @POST("api/v1/leave-requests") suspend fun createLeaveRequest(@Body body: LeavePayload): LeaveRequestDto
    @PATCH("api/v1/leave-requests/{id}/decision") suspend fun decideLeave(@Path("id") id: String, @Body body: Map<String, String>): LeaveRequestDto

    @GET("api/v1/me/room-assignment") suspend fun myRoom(): List<MyRoomDto>
    @POST("api/v1/room-change-requests") suspend fun requestRoomChange(@Body body: RoomChangePayload): RoomChangeDto
    @GET("api/v1/room-change-requests") suspend fun roomChanges(): List<RoomChangeDto>
    @GET("api/v1/staff/rooms") suspend fun rooms(): List<RoomDto>
    @POST("api/v1/staff/rooms") suspend fun createRoom(@Body body: RoomCreatePayload): okhttp3.ResponseBody
    @PATCH("api/v1/staff/rooms/{id}") suspend fun updateRoom(@Path("id") id: String, @Body body: RoomUpdatePayload): RoomDto
    @POST("api/v1/staff/room-assignments") suspend fun allocateBed(@Body body: BedAssignmentPayload): okhttp3.ResponseBody
    @PATCH("api/v1/room-change-requests/{id}/decision") suspend fun decideRoomChange(@Path("id") id: String, @Body body: RoomChangeDecision): RoomChangeDto
    @GET("api/v1/staff/dashboard") suspend fun staffDashboard(): StaffSummaryDto

    @GET("api/v1/announcements") suspend fun announcements(): List<AnnouncementDto>
    @POST("api/v1/announcements") suspend fun createAnnouncement(@Body body: Map<String, String?>): AnnouncementDto
    @GET("api/v1/help/contacts") suspend fun contacts(): List<HostelContactDto>
    @GET("api/v1/help/faqs") suspend fun faqs(): List<HelpArticleDto>
    @GET("api/v1/notifications") suspend fun notifications(): List<NotificationDto>
    @PATCH("api/v1/notifications/{id}/read") suspend fun markNotificationRead(@Path("id") id: String): NotificationDto
    @POST("api/v1/notifications/devices") suspend fun registerDevice(@Body body: DevicePayload): DeviceResponse
    @DELETE("api/v1/notifications/devices/{id}") suspend fun removeDevice(@Path("id") id: String): Response<Unit>
}
