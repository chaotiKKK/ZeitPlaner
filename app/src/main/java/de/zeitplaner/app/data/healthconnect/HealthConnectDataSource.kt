package de.zeitplaner.app.data.healthconnect

import android.content.Context
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.feature.ExperimentalFeatureAvailabilityApi
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

data class HealthConnectStatus(
    val availability: HealthConnectAvailability = HealthConnectAvailability.UNAVAILABLE,
    val readGranted: Boolean = false,
    val backgroundSupported: Boolean = false,
    val backgroundGranted: Boolean = false,
)

data class HealthGlucoseRecord(
    val externalId: String,
    val timestamp: Long,
    val valueMgDl: Double,
)

/**
 * Thin on-device bridge to Android Health Connect. Only reads blood glucose records that other
 * sensor/apps have written to Health Connect; ZeitPlaner does not talk to sensors via Bluetooth
 * and does not send data anywhere.
 */
@Singleton
class HealthConnectDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun readPermission(): String = HealthPermission.getReadPermission(BloodGlucoseRecord::class)

    fun backgroundPermission(): String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    fun availability(): HealthConnectAvailability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return HealthConnectAvailability.UNAVAILABLE
        return runCatching { HealthConnectClient.getSdkStatus(context) }.fold(
            onSuccess = { code ->
                when (code) {
                    HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
                    else -> HealthConnectAvailability.UNAVAILABLE
                }
            },
            onFailure = { HealthConnectAvailability.UNAVAILABLE },
        )
    }

    @OptIn(ExperimentalFeatureAvailabilityApi::class)
    @Suppress("RestrictedApi")
    suspend fun status(): HealthConnectStatus {
        val availability = availability()
        if (availability != HealthConnectAvailability.AVAILABLE) {
            return HealthConnectStatus(availability = availability)
        }
        val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
            ?: return HealthConnectStatus(availability = HealthConnectAvailability.UNAVAILABLE)
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        val backgroundSupported = runCatching {
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_HEALTH_DATA_BACKGROUND_READ) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
        return HealthConnectStatus(
            availability = HealthConnectAvailability.AVAILABLE,
            readGranted = readPermission() in granted,
            backgroundSupported = backgroundSupported,
            backgroundGranted = backgroundPermission() in granted,
        )
    }

    /**
     * Reads all blood glucose records in [start, end] with pagination. The caller must hold the
     * read permission and stay inside Health Connect's allowed history window (30 days).
     */
    suspend fun readBloodGlucose(start: Instant, end: Instant): List<HealthGlucoseRecord> {
        val client = HealthConnectClient.getOrCreate(context)
        val result = mutableListOf<HealthGlucoseRecord>()
        var pageToken: String? = null
        var pages = 0
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = BloodGlucoseRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    ascendingOrder = true,
                    pageSize = 1000,
                    pageToken = pageToken,
                ),
            )
            response.records.forEach { record ->
                val mgDl = record.level.inMilligramsPerDeciliter
                if (mgDl.isFinite() && mgDl in MIN_MG_DL..MAX_MG_DL) {
                    val stableId = record.metadata.id.ifBlank {
                        "fallback:${record.time.toEpochMilli()}:${mgDl.roundToLong()}"
                    }
                    result += HealthGlucoseRecord(
                        externalId = "hc:$stableId",
                        timestamp = record.time.toEpochMilli(),
                        valueMgDl = mgDl,
                    )
                }
            }
            pageToken = response.pageToken
            pages++
        } while (!pageToken.isNullOrEmpty() && pages < MAX_PAGES)
        return result
    }

    companion object {
        private const val MIN_MG_DL = 20.0
        private const val MAX_MG_DL = 600.0
        private const val MAX_PAGES = 30
    }
}
