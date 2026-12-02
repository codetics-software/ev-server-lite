// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.models.fleet

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import tools.jackson.databind.PropertyNamingStrategies
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class FleetTotals(
    val sessions: Int,
    val energyKwh: BigDecimal,
    val cost: BigDecimal,
    val durationHours: BigDecimal,
    val activeDrivers: Int,
    val activeVehicles: Int,
    val averageSessionKwh: BigDecimal,
    val workplaceKwh: BigDecimal,
    val homeKwh: BigDecimal,
    val publicKwh: BigDecimal,
    val unassignedSessions: Int,
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class FleetGroup(val key: String, val label: String, val sessions: Int, val energyKwh: BigDecimal, val cost: BigDecimal)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class FleetEmployee(
    val userId: UUID,
    val name: String,
    val email: String,
    val role: String,
    val employeeNumber: String?,
    val costCenter: String?,
    val managerName: String?,
    val badges: List<String>,
    val vehicles: List<String>,
    val sessions: Int,
    val energyKwh: BigDecimal,
    val cost: BigDecimal,
    val homeKwh: BigDecimal,
    val lastSessionAt: Instant?,
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class FleetVehicle(
    val vehicleId: UUID,
    val name: String,
    val licensePlate: String?,
    val make: String?,
    val model: String?,
    val ownership: String,
    val usage: String?,
    val energy: String,
    val costCenter: String?,
    val driverId: UUID?,
    val driverName: String?,
    val sessions: Int,
    val energyKwh: BigDecimal,
    val cost: BigDecimal,
    val lastSessionAt: Instant?,
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class FleetSummary(
    val from: LocalDate,
    val to: LocalDate,
    val currency: String,
    val scope: String,
    val totals: FleetTotals,
    val months: List<FleetGroup>,
    val employees: List<FleetEmployee>,
    val vehicles: List<FleetVehicle>,
    val costCenters: List<FleetGroup>,
    val sites: List<FleetGroup>,
    val places: List<FleetGroup>,
    /** Sessions started in each hour of the day (0–23, local time). */
    val hours: List<Int>,
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class FleetMember(
    val id: UUID,
    val displayName: String,
    val email: String,
    val role: String,
    val costCenter: String?,
    val employeeNumber: String?,
)
