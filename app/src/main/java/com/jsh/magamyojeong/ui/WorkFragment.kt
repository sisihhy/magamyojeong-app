package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentWorkBinding

class WorkFragment : ScreenFragment() {
    private var binding: FragmentWorkBinding? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentWorkBinding.inflate(inflater, container, false)
        binding!!.search.setValue(vm.workQuery)
        binding!!.search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { vm.workQuery=s.toString(); binding?.let { renderer.work(it) } }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        binding!!.filterToggle.setOnClickListener { binding?.let { it.advancedFilters.show(it.advancedFilters.visibility!=View.VISIBLE) } }

        return binding!!.root
    }
    override fun bindScreen() { binding?.let { renderer.work(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
