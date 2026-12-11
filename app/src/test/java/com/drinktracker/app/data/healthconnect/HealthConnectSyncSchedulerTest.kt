package com.drinktracker.app.data.healthconnect

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HealthConnectSyncSchedulerTest {

    private class FakePendingStore : PendingHealthConnectSyncStore {
        private val map = linkedMapOf<LocalDate, PendingHealthConnectSyncEntry>()

        override fun recordChange(date: LocalDate, previousActual: Int?, changedAt: Long) {
            val existing = map[date]
            val mergedPrev = HealthConnectSyncPolicy.mergePreviousActual(
                existingMax = existing?.maxPreviousActual,
                newPrevious = previousActual,
            )
            val effectiveChangedAt = maxOf(existing?.lastChangedAt ?: Long.MIN_VALUE, changedAt)
            map[date] = PendingHealthConnectSyncEntry(
                date = date,
                maxPreviousActual = mergedPrev,
                lastChangedAt = effectiveChangedAt,
            )
        }

        override fun getAll(): List<PendingHealthConnectSyncEntry> {
            return map.values.sortedBy { it.date }
        }

        override fun removeIfUnchanged(date: LocalDate, expectedLastChangedAt: Long) {
            val existing = map[date] ?: return
            if (existing.lastChangedAt == expectedLastChangedAt) {
                map.remove(date)
            }
        }

        override fun clear() {
            map.clear()
        }
    }

    private class FakeWorkEnqueuer : HealthConnectWorkEnqueuer {
        val enqueuedCalls = mutableListOf<Pair<String, Long>>()
        val cancelledNames = mutableListOf<String>()

        override fun enqueueDebounced(uniqueWorkName: String, delayMinutes: Long) {
            enqueuedCalls.add(uniqueWorkName to delayMinutes)
        }

        override fun cancel(uniqueWorkName: String) {
            cancelledNames.add(uniqueWorkName)
        }
    }

    @Test
    fun `scheduleDebouncedSync enqueues unique work with 3-minute delay when eligible`() = runBlocking {
        val store = FakePendingStore()
        val enqueuer = FakeWorkEnqueuer()
        val scheduler = HealthConnectSyncScheduler(
            isEligible = { true },
            pendingStore = store,
            workEnqueuer = enqueuer,
        )
        val date = LocalDate.of(2026, 12, 6)

        val scheduled = scheduler.scheduleDebouncedSync(date = date, previousActual = 1, updatedAt = 100L)

        assertTrue(scheduled)
        assertEquals(
            listOf(HealthConnectSyncPolicy.UNIQUE_WORK_NAME to HealthConnectSyncPolicy.DEBOUNCE_DELAY_MINUTES),
            enqueuer.enqueuedCalls,
        )
        assertEquals(
            listOf(PendingHealthConnectSyncEntry(date = date, maxPreviousActual = 1, lastChangedAt = 100L)),
            scheduler.getPendingEntries(),
        )
    }

    @Test
    fun `rapid increment and decrement taps on same day re-enqueue and preserve highest previousActual`() = runBlocking {
        val store = FakePendingStore()
        val enqueuer = FakeWorkEnqueuer()
        val scheduler = HealthConnectSyncScheduler(
            isEligible = { true },
            pendingStore = store,
            workEnqueuer = enqueuer,
        )
        val date = LocalDate.of(2026, 12, 6)

        // Rapid taps: 0 -> 1 -> 2 -> 3 -> 2
        scheduler.scheduleDebouncedSync(date = date, previousActual = 0, updatedAt = 100L)
        scheduler.scheduleDebouncedSync(date = date, previousActual = 1, updatedAt = 110L)
        scheduler.scheduleDebouncedSync(date = date, previousActual = 2, updatedAt = 120L)
        scheduler.scheduleDebouncedSync(date = date, previousActual = 3, updatedAt = 130L)

        assertEquals(4, enqueuer.enqueuedCalls.size)
        val entries = scheduler.getPendingEntries()
        assertEquals(1, entries.size)
        assertEquals(3, entries.single().maxPreviousActual)
        assertEquals(130L, entries.single().lastChangedAt)
    }

    @Test
    fun `changes across multiple dates within debounce window are all retained`() = runBlocking {
        val store = FakePendingStore()
        val enqueuer = FakeWorkEnqueuer()
        val scheduler = HealthConnectSyncScheduler(
            isEligible = { true },
            pendingStore = store,
            workEnqueuer = enqueuer,
        )
        val day1 = LocalDate.of(2026, 12, 5)
        val day2 = LocalDate.of(2026, 12, 6)

        scheduler.scheduleDebouncedSync(date = day2, previousActual = null, updatedAt = 200L)
        scheduler.scheduleDebouncedSync(date = day1, previousActual = 2, updatedAt = 300L)

        val entries = scheduler.getPendingEntries()
        assertEquals(listOf(day1, day2), entries.map { it.date })
        assertEquals(2, entries[0].maxPreviousActual)
        assertNull(entries[1].maxPreviousActual)
    }

    @Test
    fun `markEntrySynced skips removal if newer edit occurred during sync`() = runBlocking {
        val store = FakePendingStore()
        val enqueuer = FakeWorkEnqueuer()
        val scheduler = HealthConnectSyncScheduler(
            isEligible = { true },
            pendingStore = store,
            workEnqueuer = enqueuer,
        )
        val date = LocalDate.of(2026, 12, 6)

        scheduler.scheduleDebouncedSync(date = date, previousActual = 1, updatedAt = 100L)
        // Newer edit lands while worker is running
        scheduler.scheduleDebouncedSync(date = date, previousActual = 2, updatedAt = 200L)

        // Worker finishing the 100L snapshot must not erase the 200L pending change
        scheduler.markEntrySynced(date = date, expectedLastChangedAt = 100L)
        assertEquals(1, scheduler.getPendingEntries().size)
        assertEquals(200L, scheduler.getPendingEntries().single().lastChangedAt)

        // Matching timestamp removes it cleanly
        scheduler.markEntrySynced(date = date, expectedLastChangedAt = 200L)
        assertTrue(scheduler.getPendingEntries().isEmpty())
    }

    @Test
    fun `scheduleDebouncedSync skips when ineligible`() = runBlocking {
        val store = FakePendingStore()
        val enqueuer = FakeWorkEnqueuer()
        val scheduler = HealthConnectSyncScheduler(
            isEligible = { false },
            pendingStore = store,
            workEnqueuer = enqueuer,
        )

        val scheduled = scheduler.scheduleDebouncedSync(
            date = LocalDate.of(2026, 12, 6),
            previousActual = 0,
            updatedAt = 100L,
        )

        assertFalse(scheduled)
        assertTrue(enqueuer.enqueuedCalls.isEmpty())
        assertTrue(store.getAll().isEmpty())
    }

    @Test
    fun `cancelPending clears pending entries and cancels unique work`() = runBlocking {
        val store = FakePendingStore()
        val enqueuer = FakeWorkEnqueuer()
        val scheduler = HealthConnectSyncScheduler(
            isEligible = { true },
            pendingStore = store,
            workEnqueuer = enqueuer,
        )

        scheduler.scheduleDebouncedSync(LocalDate.of(2026, 12, 6), 1, 100L)
        scheduler.cancelPending()

        assertTrue(scheduler.getPendingEntries().isEmpty())
        assertEquals(listOf(HealthConnectSyncPolicy.UNIQUE_WORK_NAME), enqueuer.cancelledNames)
    }

    @Test
    fun `policy evaluates eligibility and worker retry decisions accurately`() {
        assertEquals(
            HealthConnectSyncPolicy.WorkerEligibility.SKIP_UNAVAILABLE,
            HealthConnectSyncPolicy.evaluateWorkerEligibility(
                isAvailable = false,
                syncEnabled = true,
                hasPermission = true,
            ),
        )
        assertEquals(
            HealthConnectSyncPolicy.WorkerEligibility.SKIP_DISABLED,
            HealthConnectSyncPolicy.evaluateWorkerEligibility(
                isAvailable = true,
                syncEnabled = false,
                hasPermission = true,
            ),
        )
        assertEquals(
            HealthConnectSyncPolicy.WorkerEligibility.SKIP_NO_PERMISSION,
            HealthConnectSyncPolicy.evaluateWorkerEligibility(
                isAvailable = true,
                syncEnabled = true,
                hasPermission = false,
            ),
        )
        assertEquals(
            HealthConnectSyncPolicy.WorkerEligibility.ELIGIBLE,
            HealthConnectSyncPolicy.evaluateWorkerEligibility(
                isAvailable = true,
                syncEnabled = true,
                hasPermission = true,
            ),
        )

        assertEquals(
            HealthConnectSyncPolicy.WorkerResultDecision.SUCCESS,
            HealthConnectSyncPolicy.decideWorkerResult(hadTransientFailure = false, runAttemptCount = 0),
        )
        assertEquals(
            HealthConnectSyncPolicy.WorkerResultDecision.RETRY,
            HealthConnectSyncPolicy.decideWorkerResult(hadTransientFailure = true, runAttemptCount = 0),
        )
        assertEquals(
            HealthConnectSyncPolicy.WorkerResultDecision.RETRY,
            HealthConnectSyncPolicy.decideWorkerResult(hadTransientFailure = true, runAttemptCount = 2),
        )
        assertEquals(
            HealthConnectSyncPolicy.WorkerResultDecision.FAILURE,
            HealthConnectSyncPolicy.decideWorkerResult(hadTransientFailure = true, runAttemptCount = 3),
        )
    }
}
