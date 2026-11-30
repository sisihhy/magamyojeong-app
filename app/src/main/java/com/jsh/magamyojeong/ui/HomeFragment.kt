package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentHomeBinding

class HomeFragment : ScreenFragment() {
    private var binding: FragmentHomeBinding? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentHomeBinding.inflate(inflater, container, false)

        return binding!!.root
    }
    override fun bindScreen() { binding?.let { renderer.home(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
