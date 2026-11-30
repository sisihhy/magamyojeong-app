package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentOverviewBinding

class OverviewFragment : ScreenFragment() {
    private var binding: FragmentOverviewBinding? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentOverviewBinding.inflate(inflater, container, false)

        return binding!!.root
    }
    override fun bindScreen() { binding?.let { renderer.overview(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
