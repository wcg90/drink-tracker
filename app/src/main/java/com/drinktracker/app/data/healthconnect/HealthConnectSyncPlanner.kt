package com.drinktracker.app.data.healthconnect

import java.time.LocalDate

sealed interface HealthConnectSyncOperation {
    data object NoOp : HealthConnectSyncOperation

    data class UpsertAndPrune(
        val date: LocalDate,
        val upsertClientRecordIds: List<String>,
        val deleteClientRecordIds: List<String>,
        val clientRecordVersion: Long,
        val replaceExistingDay: Boolean = false,
    ) : HealthConnectSyncOperation

    data class DeleteDay(
        val date: LocalDate,
        val deleteClientRecordIds: List<String>,
    ) : HealthConnectSyncOperation
}

object HealthConnectSyncPlanner {

    fun clientRecordId(date: LocalDate, index: Int): String = "drink-tracker-$date-$index"

    fun plan(
        date: LocalDate,
        previousActual: Int?,
        newActual: Int?,
        updatedAt: Long,
        syncEnabled: Boolean,
        hasPermission: Boolean,
        replaceExistingDay: Boolean = false,
    ): HealthConnectSyncOperation {
        if (!syncEnabled || !hasPermission) {
            return HealthConnectSyncOperation.NoOp
        }

        if (newActual != null && newActual > 0) {
            val upsertIds = (1..newActual).map { index -> clientRecordId(date, index) }
            val pruneIds = if (!replaceExistingDay && previousActual != null && previousActual > newActual) {
                ((newActual + 1)..previousActual).map { index -> clientRecordId(date, index) }
            } else {
                emptyList()
            }
            return HealthConnectSyncOperation.UpsertAndPrune(
                date = date,
                upsertClientRecordIds = upsertIds,
                deleteClientRecordIds = pruneIds,
                clientRecordVersion = updatedAt,
                replaceExistingDay = replaceExistingDay,
            )
        }

        val deleteCount = maxOf(previousActual ?: 0, 1)
        return HealthConnectSyncOperation.DeleteDay(
            date = date,
            deleteClientRecordIds = (1..deleteCount).map { index -> clientRecordId(date, index) },
        )
    }
}
