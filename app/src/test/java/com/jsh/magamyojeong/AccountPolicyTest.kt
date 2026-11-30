package com.jsh.magamyojeong

import com.jsh.magamyojeong.data.AccountPolicy
import org.junit.Assert.*
import org.junit.Test

class AccountPolicyTest {
    @Test
    fun signupChecksNameEmailAndMatchingPassword() {
        assertNotNull(AccountPolicy.validate("team@example.com", "123456", " ", "123456"))
        assertNotNull(AccountPolicy.validate("not-an-email", "123456", "팀원", "123456"))
        assertNotNull(AccountPolicy.validate("a@example.com", "12345", "팀원", "12345"))
        assertNotNull(AccountPolicy.validate("a@example.com", "123456", "팀원", "654321"))
        assertNull(AccountPolicy.validate(" a@example.com ", "123456", "팀원", "123456"))
    }

    @Test
    fun loginRejectsMissingInputWithoutApplyingSignupOnlyRules() {
        assertNotNull(AccountPolicy.validate("a@example.com", ""))
        assertNotNull(AccountPolicy.validate("a@ example.com", "password"))
        assertNull(AccountPolicy.validate("a@example.com", "existing-password"))
    }
}
