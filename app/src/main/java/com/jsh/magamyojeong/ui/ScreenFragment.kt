package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.MainActivity

/** 화면 공통 생명주기와 스크롤 복원만 공유한다. 화면 XML은 각 Fragment가 바인딩한다. */
abstract class ScreenFragment : Fragment() {
    protected val vm by lazy { ViewModelProvider(requireActivity())[AppViewModel::class.java] }
    protected val renderer by lazy { ScreenRenderer(requireActivity() as MainActivity, vm) }
    private var positionKey = ""
    protected abstract fun bindScreen()
    private fun key() = "${vm.user?.id}:${vm.authMode}:${vm.page}:${vm.projectId}:${vm.tab}:${vm.taskId}:${vm.materialId}:${vm.scopeMine}:${vm.statusFilter}:${vm.materialFilter}:${vm.materialScopeMine}:${vm.teamMemberFilter}"
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        refresh()
    }
    fun refresh() {
        val root = view ?: return
        val scroll = (root as? ScrollView) ?: root.findViewById<ScrollView>(R.id.screen_scroll) ?: return
        // Reserve the floating navigation bar's area so scrolled actions cannot receive
        // taps underneath a different tab (including accessibility scroll-to actions).
        (scroll.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { params ->
            val bottom = if (vm.user != null && vm.page != Page.OVERVIEW && vm.page != Page.INBOX && vm.page != Page.TASK) requireContext().dp(88) else 0
            if (params.bottomMargin != bottom) {
                params.bottomMargin = bottom
                scroll.layoutParams = params
            }
        }
        val next = key()
        if (positionKey.isNotEmpty() && positionKey != next) vm.scrollPositions[positionKey] = scroll.scrollY
        val switching = positionKey != next
        positionKey = next
        bindScreen()
        if (switching) scroll.post {
            if (view === root && positionKey == next) scroll.scrollTo(0, vm.scrollPositions[next] ?: 0)
        }
    }
    override fun onDestroyView() {
        val root = view
        ((root as? ScrollView) ?: root?.findViewById(R.id.screen_scroll))?.let {
            if (positionKey.isNotEmpty()) vm.scrollPositions[positionKey] = it.scrollY
        }
        positionKey = ""
        super.onDestroyView()
    }
}
