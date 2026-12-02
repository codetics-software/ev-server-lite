// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.services.fleet

import fr.codetics.ev_server.core.AppPrincipal
import fr.codetics.ev_server.core.Csv
import fr.codetics.ev_server.core.ensure
import fr.codetics.ev_server.core.msg
import fr.codetics.ev_server.core.pageRequest
import fr.codetics.ev_server.models.api.PageResponse
import fr.codetics.ev_server.models.entities.StationKey
import fr.codetics.ev_server.models.fleet.FleetEmployee
import fr.codetics.ev_server.models.fleet.FleetGroup
import fr.codetics.ev_server.models.fleet.FleetMember
import fr.codetics.ev_server.models.fleet.FleetSummary
import fr.codetics.ev_server.models.fleet.FleetTotals
import fr.codetics.ev_server.models.fleet.FleetVehicle
import fr.codetics.ev_server.models.people.UserRole
import fr.codetics.ev_server.models.sessions.ChargingSessionResponse
import fr.codetics.ev_server.repositories.ChargingTokenRepository
import fr.codetics.ev_server.repositories.StationRepository
import fr.codetics.ev_server.services.sessions.ChargingSessionService
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.util.UUID
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service

/** Fleet view for B2B administrators and managers: charging per employee and per vehicle, and usage analytics. */
@Service
class FleetService(
    private val team: TeamScope,
    private val ledgers: FleetLedger,
    private val tokens: ChargingTokenRepository,
    private val sessions: ChargingSessionService,
    private val stations: StationRepository,
) {
    fun summary(user: AppPrincipal, period: Period, userId: UUID? = null, vehicleId: UUID? = null): FleetSummary {
        val ledger = ledgers.load(user, period, userId, vehicleId)
        val rows = ledger.rows
        val zone = period.zone
        val badges =
            tokens.findAllByKeyTenantId(user.tenantId, PageRequest.of(0, 100000)).content
                .filter { it.userId != null }
                .groupBy({ requireNotNull(it.userId) }, { it.key.uid })
        val byUser = rows.groupBy { it.userId }
        val byVehicle = rows.groupBy { it.vehicleId }
        val names = ledger.employees.mapValues { it.value.displayName }

        val employees =
            ledger.visibleEmployees()
                .filter { userId == null || it.id == userId }
                .map { employee ->
                    val own = byUser[employee.id].orEmpty()
                    FleetEmployee(
                        employee.id,
                        employee.displayName,
                        employee.email,
                        employee.role.name,
                        employee.employeeNumber,
                        employee.costCenter,
                        employee.managerId?.let(names::get),
                        badges[employee.id].orEmpty().sorted(),
                        ledger.cars.values.filter { it.data.userId == employee.id }.map { it.name }.sorted(),
                        own.size,
                        kwh(own.sumOf { it.energyKwh }),
                        money(own.sumOf { it.cost }),
                        kwh(own.filter { it.place == ChargePlace.HOME }.sumOf { it.energyKwh }),
                        own.maxOfOrNull { it.transaction.startedAt },
                    )
                }
                .sortedWith(compareByDescending<FleetEmployee> { it.energyKwh }.thenBy { it.name.lowercase() })

        val vehicles =
            ledger.visibleCars()
                .filter { vehicleId == null || it.id == vehicleId }
                .map { car ->
                    val own = byVehicle[car.id].orEmpty()
                    FleetVehicle(
                        car.id,
                        car.name,
                        car.data.licensePlate,
                        car.data.make,
                        car.data.model,
                        car.data.ownership,
                        car.data.usage,
                        car.data.energy,
                        car.data.costCenter,
                        car.data.userId,
                        car.data.userId?.let(names::get),
                        own.size,
                        kwh(own.sumOf { it.energyKwh }),
                        money(own.sumOf { it.cost }),
                        own.maxOfOrNull { it.transaction.startedAt },
                    )
                }
                .sortedWith(compareByDescending<FleetVehicle> { it.energyKwh }.thenBy { it.name.lowercase() })

        val months =
            generateSequence(YearMonth.from(period.from)) { it.plusMonths(1) }
                .takeWhile { !it.isAfter(YearMonth.from(period.to)) }
                .map { month ->
                    group(
                        month.toString(),
                        month.toString(),
                        rows.filter { YearMonth.from(it.transaction.startedAt.atZone(zone)) == month },
                    )
                }
                .toList()
        val unknown = msg("statistics.unknown")
        val costCenters =
            rows.groupBy { row ->
                    row.userId?.let { ledger.employees[it]?.costCenter }
                        ?: row.vehicleId?.let { ledger.cars[it]?.data?.costCenter }
                }
                .map { (key, list) -> group(key ?: "unknown", key ?: unknown, list) }
                .sortedByDescending { it.energyKwh }
        val sites =
            rows.groupBy { it.transaction.siteId }
                .map { (key, list) -> group(key?.toString() ?: "unknown", key?.let { ledger.sites[it]?.name } ?: unknown, list) }
                .sortedByDescending { it.energyKwh }
        val places =
            ChargePlace.entries.map { place ->
                group(place.name, msg("fleet.place.${place.name.lowercase()}"), rows.filter { it.place == place })
            }
        val hours = MutableList(24) { 0 }
        rows.forEach { hours[it.transaction.startedAt.atZone(zone).hour] += 1 }

        val energy = rows.sumOf { it.energyKwh }
        val seconds =
            rows.sumOf {
                Duration.between(it.transaction.startedAt, it.transaction.stoppedAt ?: Instant.now()).seconds.coerceAtLeast(0)
            }
        return FleetSummary(
            period.from,
            period.to,
            ledger.currency,
            if (user.role == UserRole.MANAGER) "team" else "workspace",
            FleetTotals(
                sessions = rows.size,
                energyKwh = kwh(energy),
                cost = money(rows.sumOf { it.cost }),
                durationHours = BigDecimal(seconds).divide(BigDecimal(3600), 1, RoundingMode.HALF_UP),
                activeDrivers = rows.mapNotNull { it.userId }.toSet().size,
                activeVehicles = rows.mapNotNull { it.vehicleId }.toSet().size,
                averageSessionKwh =
                    if (rows.isEmpty()) BigDecimal.ZERO else energy.divide(BigDecimal(rows.size), 2, RoundingMode.HALF_UP),
                workplaceKwh = kwh(rows.filter { it.place == ChargePlace.WORKPLACE }.sumOf { it.energyKwh }),
                homeKwh = kwh(rows.filter { it.place == ChargePlace.HOME }.sumOf { it.energyKwh }),
                publicKwh = kwh(rows.filter { it.place == ChargePlace.PUBLIC }.sumOf { it.energyKwh }),
                unassignedSessions = rows.count { it.userId == null },
            ),
            months,
            employees,
            vehicles,
            costCenters,
            sites,
            places,
            hours,
        )
    }

    /** Employees the reader may follow or hand a badge to: the team of a MANAGER, everyone for the others. */
    fun members(user: AppPrincipal, search: String, offset: Int, limit: Int): PageResponse<FleetMember> {
        ensure(search.length <= 200) { msg("validation.search_too_long") }
        val everyone = team.employees(user.tenantId).filter { it.enabled }
        val members = team.members(user, everyone)
        val needle = search.trim().lowercase()
        val visible =
            everyone
                .filter { members == null || it.id in members }
                .filter {
                    needle.isEmpty() ||
                        it.displayName.lowercase().contains(needle) ||
                        it.email.contains(needle) ||
                        it.employeeNumber?.lowercase()?.contains(needle) == true
                }
        val page = pageRequest(offset, limit, Sort.unsorted())
        return PageResponse(
            visible.drop(page.offset.toInt()).take(page.pageSize).map {
                FleetMember(it.id, it.displayName, it.email, it.role.name, it.costCenter, it.employeeNumber)
            },
            visible.size.toLong(),
        )
    }

    fun sessions(
        user: AppPrincipal,
        period: Period,
        userId: UUID?,
        vehicleId: UUID?,
        offset: Int,
        limit: Int,
    ): PageResponse<ChargingSessionResponse> {
        val page = pageRequest(offset, limit, Sort.unsorted())
        val rows = ledgers.load(user, period, userId, vehicleId).rows.sortedByDescending { it.transaction.startedAt }
        val slice = rows.drop(page.offset.toInt()).take(page.pageSize).map { it.transaction }
        return PageResponse(sessions.views(user.tenantId, slice), rows.size.toLong())
    }

    fun export(user: AppPrincipal, period: Period, userId: UUID?, vehicleId: UUID?) =
        ledgers.load(user, period, userId, vehicleId).let { ledger ->
            val stationNames = mutableMapOf<String, String>()
            Csv.download(
                "flotte-${period.from}-${period.to}",
                listOf(
                    "session", "debut", "fin", "salarie", "email", "matricule", "centre_de_cout", "vehicule",
                    "immatriculation", "type_vehicule", "borne", "point", "site", "lieu", "badge", "energie_kwh",
                    "montant", "devise",
                ),
                ledger.rows.asSequence().map { row ->
                    val transaction = row.transaction
                    val employee = row.userId?.let(ledger.employees::get)
                    val car = row.vehicleId?.let(ledger.cars::get)
                    listOf(
                        transaction.id,
                        transaction.startedAt,
                        transaction.stoppedAt,
                        employee?.displayName,
                        employee?.email,
                        employee?.employeeNumber,
                        employee?.costCenter ?: car?.data?.costCenter,
                        car?.name,
                        car?.data?.licensePlate,
                        car?.let { "${it.data.ownership}/${it.data.usage ?: "-"}/${it.data.energy}" },
                        stationNames.getOrPut(transaction.stationId) {
                            stations.findById(StationKey(transaction.tenantId, transaction.stationId))
                                .map { it.name }
                                .orElse(transaction.stationId)
                        },
                        transaction.connectorId,
                        transaction.siteId?.let { ledger.sites[it]?.name },
                        row.place.name,
                        transaction.tokenUid,
                        kwh(row.energyKwh),
                        transaction.price?.let(::money),
                        transaction.currency,
                    )
                },
            )
        }

    private fun group(key: String, label: String, rows: List<LedgerRow>) =
        FleetGroup(key, label, rows.size, kwh(rows.sumOf { it.energyKwh }), money(rows.sumOf { it.cost }))

    private fun kwh(value: BigDecimal) = value.setScale(3, RoundingMode.HALF_UP)

    private fun money(value: BigDecimal) = value.setScale(2, RoundingMode.HALF_UP)
}
