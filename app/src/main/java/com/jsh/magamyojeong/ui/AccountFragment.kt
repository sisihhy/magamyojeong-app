package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentAccountBinding

class AccountFragment : ScreenFragment() {
    private var binding: FragmentAccountBinding? = null
    private val accountRenderer by lazy { AccountRenderer(vm) }
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentAccountBinding.inflate(inflater, container, false)
        accountRenderer.connect(binding!!)
        return binding!!.root
    }
    override fun bindScreen() { binding?.let { accountRenderer.render(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
