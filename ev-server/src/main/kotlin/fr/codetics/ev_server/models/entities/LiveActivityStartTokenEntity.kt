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

/** Lets the server start a Live Activity on a device, for a session the app did not start itself. */
@Entity
@Table(name = "live_activity_start_tokens")
@Document("live_activity_start_tokens")
class LiveActivityStartTokenEntity(
    @Id var token: String = "",
    var tenantId: UUID = UUID.randomUUID(),
    var userId: UUID = UUID.randomUUID(),
    var environment: String = "production",
    var locale: String? = null,
    var createdAt: Instant = Instant.now(),
    var updatedAt: Instant = Instant.now(),
)
