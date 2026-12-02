// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.services.fleet

import fr.codetics.ev_server.core.AppPrincipal
import fr.codetics.ev_server.core.ensure
import fr.codetics.ev_server.core.msg
import fr.codetics.ev_server.models.entities.TransactionEntity
import fr.codetics.ev_server.models.entities.UserEntity
import fr.codetics.ev_server.models.organization.CarData
import fr.codetics.ev_server.models.organization.SiteData
import fr.codetics.ev_server.models.sessions.ChargingSessionResponse
import fr.codetics.ev_server.ocpp.AuthorizationStatus
import fr.codetics.ev_server.persistence.Condition
import fr.codetics.ev_server.persistence.Queries
import fr.codetics.ev_server.persistence.atLeast
import fr.codetics.ev_server.persistence.before
import fr.codetics.ev_server.persistence.eq
import fr.codetics.ev_server.persistence.list
import fr.codetics.ev_server.persistence.within
import fr.codetics.ev_server.services.organization.Entry
import fr.codetics.ev_server.services.organization.Organization
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service

/** Where a session took place, which decides how French tax rules treat it. */
enum class ChargePlace {
    /** A charging point of the company (workplace, depot). */
    WORKPLACE,

    /** The charging point at an employee's home, supervised by the company. */
    HOME,

    /** A charging point open to the public. */
    PUBLIC,
}

data class Period(val from: LocalDate, val to: LocalDate, val zone: ZoneId = PARIS) {
    init {
        ensure(!to.isBefore(from)) { msg("fleet.period_order") }
        ensure(from.plusDays(MAXIMUM_DAYS).isAfter(to)) { msg("fleet.period_too_long") }
    }

    val start: Instant
        get() = from.atStartOfDay(zone).toInstant()

    /** Exclusive end: the day after [to]. */
    val end: Instant
        get() = to.plusDays(1).atStartOfDay(zone).toInstant()

    companion object {
        val PARIS: ZoneId = ZoneId.of("Europe/Paris")
        const val MAXIMUM_DAYS = 367L

        fun yearToDate(today: LocalDate = LocalDate.now(PARIS)) = Period(today.withDayOfYear(1), today)

        fun year(year: Int) = Period(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
    }
}

data class LedgerRow(
    val transaction: TransactionEntity,
    val energyKwh: BigDecimal,
    val cost: BigDecimal,
    val userId: UUID?,
    /** The car charged: the one the station identified, else the only company car assigned to the driver. */
    val vehicleId: UUID?,
    val place: ChargePlace,
)

class Ledger(
    val period: Period,
    val rows: List<LedgerRow>,
    val employees: Map<UUID, UserEntity>,
    val cars: Map<UUID, Entry<CarData>>,
    val sites: Map<UUID, Entry<SiteData>>,
    /** Users the reader may see, or null for the whole workspace. */
    val members: Set<UUID>?,
) {
    val currency: String
        get() = rows.mapNotNull { it.transaction.currency }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "EUR"

    fun visibleEmployees(): List<UserEntity> =
        employees.values.filter { members == null || it.id in members }.sortedBy { it.displayName.lowercase() }

    /** Company cars of the visible employees, plus every car charged during the period. */
    fun visibleCars(): List<Entry<CarData>> {
        val charged = rows.mapNotNull { it.vehicleId }.toSet()
        return cars.values
            .filter { car ->
                car.id in charged || (car.data.companyCar() && (members == null || car.data.userId in members))
            }
            .sortedBy { it.name.lowercase() }
    }
}

/** Reads the accepted sessions of a period once, attributed to employees, vehicles and kinds of place. */
@Service
class FleetLedger(
    private val queries: Queries,
    private val organization: Organization,
    private val team: TeamScope,
) {
    fun load(user: AppPrincipal, period: Period, userId: UUID? = null, vehicleId: UUID? = null): Ledger {
        val employees = team.employees(user.tenantId)
        val members = team.members(user, employees)
        val conditions =
            mutableListOf<Condition>(
                eq("tenantId", user.tenantId),
                atLeast("startedAt", period.start),
                before("startedAt", period.end),
                eq("authorizationStatus", AuthorizationStatus.Accepted),
            )
        members?.let { conditions += within("userId", it) }
        userId?.let { conditions += eq("userId", it) }
        val transactions = queries.list<TransactionEntity>(conditions, Sort.by("startedAt"), MAXIMUM_ROWS)
        val cars = organization.cars(user.tenantId).associateBy { it.id }
        val sites = organization.sites(user.tenantId).associateBy { it.id }
        val companyCars = cars.values.filter { it.data.companyCar() && it.data.userId != null }.groupBy { it.data.userId }
        val rows =
            transactions
                .map { transaction ->
                    val vehicle =
                        transaction.vehicleId?.takeIf(cars::containsKey)
                            ?: transaction.userId?.let { companyCars[it]?.singleOrNull()?.id }
                    LedgerRow(
                        transaction,
                        ChargingSessionResponse.energyKwh(transaction) ?: BigDecimal.ZERO,
                        transaction.price ?: BigDecimal.ZERO,
                        transaction.userId,
                        vehicle,
                        place(transaction.siteId?.let(sites::get)),
                    )
                }
                .filter { vehicleId == null || it.vehicleId == vehicleId }
        return Ledger(period, rows, employees.associateBy { it.id }, cars, sites, members)
    }

    private fun place(site: Entry<SiteData>?): ChargePlace =
        when {
            site == null -> ChargePlace.WORKPLACE
            site.data.employeeHomeUserId != null -> ChargePlace.HOME
            site.data.public -> ChargePlace.PUBLIC
            else -> ChargePlace.WORKPLACE
        }

    private companion object {
        const val MAXIMUM_ROWS = 200000
    }
}
