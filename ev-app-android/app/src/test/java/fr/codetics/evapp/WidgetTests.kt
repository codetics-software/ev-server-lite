// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.evapp

import androidx.test.core.app.ApplicationProvider
import fr.codetics.evapp.core.JsonCoding
import fr.codetics.evapp.models.AppPrincipal
import fr.codetics.evapp.models.ChargingSessionResponse
import fr.codetics.evapp.models.UserRole
import fr.codetics.evapp.support.FixtureServer
import fr.codetics.evapp.widget.ChargingSnapshot
import fr.codetics.evapp.widget.WidgetSnapshotStore
import java.time.Instant
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = EvApp::class)
class WidgetTests {
    private val app get() = ApplicationProvider.getApplicationContext<EvApp>()
    private val session = JsonCoding.decode(ChargingSessionResponse.serializer(), FixtureServer.fixture("session"))
    private val now = Instant.parse("2026-11-04T10:00:00Z")

    private fun principal(id: UUID) =
        AppPrincipal(id, UUID.randomUUID(), "driver@example.test", "Driver", UserRole.DRIVER, platformAdmin = false, eulaAccepted = true)

    @Test
    fun `a running session of the driver becomes a charging snapshot`() {
        val snapshot = ChargingSnapshot.from(principal(requireNotNull(session.userId)), listOf(session), { "Gare" }, now)
        assertEquals(ChargingSnapshot.Status.Charging, snapshot.status)
        assertEquals(1, snapshot.transactionId)
        assertEquals("Gare", snapshot.stationName)
        assertEquals(3.5, requireNotNull(snapshot.energyKwh), 0.001)
        assertEquals(11.0, requireNotNull(snapshot.powerKw), 0.001)
        assertEquals(54, snapshot.stateOfCharge)
        assertEquals(1.87, requireNotNull(snapshot.price), 0.001)
        assertEquals(session.startedAt, snapshot.startedAt)
    }

    @Test
    fun `sessions of other drivers and signed out users are not shown`() {
        assertEquals(ChargingSnapshot.Status.Idle, ChargingSnapshot.from(principal(UUID.randomUUID()), listOf(session), { null }, now).status)
        assertEquals(ChargingSnapshot.Status.SignedOut, ChargingSnapshot.from(null, listOf(session), { null }, now).status)
        val unnamed = ChargingSnapshot.from(principal(requireNotNull(session.userId)), listOf(session), { null }, now)
        assertEquals("CONTRAT-1", unnamed.stationName)
    }

    @Test
    fun `snapshots compare without their timestamp and survive storage`() {
        val first = ChargingSnapshot.from(principal(requireNotNull(session.userId)), listOf(session), { "Gare" }, now)
        val later = first.copy(updatedAt = now.plusSeconds(30))
        assertTrue(first.looksLike(later))
        assertFalse(first.looksLike(later.copy(energyKwh = 4.0)))
        assertFalse(first.looksLike(null))

        val store = WidgetSnapshotStore(app)
        store.save(first)
        assertEquals(first, store.load())
    }
}
