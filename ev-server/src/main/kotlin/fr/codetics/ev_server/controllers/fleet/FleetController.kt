// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.controllers.fleet

import fr.codetics.ev_server.core.AppPrincipal
import fr.codetics.ev_server.services.fleet.FleetService
import fr.codetics.ev_server.services.fleet.Period
import java.time.LocalDate
import java.util.UUID
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/** B2B fleet: a MANAGER sees their team, administrators, operators and viewers the whole workspace. */
@RestController
@RequestMapping("/api/v1/fleet")
@PreAuthorize("hasAnyRole('ADMIN','OPERATOR','VIEWER','MANAGER')")
class FleetController(private val fleet: FleetService) {
    @GetMapping
    fun summary(
        @AuthenticationPrincipal user: AppPrincipal,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?,
        @RequestParam(required = false) userId: UUID?,
        @RequestParam(required = false) vehicleId: UUID?,
    ) = fleet.summary(user, period(from, to), userId, vehicleId)

    @GetMapping("/employees")
    fun employees(
        @AuthenticationPrincipal user: AppPrincipal,
        @RequestParam(defaultValue = "") search: String,
        @RequestParam(defaultValue = "0") offset: Int,
        @RequestParam(defaultValue = "50") limit: Int,
    ) = fleet.members(user, search, offset, limit)

    @GetMapping("/sessions")
    fun sessions(
        @AuthenticationPrincipal user: AppPrincipal,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?,
        @RequestParam(required = false) userId: UUID?,
        @RequestParam(required = false) vehicleId: UUID?,
        @RequestParam(defaultValue = "0") offset: Int,
        @RequestParam(defaultValue = "50") limit: Int,
    ) = fleet.sessions(user, period(from, to), userId, vehicleId, offset, limit)

    @GetMapping("/export")
    fun export(
        @AuthenticationPrincipal user: AppPrincipal,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?,
        @RequestParam(required = false) userId: UUID?,
        @RequestParam(required = false) vehicleId: UUID?,
    ) = fleet.export(user, period(from, to), userId, vehicleId)

    private fun period(from: LocalDate?, to: LocalDate?): Period {
        val default = Period.yearToDate()
        return Period(from ?: default.from, to ?: default.to)
    }
}
