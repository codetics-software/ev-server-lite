// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.repositories

import fr.codetics.ev_server.models.entities.LiveActivityLaunchEntity
import java.time.Instant

interface LiveActivityLaunchRepository : StoreRepository<LiveActivityLaunchEntity, String> {
    fun deleteAllByLaunchedAtBefore(before: Instant)
}
