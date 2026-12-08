package com.example.hostelfixfrontend.location

import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await

class CampusLocation(context: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)
    suspend fun currentCoordinates(): String? = runCatching {
        val token = CancellationTokenSource()
        val result = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, token.token).await()
        result?.let { "${it.latitude},${it.longitude}" }
    }.getOrNull()
}
