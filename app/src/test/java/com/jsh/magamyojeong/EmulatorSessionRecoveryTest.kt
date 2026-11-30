package com.jsh.magamyojeong

import com.jsh.magamyojeong.data.EmulatorSessionRecovery
import org.junit.Assert.*
import org.junit.Test

class EmulatorSessionRecoveryTest {
    @Test fun lostLocalRefreshTokenCanRenew() {
        assertTrue(EmulatorSessionRecovery.shouldRenew(true,true,emptyList(),"An internal error has occurred. [ INVALID_REFRESH_TOKEN ]"))
        assertTrue(EmulatorSessionRecovery.shouldRenew(true,true,listOf("ERROR_USER_TOKEN_EXPIRED"),""))
        assertTrue(EmulatorSessionRecovery.shouldRenew(true,true,listOf("ERROR_USER_NOT_FOUND"),""))
    }
    @Test fun productionAndNamedAccountsNeverReset() {
        assertFalse(EmulatorSessionRecovery.shouldRenew(false,true,listOf("ERROR_INVALID_USER_TOKEN"),"[ INVALID_REFRESH_TOKEN ]"))
        assertFalse(EmulatorSessionRecovery.shouldRenew(true,false,listOf("ERROR_INVALID_USER_TOKEN"),"[ INVALID_REFRESH_TOKEN ]"))
    }
    @Test fun networkDisabledAndUnrelatedErrorsPreserveIdentity() {
        listOf("ERROR_NETWORK_REQUEST_FAILED","ERROR_USER_DISABLED","ERROR_TOO_MANY_REQUESTS","ERROR_INTERNAL_ERROR").forEach {
            assertFalse(EmulatorSessionRecovery.shouldRenew(true,true,listOf(it),"server unavailable"))
        }
    }
}
