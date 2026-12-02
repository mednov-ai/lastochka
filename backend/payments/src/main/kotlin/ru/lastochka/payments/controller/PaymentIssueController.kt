package ru.lastochka.payments.controller

import java.util.UUID
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import ru.lastochka.common.Metadata
import ru.lastochka.identity.service.LoginSessionService
import ru.lastochka.payments.alfa.AlfaPaymentCompatibility
import ru.lastochka.payments.dto.PaymentFormIssue
import ru.lastochka.payments.dto.PaymentResult
import ru.lastochka.payments.service.PaymentIssueService

@RestController
class PaymentIssueController(
    private val service: PaymentIssueService,
    private val login: LoginSessionService,
    private val compatibility: AlfaPaymentCompatibility,
) {
    @GetMapping(Metadata.AlfaPayment.ISSUE_OPTIONS)
    fun issueOptions(@RequestParam(required = false) paymentId: UUID?) = service.options(paymentId)

    @PostMapping(Metadata.AlfaPayment.FORM_ISSUE)
    fun issueFromForm(auth: Authentication, @RequestHeader(name = "X-Lastochka-Payment-Contract") contract: String,
                      @RequestBody input: PaymentFormIssue): ru.lastochka.payments.dto.PaymentView {
        compatibility.requireProductionClient(contract)
        return service.issue(login.accountId(auth), input)
    }

    @GetMapping(Metadata.AlfaPayment.PUBLIC_RESULT)
    fun paymentResult(@PathVariable token: String): ResponseEntity<PaymentResult> {
        val id = runCatching { UUID.fromString(token) }.getOrNull()
        val result = id?.takeIf { it.toString().equals(token, ignoreCase = true) }?.let(service::result)
        val response = if (result == null) ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND) else ResponseEntity.ok()
        return response.cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer").body(result)
    }
}
