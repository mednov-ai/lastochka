package ru.lastochka.payments.controller

import java.util.concurrent.atomic.LongAdder
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.http.ResponseEntity
import org.springframework.util.MultiValueMap
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import io.swagger.v3.oas.annotations.Parameter
import ru.lastochka.common.Metadata
import ru.lastochka.payments.service.AlfaCallbackService

@RestController
class AlfaCallbackController(private val callback: AlfaCallbackService) {
    private class Counts {
        val accepted = LongAdder()
        val rejected = LongAdder()
    }
    private val testCounts = Counts()
    private val productionCounts = Counts()
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = Metadata.AlfaPayment.POLL_MILLIS)
    fun reportActivity() {
        fun report(environment: String, counts: Counts, verifiedUnknown: Long = 0) {
            val accepted = counts.accepted.sumThenReset()
            val rejected = counts.rejected.sumThenReset()
            if (accepted != 0L || rejected != 0L || verifiedUnknown != 0L)
                log.info("Alfa callback environment={} accepted={} rejected={} verifiedUnknown={}", environment, accepted, rejected, verifiedUnknown)
        }
        report(Metadata.AlfaConnection.TEST_ENVIRONMENT, testCounts)
        report(Metadata.AlfaConnection.PRODUCTION_ENVIRONMENT, productionCounts, callback.drainVerifiedUnknownProduction())
    }

    @GetMapping(Metadata.AlfaPayment.CALLBACK)
    fun accept(@Parameter(hidden = true) @RequestParam params: MultiValueMap<String, String>): ResponseEntity<Void> =
        handle(params, false, testCounts)

    @GetMapping(Metadata.AlfaPayment.PRODUCTION_CALLBACK)
    fun acceptProduction(@Parameter(hidden = true) @RequestParam params: MultiValueMap<String, String>): ResponseEntity<Void> =
        handle(params, true, productionCounts)

    private fun handle(params: MultiValueMap<String, String>, prod: Boolean, counts: Counts): ResponseEntity<Void> {
        return if (callback.accept(params, prod)) {
            counts.accepted.increment()
            ResponseEntity.ok().build()
        } else {
            counts.rejected.increment()
            ResponseEntity.notFound().build()
        }
    }
}
