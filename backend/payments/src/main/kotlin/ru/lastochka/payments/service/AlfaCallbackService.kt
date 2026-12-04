package ru.lastochka.payments.service

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Clock
import java.util.Base64
import java.util.HexFormat
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.lastochka.common.Metadata
import ru.lastochka.payments.alfa.AlfaConfigurationService
import ru.lastochka.payments.alfa.AlfaProductionPolicy
import ru.lastochka.payments.repo.AlfaTestAttemptQueries

/** Bank GET callback: the query string and signature must never be logged. */
@Service
class AlfaCallbackService(
    private val attempts: AlfaTestAttemptQueries,
    private val config: AlfaConfigurationService,
    private val clock: Clock,
    @Value(Metadata.AlfaPayment.CALLBACK_SETTING) private val confirmed: Boolean,
    @Value(Metadata.AlfaPayment.CALLBACK_SECRET_SETTING) private val secretFile: String,
    private val policy: AlfaProductionPolicy,
    @Value(Metadata.AlfaPayment.PROD_CALLBACK_SECRET) private val prodSecret: String = "",
) {
    private var windowMinute = Long.MIN_VALUE
    private val windowRequests = mutableMapOf<Boolean, Int>()

    private val verifiedUnknownProduction = AtomicLong()

    fun drainVerifiedUnknownProduction(): Long = verifiedUnknownProduction.getAndSet(0)

    @Synchronized
    private fun withinLimit(prod: Boolean): Boolean {
        val minute = clock.instant().epochSecond / Metadata.AlfaPayment.SECONDS_PER_MINUTE
        if (minute != windowMinute) { windowMinute = minute; windowRequests.clear() }
        val count = (windowRequests[prod] ?: 0) + 1
        windowRequests[prod] = count
        return count <= Metadata.AlfaPayment.CALLBACK_MAX_REQUESTS
    }

    @Transactional
    fun accept(params: Map<String, List<String>>, prod: Boolean = false): Boolean {
        val enabled = if (prod) policy.callbackAllowed() else confirmed
        val signingFile = if (prod) prodSecret else secretFile
        if (!enabled || signingFile.isBlank() || !withinLimit(prod)) return false
        if (params.size !in Metadata.AlfaPayment.CALLBACK_MIN_PARAMS..Metadata.AlfaPayment.CALLBACK_MAX_PARAMS || params.values.any { it.size != 1 } ||
            params.entries.sumOf { it.key.length + it.value.first().length } > Metadata.AlfaPayment.CALLBACK_MAX_LENGTH) return false
        if (params.keys.any { !it.matches(Regex(Metadata.AlfaPayment.PARAM_NAME_PATTERN)) } ||
            params.values.flatten().any { value -> value.length > Metadata.AlfaPayment.CALLBACK_MAX_VALUE || value.any { it == ';' || it.isISOControl() } }) return false
        val checksum = params["checksum"]?.singleOrNull() ?: return false
        if (!checksum.matches(Regex(Metadata.AlfaPayment.CHECKSUM_PATTERN))) return false
        if (!prod && runCatching { config.activeVersion() }.getOrNull() == null) return false
        val key = signingKey(signingFile) ?: return false
        val otherFile = when {
            prod -> secretFile
            policy.callbackAllowed() || policy.productionAllowed() -> prodSecret
            else -> ""
        }
        if (otherFile.isNotBlank()) {
            val other = signingKey(otherFile)
            if (other != null) {
                val shared = MessageDigest.isEqual(key, other)
                other.fill(0)
                if (shared) { key.fill(0); return false }
            }
        }
        val supplied = HexFormat.of().parseHex(checksum)
        val expected = try { checksum(params.mapValues { it.value.single() }, key) }
        finally { key.fill(0) }
        if (!MessageDigest.isEqual(supplied, expected)) return false
        return schedule(params, supplied, prod)
    }

    private fun signingKey(path: String): ByteArray? = try {
            val file = Path.of(path)
            require(Files.isRegularFile(file) && Files.size(file) in 1..Metadata.AlfaPayment.SECRET_MAX_BYTES)
            Base64.getDecoder().decode(Files.readString(file).trim()).also { require(it.size in Metadata.AlfaPayment.KEY_MIN_BYTES..Metadata.AlfaPayment.KEY_MAX_BYTES) }
        } catch (_: Exception) { null }

    private fun schedule(params: Map<String, List<String>>, supplied: ByteArray, prod: Boolean): Boolean {
        val orderNumber = params["orderNumber"]?.singleOrNull() ?: return false
        val orderId = params["mdOrder"]?.singleOrNull() ?: return false
        if (params["operation"]?.singleOrNull().isNullOrBlank() || params["status"]?.singleOrNull() !in setOf("0", "1")) return false
        val row = attempts.findByOrderNumber(orderNumber)
        if (row == null) {
            if (prod) verifiedUnknownProduction.incrementAndGet()
            return false
        }
        val environment = if (prod) Metadata.AlfaConnection.PRODUCTION_ENVIRONMENT else Metadata.AlfaConnection.TEST_ENVIRONMENT
        if (row.environment != environment) return false
        if (row.orderId != null && row.orderId != orderId) return false
        val digest = HexFormat.of().formatHex(MessageDigest.getInstance(Metadata.Protocol.SHA256).digest(supplied))
        if (attempts.acceptCallback(digest, row.paymentId) == 1) {
            check(attempts.scheduleCallback(row.paymentId, clock.instant()) == 1)
        }
        return true
    }

    companion object {
        /** Names are sorted exactly as in the bank's callback guide, including trailing semicolon. */
        fun checksum(params: Map<String, String>, key: ByteArray): ByteArray {
            val content = params.filterKeys { it != "checksum" }.toSortedMap().entries
                .joinToString("") { "${it.key};${it.value};" }
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(content.toByteArray(StandardCharsets.UTF_8))
        }
    }
}
