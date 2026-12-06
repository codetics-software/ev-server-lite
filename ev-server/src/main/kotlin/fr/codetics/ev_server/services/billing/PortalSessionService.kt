package fr.codetics.ev_server.services.billing

import fr.codetics.ev_server.core.Database
import fr.codetics.ev_server.core.lock
import fr.codetics.ev_server.core.msg
import fr.codetics.ev_server.models.billing.PaymentState
import fr.codetics.ev_server.models.billing.PortalPaymentResponse
import fr.codetics.ev_server.models.commands.CommandState
import fr.codetics.ev_server.models.entities.ChargingPaymentEntity
import fr.codetics.ev_server.repositories.CommandRepository
import fr.codetics.ev_server.repositories.ChargingPaymentRepository
import fr.codetics.ev_server.repositories.TransactionRepository
import fr.codetics.ev_server.security.PortalAccessToken
import java.time.Clock
import java.time.Instant
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException

@Service
class PortalSessionService(
    private val payments: ChargingPaymentRepository,
    private val commands: CommandRepository,
    private val transactions: TransactionRepository,
    private val lifecycle: ChargingPaymentLifecycle,
    private val db: Database,
    private val clock: Clock,
) {
    fun read(id: UUID, accessToken: String): PortalPaymentResponse {
        val order =
            payments.findById(id).orElse(null)
                ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, msg("sessions.not_found"))
        PortalAccessToken.verify(order.accessTokenHash, accessToken)
        return response(order)
    }

    fun stop(id: UUID, accessToken: String): PortalPaymentResponse =
        db.atomic {
            val order =
                db.lock<ChargingPaymentEntity>(id)
                    ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, msg("sessions.not_found"))
            PortalAccessToken.verify(order.accessTokenHash, accessToken)
            if (canStop(order, stopFailure(order))) {
                lifecycle.requestStop(order)
                payments.save(order)
                db.audit(order.tenantId, "public", "PUBLIC_SESSION_STOP", order.id.toString())
            }
            response(order)
        }

    internal fun stopFailure(order: ChargingPaymentEntity): String? {
        if (order.state != PaymentState.STOP_REQUESTED) return null
        val command = order.stopCommandId?.let { commands.findById(it).orElse(null) }
        return when (command?.state) {
            CommandState.QUEUED, CommandState.SENT -> null
            CommandState.SUCCEEDED -> {
                val accepted = command.result?.let { db.decode(it).path("status").asText() } == "Accepted"
                if (!accepted) return msg("checkout.stop_rejected")
                val until = (command.completedAt ?: order.updatedAt).plus(ChargingTimeouts.STOP_CONFIRMATION_WINDOW)
                if (Instant.now(clock).isBefore(until)) null else msg("checkout.stop_unconfirmed")
            }
            else -> msg("checkout.stop_unconfirmed")
        }
    }

    private fun canStop(order: ChargingPaymentEntity, failure: String?) =
        order.transactionId != null && (order.state == PaymentState.CHARGING || failure != null)

    private fun response(order: ChargingPaymentEntity): PortalPaymentResponse {
        val failure = stopFailure(order)
        val provisional =
            order.state in setOf(PaymentState.CHARGING, PaymentState.STOP_REQUESTED) &&
                order.transactionId?.let { transactions.findByTenantIdAndId(order.tenantId, it)?.softStopped } == true
        return PortalPaymentResponse(
            order.id,
            order.state,
            order.prepaidMinor,
            order.billedMinor,
            order.refundedMinor,
            order.currency,
            order.transactionId,
            failure ?: order.lastError ?: if (provisional) msg("checkout.waiting_final_meter") else null,
            canStop(order, failure),
        )
    }
}
