// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.evapp

import fr.codetics.evapp.push.LiveSession
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveUpdateTests {
    @Test
    fun `a live update data message is read as a running session`() {
        val session =
            LiveSession.from(
                mapOf(
                    "type" to "session_live_update",
                    "transaction_id" to "42",
                    "station_name" to "Borne bureau",
                    "connector_id" to "2",
                    "started_at" to "1764662400",
                    "energy_kwh" to "12.345",
                    "power_kw" to "7.4",
                    "state_of_charge" to "140",
                    "price" to "3.70",
                    "currency" to "EUR",
                )
            )!!
        assertEquals(42, session.transactionId)
        assertEquals("Borne bureau", session.stationName)
        assertEquals(12.345, session.energyKwh!!, 0.0001)
        assertEquals(100, session.stateOfCharge)
        assertEquals(BigDecimal("3.70"), session.price)
        assertFalse(session.finished)
    }

    @Test
    fun `the end of a session and other messages are told apart`() {
        assertTrue(LiveSession.from(mapOf("type" to "session_live_ended", "transaction_id" to "42"))!!.finished)
        assertNull(LiveSession.from(mapOf("type" to "END_OF_CHARGE", "transaction_id" to "42")))
        assertNull(LiveSession.from(mapOf("type" to "session_live_update")))
    }
}
