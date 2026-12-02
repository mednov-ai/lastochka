package ru.lastochka.payments.service

import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import ru.lastochka.common.Metadata
import ru.lastochka.common.error.conflict
import ru.lastochka.common.service.CommandService
import ru.lastochka.identity.service.StaffAccessService
import ru.lastochka.payments.dto.*
import ru.lastochka.payments.repo.AlfaTestAttemptQueries
import ru.lastochka.payments.utils.paymentDigest
import tools.jackson.databind.json.JsonMapper

@Service
class PaymentIssueService(
    private val payments: PaymentService,
    private val attempts: AlfaTestAttemptQueries,
    private val commands: CommandService,
    private val access: StaffAccessService,
    private val test: AlfaTestPaymentService,
    private val production: AlfaProductionPaymentService,
    private val json: JsonMapper,
    transactions: PlatformTransactionManager,
) {
    private val tx = TransactionTemplate(transactions)

    fun options(id: UUID?) = PaymentIssueOptions(when {
        test.availableForIssue() -> Metadata.AlfaConnection.TEST_ENVIRONMENT
        production.availableForIssue(id) -> Metadata.AlfaConnection.PRODUCTION_ENVIRONMENT
        else -> null
    })

    fun issue(actor: UUID, input: PaymentFormIssue): PaymentView {
        val hash = paymentDigest(json.writeValueAsBytes(input))
        val token = UUID.randomUUID()
        val prod = input.environment == Metadata.AlfaConnection.PRODUCTION_ENVIRONMENT
        val (id, created) = requireNotNull(tx.execute {
            commands.lockStudio()
            access.requirePaymentEdit(actor)
            attempts.replayIssue(input.commandKey, actor, hash)?.let { return@execute it to false }
            if (attempts.hasIssue(input.commandKey) || input.paymentId?.let(attempts::existsById) == true)
                conflict(Metadata.ErrorCodes.VERSION_CONFLICT)
            if (input.environment != options(input.paymentId).environment || (prod && !input.productionConfirmed))
                conflict(Metadata.Concept.PAYMENT_PROVIDER_NOT_CONFIGURED)
            val draft = payments.save(actor, input.paymentId, input.payment)
            val reserved = if (prod) production.reserve(actor, draft.id, draft.version)
                else test.reserve(actor, draft.id, draft.version)
            if (!reserved) conflict(Metadata.ErrorCodes.VERSION_CONFLICT)
            check(attempts.bindResult(draft.id, paymentDigest(token.toString().toByteArray())) == 1)
            attempts.recordIssue(input.commandKey, actor, hash, draft.id)
            draft.id to true
        })
        if (created) {
            if (prod) production.registerReserved(id, token) else test.registerReserved(id, token)
        }
        val value = payments.find(id)
        return if (prod) production.decorate(value) else test.decorate(value)
    }

    fun result(token: UUID): PaymentResult? {
        val row = attempts.findResult(paymentDigest(token.toString().toByteArray())) ?: return null
        val paid = row.operationState == Metadata.AlfaPayment.STATE_PAID
        val state = when (row.operationState) {
            Metadata.AlfaPayment.STATE_PAID, Metadata.AlfaPayment.STATE_CANCELLED, Metadata.AlfaPayment.STATE_DECLINED -> row.operationState
            else -> Metadata.Concept.PENDING
        }
        return PaymentResult(row.environment, state, row.purpose.takeIf { paid }, row.amountMinor.takeIf { paid })
    }
}
