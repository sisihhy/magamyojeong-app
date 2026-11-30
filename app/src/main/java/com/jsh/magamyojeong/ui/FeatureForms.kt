package com.jsh.magamyojeong.ui

import android.app.DatePickerDialog
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.jsh.magamyojeong.MainActivity
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.databinding.DialogItemFormBinding
import com.jsh.magamyojeong.databinding.ItemPollOptionFormBinding
import java.time.LocalDateTime

/** XML fields stay independent from the persistence layer for later design changes. */
class FeatureForms(private val activity: MainActivity, private val vm: AppViewModel) {
    private fun timeButton(view: TextView, key: String, label: String) {
        val parent=view.parent as android.widget.LinearLayout
        // Rebinding an optional deadline must not add another time selector.
        val tag="time-chips-$key"
        parent.findViewWithTag<android.view.View>(tag)?.let { parent.removeView(it) }
        val selector=android.widget.LinearLayout(activity).apply { orientation=android.widget.LinearLayout.VERTICAL; this.tag=tag }
        val date= com.google.android.material.button.MaterialButton(activity).apply { text="날짜 선택" }
        val scroll=android.widget.HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled=false }
        val chips=com.google.android.material.chip.ChipGroup(activity).apply { isSingleSelection=true; isSelectionRequired=true; isSingleLine=true }
        scroll.addView(chips);selector.addView(date);selector.addView(scroll)
        parent.addView(selector,parent.indexOfChild(view)+1)
        fun selected()=vm.fields[key]?.takeIf { it.isNotBlank() }?.let { java.time.LocalDateTime.parse(it) }
            ?: java.time.LocalDateTime.now(KOREA_ZONE).withSecond(0).withNano(0)
        fun refresh() {
            view.text=vm.fields[key]?.takeIf { it.isNotBlank() }?.let { "$label · ${FeaturePolicy.timeLabel(FeaturePolicy.timestamp(it))}" } ?: label
            date.text=selected().toLocalDate().toString()+" · 날짜 변경"
        }
        fun renderTimes() {
            chips.setOnCheckedStateChangeListener(null);chips.removeAllViews()
            val current=selected().toLocalTime()
            val times=((0..47).map { java.time.LocalTime.of(it/2,if(it%2==0) 0 else 30) } + current).distinct().sorted()
            times.forEach { time ->
                chips.addView(com.google.android.material.chip.Chip(activity).apply {
                    id=android.view.View.generateViewId();text=time.toString();isCheckable=true;isChecked=time==current
                    chipCornerRadius=activity.dp(100).toFloat()
                    chipBackgroundColor=android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(Palette.ink,android.graphics.Color.WHITE))
                    setTextColor(android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(android.graphics.Color.WHITE,Palette.ink)))
                    chipStrokeWidth=activity.dp(1).toFloat()
                    chipStrokeColor=android.content.res.ColorStateList.valueOf(0xFFDBDCDF.toInt())
                    isCheckedIconVisible=false;minHeight=activity.dp(40)
                    setOnClickListener { vm.fields[key]=selected().withHour(time.hour).withMinute(time.minute).toString();refresh();scroll.smoothScrollTo((left-activity.dp(60)).coerceAtLeast(0),0) }
                })
            }
            chips.post { val checked=chips.findViewById<android.view.View>(chips.checkedChipId);if(checked!=null) scroll.smoothScrollTo((checked.left-activity.dp(60)).coerceAtLeast(0),0) }
        }
        date.setOnClickListener {
            val value=selected()
            DatePickerDialog(activity,{ _,year,month,day ->
                vm.fields[key]=value.withYear(year).withMonth(1).withDayOfMonth(1).withMonth(month+1).withDayOfMonth(day).toString()
                refresh();renderTimes()
            },value.year,value.monthValue-1,value.dayOfMonth).show()
        }
        // The label expands/collapses the inline chips; time selection never opens a dialog.
        selector.show(true)
        view.setOnClickListener { selector.show(selector.visibility!=View.VISIBLE) }
        refresh();renderTimes()
    }
    fun bind(kind: Form, b: DialogItemFormBinding) {
        val material=kind==Form.MATERIAL
        b.materialOptions.show(material);b.eventOptions.show(kind==Form.EVENT);b.pollOptions.show(kind==Form.POLL)
        b.materialSource.adapter=ArrayAdapter(activity,android.R.layout.simple_spinner_dropdown_item,listOf("파일","링크"))
        b.materialSource.setSelection(if(vm.fields["sourceType"]=="LINK") 1 else 0)
        b.materialSource.isEnabled=vm.editingMaterial==null
        fun materialFields() {
            val link=vm.fields["sourceType"]=="LINK"
            b.linkUrl.show(material && link)
            b.fileGroup.show(kind==Form.COMPLETE || (material && !link && vm.editingMaterial==null))
        }
        b.materialSource.onItemSelectedListener=object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?,view: View?,position: Int,id: Long) {
                if(material) vm.fields["sourceType"]=if(position==1) "LINK" else "FILE"
                materialFields()
            }
        }
        b.linkUrl.setText(vm.fields["linkUrl"].orEmpty());b.linkUrl.doAfterTextChanged { vm.fields["linkUrl"]=it.toString() }
        materialFields()
        if(kind==Form.EVENT) {
            timeButton(b.eventStart,"startAt","시작 시간")
            timeButton(b.eventEnd,"endAt","종료 시간")
        }
        if(kind==Form.POLL) {
            fun options() {
                b.optionContainer.removeAllViews()
                val count=vm.fields["optionCount"]?.toIntOrNull() ?: 2
                repeat(count) { i ->
                    val row=ItemPollOptionFormBinding.inflate(activity.layoutInflater,b.optionContainer,false)
                    row.optionTitle.text="후보 ${i+1}"
                    timeButton(row.optionStart,"option${i}Start","시작")
                    timeButton(row.optionEnd,"option${i}End","종료")
                    b.optionContainer.addView(row.root)
                }
                b.addOption.isEnabled=count<5
                b.removeOption.isEnabled=count>2
            }
            options()
            b.addOption.setOnClickListener {
                val count=vm.fields["optionCount"]?.toIntOrNull() ?: 2
                if(count<5) {
                    val start=LocalDateTime.parse(vm.fields["option${count-1}Start"]!!).plusDays(1)
                    vm.fields["option${count}Start"]=start.toString();vm.fields["option${count}End"]=start.plusHours(1).toString()
                    vm.fields["optionCount"]=(count+1).toString();options()
                }
            }
            b.removeOption.setOnClickListener {
                val count=vm.fields["optionCount"]?.toIntOrNull() ?: 2
                if(count>2) { vm.fields.remove("option${count-1}Start");vm.fields.remove("option${count-1}End");vm.fields["optionCount"]=(count-1).toString();options() }
            }
            timeButton(b.pollCloses,"closesAt","응답 마감 설정 (선택)")
            b.clearCloses.setOnClickListener { vm.fields.remove("closesAt");timeButton(b.pollCloses,"closesAt","응답 마감 설정 (선택)") }
        }
    }
}
