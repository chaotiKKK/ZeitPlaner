package de.zeitplaner.app.reminders

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import de.zeitplaner.app.data.local.TaskEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registers opt-in geofences ("remind me when I arrive at this place") with Play Services.
 * Without fine-location permission or with missing Play Services, calls fail silently.
 */
@Singleton
class GeofenceManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val client: GeofencingClient by lazy { LocationServices.getGeofencingClient(context) }

    fun syncTask(taskId: Long, enabled: Boolean, lat: Double?, lng: Double?, radiusMeters: Int?) {
        if (!enabled || lat == null || lng == null) {
            removeTask(taskId)
            return
        }
        if (!hasFineLocationPermission()) return
        val geofence = Geofence.Builder()
            .setRequestId(requestId(taskId))
            .setCircularRegion(lat, lng, (radiusMeters ?: DEFAULT_RADIUS_METERS).coerceIn(MIN_RADIUS_METERS, MAX_RADIUS_METERS).toFloat())
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
            .build()
        val request = GeofencingRequest.Builder()
            // No initial trigger: saving a task must not immediately fire the geofence.
            .setInitialTrigger(0)
            .addGeofence(geofence)
            .build()
        try {
            client.addGeofences(request, geofencePendingIntent())
        } catch (_: SecurityException) {
            // Permission missing or revoked.
        } catch (_: Throwable) {
            // Play Services unavailable.
        }
    }

    fun removeTask(taskId: Long) {
        try {
            client.removeGeofences(listOf(requestId(taskId)))
        } catch (_: Throwable) {
            // Nothing to remove.
        }
    }

    /** Re-registers all active task geofences, e.g. after reboot or a newly granted permission. */
    fun resync(tasks: List<TaskEntity>) {
        if (!hasFineLocationPermission()) return
        try {
            client.removeGeofences(geofencePendingIntent())
        } catch (_: Throwable) {
            // ignore
        }
        if (tasks.isEmpty()) return
        val geofences = tasks.mapNotNull { task ->
            val lat = task.geofenceLat ?: return@mapNotNull null
            val lng = task.geofenceLng ?: return@mapNotNull null
            Geofence.Builder()
                .setRequestId(requestId(task.id))
                .setCircularRegion(lat, lng, (task.geofenceRadiusM ?: DEFAULT_RADIUS_METERS).coerceIn(MIN_RADIUS_METERS, MAX_RADIUS_METERS).toFloat())
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
                .build()
        }
        if (geofences.isEmpty()) return
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(0)
            .addGeofences(geofences)
            .build()
        try {
            client.addGeofences(request, geofencePendingIntent())
        } catch (_: SecurityException) {
            // ignore
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun geofencePendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java).setAction(ACTION_GEOFENCE)
        return PendingIntent.getBroadcast(
            context,
            GEOFENCE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    companion object {
        const val ACTION_GEOFENCE = "de.zeitplaner.app.action.GEOFENCE"
        const val REQUEST_ID_PREFIX = "zeitplaner-task-"
        const val MIN_RADIUS_METERS = 50
        const val MAX_RADIUS_METERS = 5000
        const val DEFAULT_RADIUS_METERS = 200
        private const val GEOFENCE_REQUEST_CODE = 4711

        fun requestId(taskId: Long): String = "$REQUEST_ID_PREFIX$taskId"

        fun parseTaskId(requestId: String?): Long? =
            requestId?.removePrefix(REQUEST_ID_PREFIX)?.toLongOrNull()
    }
}
