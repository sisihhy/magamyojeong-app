package com.jsh.magamyojeong.data

/** Renew only lost local anonymous sessions. Network errors must keep the existing identity. */
object EmulatorSessionRecovery {
    private val staleCodes = setOf(
        "ERROR_INVALID_USER_TOKEN", "ERROR_USER_TOKEN_EXPIRED", "ERROR_USER_NOT_FOUND"
    )

    fun shouldRenew(
        emulator: Boolean,
        anonymous: Boolean,
        codes: List<String>,
        message: String,
    ): Boolean = emulator && anonymous &&
        (codes.any { it in staleCodes } || message.contains("[ INVALID_REFRESH_TOKEN ]") ||
            message.contains("[INVALID_REFRESH_TOKEN]"))
}
