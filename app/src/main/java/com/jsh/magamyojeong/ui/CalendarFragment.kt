package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jsh.magamyojeong.databinding.FragmentCalendarBinding

class CalendarFragment : ScreenFragment() {
    private var binding: FragmentCalendarBinding? = null
    private val calendarRenderer by lazy { CalendarRenderer(vm) }
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        binding = FragmentCalendarBinding.inflate(inflater, container, false)

        return binding!!.root
    }
    override fun bindScreen() { binding?.let { calendarRenderer.render(it) } }
    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
