package ru.lastochka.payments.utils

import java.security.MessageDigest
import java.util.HexFormat
import ru.lastochka.common.Metadata

internal fun paymentDigest(bytes: ByteArray): String =
    HexFormat.of().formatHex(MessageDigest.getInstance(Metadata.Protocol.SHA256).digest(bytes))
