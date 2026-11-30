package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentMaterialsBinding

class MaterialsFragment : ScreenFragment() {
    private var binding: FragmentMaterialsBinding? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentMaterialsBinding.inflate(inflater, container, false)
        renderer.connectMaterialSearch(binding!!)
        return binding!!.root
    }
    override fun bindScreen() { binding?.let { renderer.materials(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
