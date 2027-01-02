package com.tajuli.scanner.api

import com.google.gson.annotations.SerializedName
import com.tajuli.scanner.model.*
import retrofit2.http.GET
import retrofit2.http.Header
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal const val STATUS_PATH = "/api/v4/wallet/withdraw_status"

interface GateWalletApi {
    @GET(STATUS_PATH)
    suspend fun fees(@Header("KEY") key: String, @Header("Timestamp") time: Long,
                     @Header("SIGN") sign: String): List<GateFees?>
}

data class GateFees(
    val currency: String?,
    @SerializedName("withdraw_fix_on_chains") val fixed: Map<String, String?>?,
    @SerializedName("withdraw_percent_on_chains") val percentages: Map<String, String?>?,
    @SerializedName("withdraw_percent") val percent: String?,
    @SerializedName("withdraw_amount_mini") val minimum: String?,
    @SerializedName("withdraw_eachtime_limit") val maximum: String?
) {
    fun terms(code: String?): WithdrawalTerms? {
        val network = Network.fromGate(code) ?: return null
        fun Map<String, String?>?.match() = this?.entries
            ?.singleOrNull { Network.fromGate(it.key.uppercase()) == network }?.value
        // Never use a generic fixed fee or borrow a percentage from a different chain.
        val pct = if (percentages.isNullOrEmpty()) percent else percentages.match()
        val rate = pct?.takeIf { it.endsWith('%') }?.dropLast(1)?.tokenValue()?.movePointLeft(2)
        return WithdrawalTerms(TokenFee.parse(fixed.match(), rate?.toPlainString()), minimum, maximum)
    }
}

private fun ByteArray.hex() = buildString {
    val digits = "0123456789abcdef"
    for (b in this@hex) {
        append(digits[(b.toInt() and 255) shr 4])
        append(digits[b.toInt() and 15])
    }
}

// Two independent, foreground-only sessions. Never put keys in Settings or snapshots.
sealed class ReadSession {
    private var key: String? = null
    private var secret: ByteArray? = null
    val active: Boolean get() = synchronized(this) { key != null }

    @Synchronized fun enable(apiKey: String, apiSecret: String) {
        require(apiKey.isNotBlank() && apiSecret.isNotBlank())
        clear()
        key = apiKey
        secret = apiSecret.toByteArray()
    }

    @Synchronized fun clear() {
        secret?.fill(0)
        secret = null
        key = null
    }

    @Synchronized protected fun signed(algorithm: String, payload: String): Pair<String, String> {
        val mac = Mac.getInstance(algorithm)
        mac.init(SecretKeySpec(checkNotNull(secret), algorithm))
        return checkNotNull(key) to mac.doFinal(payload.toByteArray()).hex()
    }
}

class GateSession : ReadSession() {
    internal suspend fun fees(api: GateWalletApi): List<GateFees> {
        val time = System.currentTimeMillis() / 1000
        val emptyHash = MessageDigest.getInstance("SHA-512").digest(byteArrayOf()).hex()
        val (key, signature) = signed("HmacSHA512", "GET\n$STATUS_PATH\n\n$emptyHash\n$time")
        return api.fees(key, time, signature).filterNotNull()
    }
}
