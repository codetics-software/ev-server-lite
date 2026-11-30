// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.repositories

import fr.codetics.ev_server.models.entities.LiveActivityEntity
import java.time.Instant
import java.util.UUID
import org.springframework.data.domain.Pageable

interface LiveActivityRepository : StoreRepository<LiveActivityEntity, String> {
    fun findAllByOrderByCreatedAt(pageable: Pageable): List<LiveActivityEntity>

    fun findAllByTenantIdAndUserId(tenantId: UUID, userId: UUID): List<LiveActivityEntity>

    fun existsByTenantIdAndTransactionId(tenantId: UUID, transactionId: Int): Boolean

    fun deleteAllByCreatedAtBefore(before: Instant)

    fun deleteAllByUserId(userId: UUID)
}
