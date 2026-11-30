package com.jsh.magamyojeong.data

object AccountPolicy {
    fun validate(
        email: String,
        password: String,
        name: String? = null,
        confirm: String? = null,
    ): String? =
        when {
            name != null && name.trim().length !in 1..30 -> "이름은 1~30자로 입력해 주세요."
            email.trim().length > 254 ||
                !email.trim().matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) ->
                "올바른 이메일을 입력해 주세요."
            password.isEmpty() -> "비밀번호를 입력해 주세요."
            name != null && password.length < 6 -> "비밀번호는 6자 이상 입력해 주세요."
            name != null && password != confirm -> "비밀번호가 일치하지 않아요."
            else -> null
        }
}
