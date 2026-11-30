package com.jsh.magamyojeong.ui

import android.graphics.Color
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.databinding.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object CalendarDays {
    fun cells(month: YearMonth): List<LocalDate> {
        val first = month.atDay(1)
        val start = first.minusDays((first.dayOfWeek.value % 7).toLong())
        val count = (((first.dayOfWeek.value % 7) + month.lengthOfMonth() + 6) / 7) * 7
        return (0 until count).map { start.plusDays(it.toLong()) }
    }
}

/** 날짜 계산은 유지하고 XML 캘린더와 RecyclerView에 연결한다. */
class CalendarRenderer(private val vm: AppViewModel) {
    fun render(b: FragmentCalendarBinding) = with(b) {
        month.text = "${vm.calendarMonth.year}년 ${vm.calendarMonth.monthValue}월"
        today.setOnClickListener {
            vm.calendarDay = LocalDate.now(KOREA_ZONE)
            vm.calendarMonth = YearMonth.from(vm.calendarDay)
            vm.changed()
        }
        previousMonth.setOnClickListener { moveMonth(-1) }
        nextMonth.setOnClickListener { moveMonth(1) }
        if (calendarDays.adapter == null) {
            calendarDays.layoutManager = GridLayoutManager(root.context, 7)
            calendarDays.isNestedScrollingEnabled = false
            calendarDays.itemAnimator = null
            calendarDays.adapter = CalendarDayAdapter(vm)
        }
        (calendarDays.adapter as CalendarDayAdapter).apply {
            days = CalendarDays.cells(vm.calendarMonth); notifyDataSetChanged()
        }
        val chips = listOf(calendarAll, calendarMine, calendarMeeting)
        val labels = listOf("전체", "내 업무", "회의")
        calendarFilters.setOnCheckedStateChangeListener(null)
        calendarFilters.check(chips[labels.indexOf(vm.calendarFilter).coerceAtLeast(0)].id)
        calendarFilters.setOnCheckedStateChangeListener { _, ids ->
            vm.calendarFilter = labels[chips.indexOfFirst { it.id in ids }.coerceAtLeast(0)]
            vm.changed()
        }
        selectedDate.text = vm.calendarDay.format(DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN))
        val tasks = if (vm.calendarFilter == "회의") emptyList() else WorkPolicy.ordered(vm.currentTasks.filter {
            WorkPolicy.localDay(it.dueDate) == vm.calendarDay && (vm.calendarFilter != "내 업무" || it.isAssigned(vm.user?.id))
        })
        val events=if(vm.calendarFilter=="내 업무") emptyList() else vm.currentEvents.filter {
            FeaturePolicy.eventOnDay(it,vm.calendarDay) && (vm.calendarFilter!="회의" || it.eventType=="MEETING")
        }.sortedBy { it.startAt }
        summary.text = "마감 업무 ${tasks.size}개 · 일정 ${events.size}개"
        emptyEvents.display("등록된 일정이 없어요", "", tasks.isEmpty() && events.isEmpty())
        scheduleItems.removeAllViews()
        events.forEach { event ->
            val row=com.google.android.material.button.MaterialButton(root.context).apply {
                text="${if(event.eventType=="MEETING") "확정 회의" else "일정"} · ${event.title}\n${FeaturePolicy.timeLabel(event.startAt)} ~ ${FeaturePolicy.timeLabel(event.endAt)}"
                isAllCaps=false
                backgroundTintList=android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
                setTextColor(Palette.ink)
                strokeWidth=0
                cornerRadius=0
                gravity=android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
                textAlignment=android.view.View.TEXT_ALIGNMENT_VIEW_START
                setOnClickListener { (root.context as com.jsh.magamyojeong.MainActivity).planner.event(event) }
            }
            scheduleItems.addView(row)
        }
        eventList.showTasks(vm, tasks)
    }
    private fun moveMonth(shift: Long) {
        vm.calendarMonth = vm.calendarMonth.plusMonths(shift)
        vm.calendarDay = vm.calendarMonth.atDay(vm.calendarDay.dayOfMonth.coerceAtMost(vm.calendarMonth.lengthOfMonth()))
        vm.changed()
    }
}

class CalendarDayAdapter(private val vm: AppViewModel) : RecyclerView.Adapter<CalendarDayAdapter.Holder>() {
    var days: List<LocalDate> = emptyList()
    class Holder(val binding: ItemCalendarDayBinding) : RecyclerView.ViewHolder(binding.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemCalendarDayBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    override fun getItemCount() = days.size
    override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
        val date = days[position]
        val selected = date == vm.calendarDay
        root.background = root.context.rounded(if (selected) Palette.soft else Color.TRANSPARENT, 13)
        root.contentDescription = "$date 선택"
        root.isFocusable = true
        dayNumber.text = date.dayOfMonth.toString()
        dayNumber.setTextColor(when {
            selected -> Color.WHITE
            YearMonth.from(date) != vm.calendarMonth -> Color.rgb(188,196,207)
            date.dayOfWeek.value == 7 -> Palette.red
            else -> Palette.ink
        })
        dayNumber.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        dayNumber.background = root.context.rounded(if (selected) Palette.ink else Color.TRANSPARENT, 16)
        eventDot.background = root.context.rounded(if (((vm.calendarFilter!="회의" && vm.currentTasks.any { WorkPolicy.localDay(it.dueDate)==date && (vm.calendarFilter!="내 업무" || it.isAssigned(vm.user?.id)) }) ||
            (vm.calendarFilter!="내 업무" && vm.currentEvents.any { FeaturePolicy.eventOnDay(it,date) && (vm.calendarFilter!="회의" || it.eventType=="MEETING") }))) Palette.ink else Color.TRANSPARENT, 2)
        root.setOnClickListener { vm.calendarDay = date; vm.calendarMonth = YearMonth.from(date); vm.changed() }
    }
}
