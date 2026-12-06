package fr.codetics.ev_server.services.smartcharging

import fr.codetics.ev_server.core.AppPrincipal
import fr.codetics.ev_server.core.Database
import fr.codetics.ev_server.core.NotFound
import fr.codetics.ev_server.core.ensure
import fr.codetics.ev_server.core.lock
import fr.codetics.ev_server.core.msg
import fr.codetics.ev_server.models.commands.CommandState
import fr.codetics.ev_server.models.entities.ChargingProfileEntity
import fr.codetics.ev_server.models.entities.CommandEntity
import fr.codetics.ev_server.models.entities.ConnectorEntity
import fr.codetics.ev_server.models.entities.SmartChargingPlanEntity
import fr.codetics.ev_server.models.entities.StationEntity
import fr.codetics.ev_server.models.entities.TenantEntity
import fr.codetics.ev_server.models.entities.TransactionEntity
import fr.codetics.ev_server.models.organization.AssetData
import fr.codetics.ev_server.models.organization.SiteAreaData
import fr.codetics.ev_server.ocpp.CommandCompleted
import fr.codetics.ev_server.ocpp.MeterReadings
import fr.codetics.ev_server.ocpp.OcppCommandQueue
import fr.codetics.ev_server.ocpp.TransactionStarted
import fr.codetics.ev_server.ocpp.TransactionStopped
import fr.codetics.ev_server.repositories.AssetConsumptionRepository
import fr.codetics.ev_server.repositories.ChargingProfileRepository
import fr.codetics.ev_server.repositories.CommandRepository
import fr.codetics.ev_server.repositories.ConnectorRepository
import fr.codetics.ev_server.repositories.MeterValueRepository
import fr.codetics.ev_server.repositories.SmartChargingPlanRepository
import fr.codetics.ev_server.repositories.StationRepository
import fr.codetics.ev_server.repositories.TenantRepository
import fr.codetics.ev_server.repositories.TransactionRepository
import fr.codetics.ev_server.services.organization.Entry
import fr.codetics.ev_server.services.organization.Organization
import fr.codetics.ev_server.services.workspaces.WorkspaceService
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.event.TransactionalEventListener
import tools.jackson.databind.JsonNode
import tools.jackson.databind.PropertyNamingStrategies
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class Allocation(
    val stationId: String,
    val connectorId: Int,
    val transactionId: Int,
    val limitKw: BigDecimal,
    val nominalVoltage: Int? = null,
    val phases: Int? = null,
    val confirmedLimitKw: BigDecimal? = null,
    val limitStatus: ChargingLimitStatus = ChargingLimitStatus.NOT_REQUESTED,
)

enum class ChargingLimitStatus {
    NOT_REQUESTED, QUEUED, SENT, ACCEPTED, REJECTED, UNCONFIRMED,
}

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class SmartChargingPlan(
    val enabled: Boolean,
    val maximumPowerKw: BigDecimal?,
    val availablePowerKw: BigDecimal?,
    val computedAt: Instant?,
    val allocations: List<Allocation>,
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class AreaConsumption(
    val at: Instant,
    val powerKw: BigDecimal,
    val limitKw: BigDecimal?,
    val assetsPowerKw: BigDecimal,
)

internal data class Candidate(
    val transaction: TransactionEntity,
    val minimumW: BigDecimal,
    val maximumW: BigDecimal,
    val voltage: Int,
    val phases: Int,
)

@Service
class SmartChargingService(
    private val db: Database,
    private val organization: Organization,
    private val stations: StationRepository,
    private val connectors: ConnectorRepository,
    private val transactions: TransactionRepository,
    private val assetsConsumption: AssetConsumptionRepository,
    private val meters: MeterValueRepository,
    private val plans: SmartChargingPlanRepository,
    private val profiles: ChargingProfileRepository,
    private val commands: CommandRepository,
    private val chargingProfiles: ChargingProfileService,
    private val queue: OcppCommandQueue,
    private val tenants: TenantRepository,
    private val workspaces: WorkspaceService,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val dirty = ConcurrentHashMap.newKeySet<UUID>()

    @TransactionalEventListener(fallbackExecution = true)
    fun started(event: TransactionStarted) {
        dirty += event.transaction.tenantId
    }

    @TransactionalEventListener(fallbackExecution = true)
    fun stopped(event: TransactionStopped) {
        dirty += event.transaction.tenantId
        if (event.transaction.softStopped) return
        try {
            db.isolated {
                db.lock<TenantEntity>(event.transaction.tenantId) ?: return@isolated
                profiles.findAllByTenantIdAndStationIdAndSource(event.transaction.tenantId, event.transaction.stationId, SOURCE)
                    .filter { it.transactionId == event.transaction.id }
                    .forEach { profile ->
                        profile.commandId?.let { queue.cancelQueued(profile.tenantId, profile.stationId, it) }
                        profiles.delete(profile)
                    }
            }
        } catch (error: RuntimeException) {
            log.warn("Nettoyage des profils de recharge intelligente impossible", error)
        }
    }

    @TransactionalEventListener(fallbackExecution = true)
    fun profileCompleted(event: CommandCompleted) {
        if (event.command.action == "SetChargingProfile") dirty += event.command.tenantId
    }

    @Scheduled(initialDelay = 30000, fixedDelay = 15000)
    fun pending() {
        val tenantsToCompute = dirty.toList()
        dirty.removeAll(tenantsToCompute.toSet())
        tenantsToCompute.forEach(::safeCompute)
    }

    @Scheduled(initialDelay = 90000, fixedDelay = 300000)
    fun periodic() {
        tenants.findAll().filter { it.active }.forEach { safeCompute(it.id) }
    }

    private fun safeCompute(tenant: UUID) {
        try {
            compute(tenant)
        } catch (error: RuntimeException) {
            log.warn("Calcul de recharge intelligente impossible pour l’espace {}", tenant, error)
        }
    }

    fun trigger(user: AppPrincipal, areaId: UUID): SmartChargingPlan {
        organization.siteArea(user.tenantId, areaId) ?: throw NotFound(msg("areas.not_found"))
        db.atomic { computeLocked(user.tenantId, areaId) }
        db.audit(user.tenantId, user.id.toString(), "SMART_CHARGING_TRIGGER", areaId.toString())
        return plan(user, areaId)
    }

    fun plan(user: AppPrincipal, areaId: UUID): SmartChargingPlan {
        val area = organization.siteArea(user.tenantId, areaId) ?: throw NotFound(msg("areas.not_found"))
        val stored = plans.findById(areaId).orElse(null)?.takeIf { it.tenantId == user.tenantId }
        if (stored == null) return SmartChargingPlan(area.data.smartCharging, area.data.maximumPowerKw, null, null, emptyList())
        val plan = db.json.readValue(stored.plan, SmartChargingPlan::class.java)
        if (plan.allocations.isEmpty()) return plan
        val profiles = smartProfiles(user.tenantId)
        val commands = profileCommands(profiles.values)
        return plan.copy(allocations = plan.allocations.map { allocation ->
            val profile = profiles[allocation.transactionId] ?: return@map allocation
            val voltage = allocation.nominalVoltage ?: return@map allocation
            val attempt = commands[profile.commandId]
            val confirmed = if (status(attempt) == ChargingLimitStatus.ACCEPTED) attempt else commands[profile.confirmedCommandId]
            val latestPeriod = period(db.decode(profile.profile))
            val matches = latestPeriod.path("numberPhases").intValue() == allocation.phases &&
                limitKw(latestPeriod, voltage).compareTo(allocation.limitKw) == 0
            allocation.copy(
                confirmedLimitKw = confirmed?.takeIf { status(it) == ChargingLimitStatus.ACCEPTED }?.let {
                    limitKw(period(db.decode(it.request).path("csChargingProfiles")), voltage)
                },
                limitStatus = if (matches) status(attempt) else ChargingLimitStatus.NOT_REQUESTED,
            )
        })
    }

    fun compute(tenant: UUID) {
        db.atomic { computeLocked(tenant) }
    }

    private fun computeLocked(tenant: UUID, retryArea: UUID? = null) {
        if (db.lock<TenantEntity>(tenant)?.active != true) return
        if (!workspaces.components(tenant).smartCharging) return
        val areas = organization.siteAreas(tenant)
        val smart = areas.filter { it.data.smartCharging && it.data.maximumPowerKw != null }
        if (smart.isEmpty()) return

        val children = areas.groupBy { it.data.parentSiteAreaId }
        val allStations = stations.findAllByKeyTenantIdAndDeletedFalse(tenant).filter { it.enabled }
        val stationsByArea = allStations.groupBy { it.siteAreaId }
        val plugs = connectors.findAllByKeyTenantId(tenant).associateBy { it.key.stationId to it.key.connectorId }
        val active = transactions.findAllByTenantIdAndStoppedAtIsNull(tenant)
        val assets = organization.assets(tenant)
        val now = Instant.now()

        val limits = mutableMapOf<Int, Pair<Candidate, BigDecimal>>()
        val details = mutableMapOf<UUID, Pair<BigDecimal, List<Pair<Candidate, BigDecimal>>>>()
        smart.forEach { area ->
            val subtree = subtree(area.id, children)
            val inside = subtree.flatMap { stationsByArea[it].orEmpty() }.associateBy { it.key.stationId }
            val sessions = active.filter { it.stationId in inside }
            val excludedLoad =
                sessions.filter { inside[it.stationId]?.excludeFromSmartCharging == true }
                    .fold(BigDecimal.ZERO) { sum, it -> sum + (it.lastPowerW ?: BigDecimal.ZERO) }
            val assetLoad = assetLoad(tenant, assets.filter { it.data.siteAreaId in subtree }, now)
            val maximumW = requireNotNull(area.data.maximumPowerKw).multiply(KW)
            val available = (maximumW - excludedLoad - assetLoad).max(BigDecimal.ZERO)
            val candidates =
                sessions.filter { inside[it.stationId]?.excludeFromSmartCharging != true }
                    .map { candidate(it, requireNotNull(inside[it.stationId]), plugs[it.stationId to it.connectorId], area.data) }
            val allocation = allocate(available, candidates)
            allocation.forEach { (candidate, watts) ->
                val id = requireNotNull(candidate.transaction.id)
                val previous = limits[id]
                if (previous == null || watts < previous.second) limits[id] = candidate to watts
            }
            details[area.id] = available to allocation
        }

        val existing = smartProfiles(tenant)
        val commands = profileCommands(existing.values)
        val retries = retryArea?.let(details::get)?.second.orEmpty().map { it.first.transaction.id }.toSet()
        val allocations = limits.mapValues { (id, limit) ->
            val (candidate, watts) = limit
            val transaction = candidate.transaction
            val amps = watts.divide(BigDecimal(candidate.voltage * candidate.phases), 1, RoundingMode.DOWN)
            val allocation = Allocation(
                transaction.stationId, transaction.connectorId, id,
                amps.multiply(BigDecimal(candidate.voltage * candidate.phases)).divide(KW, 3, RoundingMode.HALF_DOWN),
                candidate.voltage, candidate.phases,
            )
            val previous = existing[id]
            val command = commands[previous?.commandId]
            if (command?.state !in CommandState.ACTIVE) {
                val oldPeriod = previous?.let { period(db.decode(it.profile)) }
                val unchanged = oldPeriod != null && oldPeriod.path("numberPhases").intValue() == candidate.phases &&
                    oldPeriod.path("limit").decimalValue().compareTo(amps) == 0
                val accepted = status(command) == ChargingLimitStatus.ACCEPTED
                if (!unchanged || (id in retries && !accepted) || command == null || command.state == CommandState.CANCELLED) {
                    val confirmed = if (accepted) command?.id else previous?.confirmedCommandId
                    send(transaction, amps, candidate.phases, confirmed)
                }
            }
            allocation
        }

        details.forEach { (areaId, entry) ->
            val (available, allocation) = entry
            val area = smart.first { it.id == areaId }
            val result = allocation.map { (candidate, _) -> allocations.getValue(requireNotNull(candidate.transaction.id)) }
            val plan = SmartChargingPlan(
                true, area.data.maximumPowerKw, available.divide(KW, 3, RoundingMode.HALF_DOWN), now, result,
            )
            plans.save(SmartChargingPlanEntity(areaId, tenant, db.encode(plan), now))
        }
    }

    private fun smartProfiles(tenant: UUID): Map<Int, ChargingProfileEntity> =
        profiles.findAllByTenantIdAndSource(tenant, SOURCE)
            .sortedBy { it.createdAt }
            .mapNotNull { profile -> profile.transactionId?.let { it to profile } }
            .toMap()

    private fun profileCommands(profiles: Collection<ChargingProfileEntity>): Map<UUID, CommandEntity> =
        commands.findAllById(profiles.flatMap { listOfNotNull(it.commandId, it.confirmedCommandId) }.toSet())
            .associateBy { it.id }

    private fun status(command: CommandEntity?): ChargingLimitStatus = when (command?.state) {
        CommandState.QUEUED -> ChargingLimitStatus.QUEUED
        CommandState.SENT -> ChargingLimitStatus.SENT
        CommandState.SUCCEEDED -> when (command.result?.let { db.decode(it).path("status").asText() }) {
            "Accepted" -> ChargingLimitStatus.ACCEPTED
            "Rejected", "NotSupported" -> ChargingLimitStatus.REJECTED
            else -> ChargingLimitStatus.UNCONFIRMED
        }
        CommandState.FAILED, CommandState.TIMED_OUT -> ChargingLimitStatus.UNCONFIRMED
        else -> ChargingLimitStatus.NOT_REQUESTED
    }

    private fun period(profile: JsonNode) = profile.path("chargingSchedule").path("chargingSchedulePeriod").path(0)

    private fun limitKw(period: JsonNode, voltage: Int): BigDecimal =
        period.path("limit").decimalValue().multiply(BigDecimal(voltage * period.path("numberPhases").intValue()))
            .divide(KW, 3, RoundingMode.HALF_DOWN)

    private fun send(transaction: TransactionEntity, amps: BigDecimal, phases: Int, confirmedCommandId: UUID?) {
        val profile =
            db.json.valueToTree<JsonNode>(
                mapOf(
                    "chargingProfileId" to ChargingProfileService.SMART_CHARGING_ID + transaction.connectorId,
                    "transactionId" to transaction.id,
                    "stackLevel" to 5,
                    "chargingProfilePurpose" to "TxProfile",
                    "chargingProfileKind" to "Relative",
                    "chargingSchedule" to
                        mapOf(
                            "chargingRateUnit" to "A",
                            "chargingSchedulePeriod" to
                                listOf(mapOf("startPeriod" to 0, "limit" to amps, "numberPhases" to phases)),
                        ),
                )
            )
        chargingProfiles.apply(
            transaction.tenantId, transaction.stationId, transaction.connectorId, profile, SOURCE, transaction.id, confirmedCommandId,
        )
    }

    private fun candidate(
        transaction: TransactionEntity,
        station: StationEntity,
        connector: ConnectorEntity?,
        area: SiteAreaData,
    ): Candidate {
        val phases = connector?.phases ?: area.numberOfPhases
        val voltage = area.voltage
        val electrical = BigDecimal(voltage * phases * MAXIMUM_AMPS)
        val maximum =
            listOfNotNull(connector?.maximumPowerKw?.multiply(KW), station.maximumPowerKw?.multiply(KW), electrical).min()
        val minimum = BigDecimal(voltage * phases * MINIMUM_AMPS).min(maximum)
        return Candidate(transaction, minimum, maximum, voltage, phases)
    }

    internal fun allocate(available: BigDecimal, candidates: List<Candidate>): List<Pair<Candidate, BigDecimal>> {
        val ordered = candidates.sortedWith(compareBy({ it.transaction.startedAt }, { it.transaction.id }))
        var remaining = available
        val granted = linkedMapOf<Candidate, BigDecimal>()
        ordered.forEach { candidate ->
            if (remaining >= candidate.minimumW) {
                granted[candidate] = candidate.minimumW
                remaining -= candidate.minimumW
            } else {
                granted[candidate] = BigDecimal.ZERO
            }
        }
        var open = granted.filter { (candidate, watts) -> watts.signum() > 0 && watts < candidate.maximumW }.keys.toMutableList()
        while (remaining > BigDecimal.ONE && open.isNotEmpty()) {
            val share = remaining.divide(BigDecimal(open.size), 3, RoundingMode.DOWN)
            var consumed = BigDecimal.ZERO
            open.forEach { candidate ->
                val current = requireNotNull(granted[candidate])
                val increase = share.min(candidate.maximumW - current)
                granted[candidate] = current + increase
                consumed += increase
            }
            remaining -= consumed
            open = open.filter { requireNotNull(granted[it]) < it.maximumW }.toMutableList()
            if (consumed.signum() == 0) break
        }
        return granted.map { it.key to it.value }
    }

    private fun assetLoad(tenant: UUID, assets: List<Entry<AssetData>>, now: Instant): BigDecimal =
        assets.filter { !it.data.excludeFromSmartCharging }.fold(BigDecimal.ZERO) { sum, asset ->
            val latest =
                assetsConsumption.findFirstByTenantIdAndAssetIdOrderBySampledAtDesc(tenant, asset.id)
                    ?.takeIf { it.sampledAt.isAfter(now.minus(Duration.ofMinutes(30))) }
            val watts = latest?.powerW ?: asset.data.staticPowerKw?.multiply(KW) ?: BigDecimal.ZERO
            if (asset.data.producing()) sum - watts.abs() else sum + watts
        }

    private fun subtree(root: UUID, children: Map<UUID?, List<Entry<SiteAreaData>>>): Set<UUID> {
        val result = mutableSetOf(root)
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) {
            children[queue.removeFirst()].orEmpty().forEach { child ->
                if (result.add(child.id)) queue.add(child.id)
            }
        }
        return result
    }

    fun consumptions(user: AppPrincipal, areaId: UUID, from: Instant?, to: Instant?): List<AreaConsumption> {
        val area = organization.siteArea(user.tenantId, areaId) ?: throw NotFound(msg("areas.not_found"))
        val end = to ?: Instant.now()
        val start = from ?: end.minus(Duration.ofDays(1))
        ensure(start.isBefore(end) && Duration.between(start, end) <= Duration.ofDays(31)) {
            msg("validation.period_31_days")
        }
        val children = organization.siteAreas(user.tenantId).groupBy { it.data.parentSiteAreaId }
        val subtree = subtree(areaId, children)
        val inside =
            stations.findAllByKeyTenantIdAndDeletedFalse(user.tenantId).filter { it.siteAreaId in subtree }.map { it.key.stationId }
        val bucket = if (Duration.between(start, end) > Duration.ofDays(2)) Duration.ofHours(1) else Duration.ofMinutes(5)
        fun slot(at: Instant) = at.toEpochMilli() / bucket.toMillis()

        val stationPower = mutableMapOf<Long, MutableMap<Pair<String, Int>, MutableList<BigDecimal>>>()
        if (inside.isNotEmpty()) {
            meters.findAllByTenantIdAndStationIdInAndSampledAtBetweenOrderBySampledAt(user.tenantId, inside, start, end).forEach { row ->
                val reading =
                    runCatching {
                        val node = db.json.createObjectNode()
                        node.put("timestamp", row.sampledAt.toString())
                        node.set("sampledValue", db.decode(row.samples))
                        MeterReadings.parse(node)
                    }.getOrNull() ?: return@forEach
                val power = reading.powerW ?: return@forEach
                stationPower.getOrPut(slot(row.sampledAt)) { mutableMapOf() }
                    .getOrPut(row.stationId to row.connectorId) { mutableListOf() }
                    .add(power)
            }
        }
        val assetPower = mutableMapOf<Long, MutableMap<UUID, MutableList<BigDecimal>>>()
        organization.assets(user.tenantId).filter { it.data.siteAreaId in subtree }.forEach { asset ->
            assetsConsumption.findAllByTenantIdAndAssetIdAndSampledAtBetweenOrderBySampledAt(user.tenantId, asset.id, start, end).forEach {
                val watts = if (asset.data.producing()) it.powerW.abs().negate() else it.powerW
                assetPower.getOrPut(slot(it.sampledAt)) { mutableMapOf() }.getOrPut(asset.id) { mutableListOf() }.add(watts)
            }
        }
        fun average(values: Collection<List<BigDecimal>>) =
            values.fold(BigDecimal.ZERO) { sum, list -> sum + list.fold(BigDecimal.ZERO, BigDecimal::add).divide(BigDecimal(list.size), 3, RoundingMode.HALF_UP) }
        return (stationPower.keys + assetPower.keys).sorted().map { key ->
            AreaConsumption(
                Instant.ofEpochMilli(key * bucket.toMillis()),
                average(stationPower[key]?.values.orEmpty()).divide(KW, 3, RoundingMode.HALF_UP),
                area.data.maximumPowerKw,
                average(assetPower[key]?.values.orEmpty()).divide(KW, 3, RoundingMode.HALF_UP),
            )
        }
    }

    private companion object {
        val KW = BigDecimal(1000)
        const val MINIMUM_AMPS = 6
        const val MAXIMUM_AMPS = 32
        const val SOURCE = "SMART_CHARGING"
    }
}
