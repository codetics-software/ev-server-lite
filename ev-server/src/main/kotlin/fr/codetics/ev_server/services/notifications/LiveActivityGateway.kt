// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.services.notifications

interface LiveActivityGateway {
    val configured: Boolean

    fun sendLiveActivity(token: String, environment: String, payload: String, priority: Int): PushResult
}
