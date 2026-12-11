package com.akshar.healthapp

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period

data class DaySteps(val date: LocalDate, val steps: Long)

/** When the newest step record for today ends, and which app wrote it. */
data class LatestSteps(val endTime: Instant, val source: String)

/** Reads step counts from Health Connect. Android 14+ phones count steps themselves. */
class StepsRepository(private val context: Context) {

    val permissions = setOf(HealthPermission.getReadPermission(StepsRecord::class))

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context)

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    /** Background access lets the home-screen widget update by itself. Asked for along with steps. */
    val requested = permissions + HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    suspend fun granted(): Set<String> = client.permissionController.getGrantedPermissions()

    suspend fun hasPermissions(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(permissions)

    suspend fun stepsToday(): Long {
        val start = LocalDate.now().atStartOfDay()
        val response = client.aggregate(
            AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, LocalDateTime.now()),
            )
        )
        return response[StepsRecord.COUNT_TOTAL] ?: 0L
    }

    /** Totals for each of the last [days] days, oldest first, including today. */
    suspend fun lastDays(days: Int = 7): List<DaySteps> {
        val firstDay = LocalDate.now().minusDays((days - 1).toLong())
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(
                    firstDay.atStartOfDay(),
                    LocalDate.now().plusDays(1).atStartOfDay(),
                ),
                timeRangeSlicer = Period.ofDays(1),
            )
        )
        val byDay = response.associate {
            it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L)
        }
        return (0 until days).map { i ->
            val d = firstDay.plusDays(i.toLong())
            DaySteps(d, byDay[d] ?: 0L)
        }
    }

    /** The most recent step record today, so the app can show how fresh the data is. */
    suspend fun latestToday(): LatestSteps? {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = StepsRecord::class,
                timeRangeFilter = TimeRangeFilter.between(LocalDate.now().atStartOfDay(), LocalDateTime.now()),
                ascendingOrder = false,
                pageSize = 50,
            )
        )
        val latest = response.records.maxByOrNull { it.endTime } ?: return null
        return LatestSteps(latest.endTime, sourceName(latest.metadata.dataOrigin.packageName))
    }

    private fun sourceName(pkg: String): String = when (pkg) {
        "com.sec.android.app.shealth" -> "Samsung Health"
        "com.google.android.apps.fitness" -> "Google Fit"
        "com.google.android.apps.healthdata", "android", "com.android.healthconnect.controller" -> "your phone"
        else -> pkg
    }
}

sealed interface StepsState {
    data object Loading : StepsState
    data object Unavailable : StepsState
    data object NeedsUpdate : StepsState
    data object NeedsPermission : StepsState
    data class Ready(
        val today: Long,
        val week: List<DaySteps>,
        val month: List<DaySteps>,
        val latest: LatestSteps?,
        val checkedAt: Instant,
    ) : StepsState
    data class Error(val message: String) : StepsState
}

/** Holds the latest step numbers for every screen. */
class StepsModel(private val repo: StepsRepository) {
    private val _state = kotlinx.coroutines.flow.MutableStateFlow<StepsState>(StepsState.Loading)
    val state: kotlinx.coroutines.flow.StateFlow<StepsState> = _state
    val permissions get() = repo.requested

    /** Daily totals for the last [n] days, or null if steps can't be read. */
    suspend fun days(n: Int): List<DaySteps>? = try {
        if (repo.sdkStatus() != HealthConnectClient.SDK_AVAILABLE || !repo.hasPermissions()) null else repo.lastDays(n)
    } catch (e: Exception) { null }

    /** Today's steps without the app open, only if background access was granted. */
    suspend fun todayInBackground(): Long? {
        if (repo.sdkStatus() != HealthConnectClient.SDK_AVAILABLE) return null
        val granted = repo.granted()
        if (!granted.containsAll(repo.permissions) || HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND !in granted) return null
        return repo.stepsToday()
    }

    suspend fun refresh() {
        _state.value = when (repo.sdkStatus()) {
            HealthConnectClient.SDK_UNAVAILABLE -> StepsState.Unavailable
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> StepsState.NeedsUpdate
            else -> try {
                if (!repo.hasPermissions()) StepsState.NeedsPermission
                else {
                    val month = repo.lastDays(30)
                    val today = repo.stepsToday()
                    HealthApp.app.prefs.update { it.copy(lastSteps = today.toInt(), lastStepsDate = LocalDate.now().toString()) }
                    StepsState.Ready(today, month.takeLast(7), month, repo.latestToday(), Instant.now())
                }
            } catch (e: Exception) {
                StepsState.Error(e.message ?: "Something went wrong")
            }
        }
    }
}
