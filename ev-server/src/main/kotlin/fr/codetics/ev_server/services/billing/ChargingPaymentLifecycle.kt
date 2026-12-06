package fr.codetics.ev_server.services.billing

import fr.codetics.ev_server.core.Database
import fr.codetics.ev_server.core.lock
import fr.codetics.ev_server.models.billing.PaymentState
import fr.codetics.ev_server.models.billing.tariff
import fr.codetics.ev_server.models.entities.ChargingPaymentEntity
import fr.codetics.ev_server.models.entities.ChargingTokenKey
import fr.codetics.ev_server.models.entities.TransactionEntity
import fr.codetics.ev_server.ocpp.AuthorizationStatus
import fr.codetics.ev_server.ocpp.OcppCommandQueue
import fr.codetics.ev_server.repositories.ChargingPaymentRepository
import fr.codetics.ev_server.repositories.ChargingTokenRepository
import fr.codetics.ev_server.repositories.TransactionRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.util.UUID
import org.springframework.stereotype.Service

/** Ces opérations participent à la transaction de base de données du message OCPP. */
@Service
class ChargingPaymentLifecycle(
    private val payments: ChargingPaymentRepository,
    private val tokens: ChargingTokenRepository,
    private val transactions: TransactionRepository,
    private val queue: OcppCommandQueue,
    private val db: Database,
    private val clock: Clock,
) {
    fun authorization(
        tenant: UUID,
        station: String,
        connector: Int?,
        uid: String,
    ): AuthorizationStatus? {
        val order = payments.findByTenantIdAndTokenUid(tenant, uid) ?: return null
        return if (
            order.stationId == station &&
                (connector == null || order.connectorId == connector) &&
                order.state == PaymentState.START_REQUESTED &&
                order.updatedAt.plus(ChargingTimeouts.START_WINDOW).isAfter(Instant.now(clock))
        )
            AuthorizationStatus.Accepted
        else AuthorizationStatus.Blocked
    }

    fun started(transaction: TransactionEntity) {
        val candidate =
            payments.findByTenantIdAndTokenUid(transaction.tenantId, transaction.tokenUid) ?: return
        val order = requireNotNull(db.lock<ChargingPaymentEntity>(candidate.id))
        if (
            transaction.authorizationStatus != AuthorizationStatus.Accepted ||
                order.state != PaymentState.START_REQUESTED ||
                order.stationId != transaction.stationId ||
                order.connectorId != transaction.connectorId
        ) {
            // Une borne peut annoncer une transaction malgré un refus : demander son arrêt réel.
            queue.command(
                transaction.tenantId,
                transaction.stationId,
                "RemoteStopTransaction",
                db.json.valueToTree(mapOf("transactionId" to transaction.id)),
            )
            return
        }
        order.transactionId = transaction.id
        order.state = PaymentState.CHARGING
        order.updatedAt = Instant.now(clock)
        transaction.tariffSnapshot = db.encode(order.tariff())
        transactions.save(transaction)
        disableToken(order)
        payments.save(order)
    }

    fun observed(transaction: TransactionEntity, registerWh: BigDecimal, sampledAt: Instant) {
        val candidate =
            payments.findByTenantIdAndTransactionId(
                transaction.tenantId,
                requireNotNull(transaction.id),
            ) ?: return
        val order = requireNotNull(db.lock<ChargingPaymentEntity>(candidate.id))
        if (
            order.state !in setOf(PaymentState.CHARGING, PaymentState.STOP_REQUESTED) ||
                sampledAt.isBefore(transaction.startedAt) ||
                sampledAt.isAfter(Instant.now(clock).plus(ChargingTimeouts.METER_CLOCK_SKEW))
        )
            return
        order.observedEnergyWh =
            order.observedEnergyWh.max((registerWh - transaction.meterStartWh).max(BigDecimal.ZERO))
        if (
            order.state == PaymentState.CHARGING &&
                order.tariff().amountMinor(order.observedEnergyWh, transaction.startedAt, sampledAt) >=
                order.prepaidMinor
        ) {
            requestStop(order)
        }
        payments.save(order)
    }

    fun stopped(transaction: TransactionEntity) {
        if (transaction.softStopped || transaction.stoppedAt == null) return
        val candidate =
            payments.findByTenantIdAndTransactionId(
                transaction.tenantId,
                requireNotNull(transaction.id),
            ) ?: return
        val order = requireNotNull(db.lock<ChargingPaymentEntity>(candidate.id))
        if (order.state !in setOf(PaymentState.CHARGING, PaymentState.STOP_REQUESTED)) return
        order.billedMinor = billedAmount(order, transaction)
        order.state = PaymentState.SETTLING
        order.updatedAt = Instant.now(clock)
        order.stopCommandId?.let { queue.cancelQueued(order.tenantId, order.stationId, it) }
        disableToken(order)
        payments.save(order)
    }

    internal fun billedAmount(order: ChargingPaymentEntity, transaction: TransactionEntity): Long {
        val energy = (requireNotNull(transaction.meterStopWh) - transaction.meterStartWh).max(BigDecimal.ZERO)
        return order.tariff()
            .amountMinor(energy, transaction.startedAt, requireNotNull(transaction.stoppedAt))
            .coerceAtMost(order.prepaidMinor)
    }

    fun requestStop(order: ChargingPaymentEntity) {
        check(order.state in setOf(PaymentState.CHARGING, PaymentState.STOP_REQUESTED))
        order.stopCommandId =
            queue.command(
                order.tenantId,
                order.stationId,
                "RemoteStopTransaction",
                db.json.valueToTree(mapOf("transactionId" to requireNotNull(order.transactionId))),
            )
        order.state = PaymentState.STOP_REQUESTED
        order.updatedAt = Instant.now(clock)
    }

    fun settleWithoutCharging(order: ChargingPaymentEntity, message: String) {
        if (order.transactionId != null) return
        order.billedMinor = 0
        order.state = PaymentState.SETTLING
        order.lastError = message
        order.updatedAt = Instant.now(clock)
        disableToken(order)
    }

    fun disableToken(order: ChargingPaymentEntity) {
        tokens.findById(ChargingTokenKey(order.tenantId, order.tokenUid)).orElse(null)?.let {
            it.enabled = false
            tokens.save(it)
        }
    }
}
