package com.jsh.magamyojeong.ui

import androidx.core.widget.doAfterTextChanged
import com.jsh.magamyojeong.databinding.FragmentAccountBinding

/** 로그인 XML과 ViewBinding을 연결한다. 비밀번호는 뷰 저장 상태에 넣지 않는다. */
class AccountRenderer(private val vm: AppViewModel) {
    fun connect(b: FragmentAccountBinding) = with(b) {
        name.doAfterTextChanged { vm.authName = it.toString() }
        email.doAfterTextChanged { vm.authEmail = it.toString() }
        password.doAfterTextChanged { vm.authPassword = it.toString() }
        confirm.doAfterTextChanged { vm.authConfirm = it.toString() }
        submit.setOnClickListener { vm.submitAccount() }
        switchMode.setOnClickListener {
            vm.changeAuthMode(if (vm.authMode == AuthMode.SIGN_UP) AuthMode.LOGIN else AuthMode.SIGN_UP)
        }
    }
    fun render(b: FragmentAccountBinding) = with(b) {
        val signup = vm.authMode == AuthMode.SIGN_UP
        heading.text = if (signup) "마감요정과\n함께 시작해요" else "다시 만나 반가워요,\n로그인해 주세요"
        intro.text = if (signup) "나만의 계정으로 팀 프로젝트에 참여해 보세요." else "우리 팀의 프로젝트와 업무를 이어서 확인해요."
        nameGroup.show(signup); confirmGroup.show(signup)
        name.setValue(vm.authName); email.setValue(vm.authEmail)
        password.setValue(vm.authPassword); confirm.setValue(vm.authConfirm)
        password.hint = if (signup) "6자 이상 입력하세요" else "비밀번호를 입력하세요"
        listOf(name, email, password, confirm, submit, switchMode).forEach { it.isEnabled = !vm.busy }
        error.text = vm.authError
        error.show(vm.authError.isNotBlank())
        submit.text = if (vm.busy) "연결 중…" else if (signup) "회원가입" else "로그인"
        submit.contentDescription = if (signup) "회원가입 제출" else "로그인 제출"
        switchHint.text = if (signup) "이미 계정이 있나요?  " else "아직 계정이 없나요?  "
        switchMode.text = if (signup) "로그인" else "회원가입"
        switchMode.contentDescription = if (signup) "로그인 화면으로" else "회원가입 화면으로"
    }
}
