package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentMaterialDetailBinding

class MaterialDetailFragment : ScreenFragment() {
    private var binding: FragmentMaterialDetailBinding? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentMaterialDetailBinding.inflate(inflater, container, false)

        return binding!!.root
    }
    override fun bindScreen() { binding?.let { renderer.materialDetail(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
