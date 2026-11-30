package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentTaskDetailBinding

class TaskDetailFragment : ScreenFragment() {
    private var binding: FragmentTaskDetailBinding? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentTaskDetailBinding.inflate(inflater, container, false)

        return binding!!.root
    }
    override fun bindScreen() { binding?.let { renderer.taskDetail(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
