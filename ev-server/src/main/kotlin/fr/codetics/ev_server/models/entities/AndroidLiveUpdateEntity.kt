// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.models.entities

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID
import org.springframework.data.mongodb.core.mapping.Document

/** Progress of the Android live update of one charging session (the ongoing notification on the phone). */
@Entity
@Table(name = "android_live_updates")
@Document("android_live_updates")
class AndroidLiveUpdateEntity(
    @Id var id: String = "",
    var tenantId: UUID = UUID.randomUUID(),
    var transactionId: Int = 0,
    var userId: UUID = UUID.randomUUID(),
    var pushedAt: Instant? = null,
    var finished: Boolean = false,
    var createdAt: Instant = Instant.now(),
) {
    companion object {
        fun key(tenant: UUID, transaction: Int) = "$tenant:$transaction"
    }
}
