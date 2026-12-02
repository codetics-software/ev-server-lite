// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.repositories

import fr.codetics.ev_server.models.entities.AndroidLiveUpdateEntity
import java.time.Instant

interface AndroidLiveUpdateRepository : StoreRepository<AndroidLiveUpdateEntity, String> {
    fun findAllByFinishedFalse(): List<AndroidLiveUpdateEntity>

    fun deleteAllByCreatedAtBefore(before: Instant)
}
