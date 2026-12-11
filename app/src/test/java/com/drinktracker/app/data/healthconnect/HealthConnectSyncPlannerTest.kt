package com.drinktracker.app.data.healthconnect

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HealthConnectSyncPlannerTest {

    private val date = LocalDate.of(2026, 11, 27)

    @Test
    fun `plan returns NoOp when sync disabled or permission missing`() {
        assertEquals(
            HealthConnectSyncOperation.NoOp,
            HealthConnectSyncPlanner.plan(
                date = date,
                previousActual = 1,
                newActual = 2,
                updatedAt = 100L,
                syncEnabled = false,
                hasPermission = true,
            ),
        )
        assertEquals(
            HealthConnectSyncOperation.NoOp,
            HealthConnectSyncPlanner.plan(
                date = date,
                previousActual = 1,
                newActual = 2,
                updatedAt = 100L,
                syncEnabled = true,
                hasPermission = false,
            ),
        )
    }

    @Test
    fun `plan upserts deterministic indexed ids when actualDrinks is positive`() {
        val op = HealthConnectSyncPlanner.plan(
            date = date,
            previousActual = null,
            newActual = 3,
            updatedAt = 12345L,
            syncEnabled = true,
            hasPermission = true,
        )

        assertEquals(
            HealthConnectSyncOperation.UpsertAndPrune(
                date = date,
                upsertClientRecordIds = listOf(
                    "drink-tracker-2026-11-27-1",
                    "drink-tracker-2026-11-27-2",
                    "drink-tracker-2026-11-27-3",
                ),
                deleteClientRecordIds = emptyList(),
                clientRecordVersion = 12345L,
            ),
            op,
        )
    }

    @Test
    fun `plan prunes removed trailing ids when actualDrinks decreases`() {
        val op = HealthConnectSyncPlanner.plan(
            date = date,
            previousActual = 4,
            newActual = 2,
            updatedAt = 999L,
            syncEnabled = true,
            hasPermission = true,
        )

        assertEquals(
            HealthConnectSyncOperation.UpsertAndPrune(
                date = date,
                upsertClientRecordIds = listOf(
                    "drink-tracker-2026-11-27-1",
                    "drink-tracker-2026-11-27-2",
                ),
                deleteClientRecordIds = listOf(
                    "drink-tracker-2026-11-27-3",
                    "drink-tracker-2026-11-27-4",
                ),
                clientRecordVersion = 999L,
            ),
            op,
        )
    }

    @Test
    fun `plan deletes day records when actualDrinks is zero or null`() {
        assertEquals(
            HealthConnectSyncOperation.DeleteDay(
                date = date,
                deleteClientRecordIds = listOf(
                    "drink-tracker-2026-11-27-1",
                    "drink-tracker-2026-11-27-2",
                ),
            ),
            HealthConnectSyncPlanner.plan(
                date = date,
                previousActual = 2,
                newActual = 0,
                updatedAt = 500L,
                syncEnabled = true,
                hasPermission = true,
            ),
        )

        assertEquals(
            HealthConnectSyncOperation.DeleteDay(
                date = date,
                deleteClientRecordIds = listOf("drink-tracker-2026-11-27-1"),
            ),
            HealthConnectSyncPlanner.plan(
                date = date,
                previousActual = null,
                newActual = null,
                updatedAt = 501L,
                syncEnabled = true,
                hasPermission = true,
            ),
        )
    }

    @Test
    fun `plan sets replaceExistingDay flag for bulk sync without trailing id list`() {
        val op = HealthConnectSyncPlanner.plan(
            date = date,
            previousActual = 4,
            newActual = 2,
            updatedAt = 777L,
            syncEnabled = true,
            hasPermission = true,
            replaceExistingDay = true,
        )

        assertEquals(
            HealthConnectSyncOperation.UpsertAndPrune(
                date = date,
                upsertClientRecordIds = listOf(
                    "drink-tracker-2026-11-27-1",
                    "drink-tracker-2026-11-27-2",
                ),
                deleteClientRecordIds = emptyList(),
                clientRecordVersion = 777L,
                replaceExistingDay = true,
            ),
            op,
        )
    }
}
