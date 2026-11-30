package com.jsh.magamyojeong.ui

import android.content.res.ColorStateList
import android.view.ContextThemeWrapper
import android.view.WindowManager
import android.widget.ArrayAdapter
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.jsh.magamyojeong.MainActivity
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.databinding.DialogAssigneesBinding

class TaskFormUi(private val activity: MainActivity, private val vm: AppViewModel) {
    fun selectAssignees(onSelected: () -> Unit) {
        val themed = ContextThemeWrapper(activity, R.style.ThemeOverlay_Magam_Neutral)
        val sheet = BottomSheetDialog(themed)
        val b = DialogAssigneesBinding.inflate(activity.layoutInflater)
        val selected = vm.fields["assigneeIds"].orEmpty().split(",").filter { it.isNotBlank() }.toMutableSet()
        var shown = vm.currentMembers
        fun count() { b.applyAssignees.text = "선택 완료 (${selected.size}명)"; b.applyAssignees.isEnabled = selected.size in 1..8 }
        fun render(query: String) {
            shown = vm.currentMembers.filter { it.name.contains(query, ignoreCase = true) }
            b.memberChoices.adapter = ArrayAdapter(themed, android.R.layout.simple_list_item_multiple_choice, shown.map { it.name })
            shown.forEachIndexed { index, member -> b.memberChoices.setItemChecked(index, member.userId in selected) }
            count()
        }
        b.memberSearch.doAfterTextChanged { render(it.toString()) }
        b.memberChoices.setOnItemClickListener { _, _, position, _ ->
            val member = shown[position]
            if (b.memberChoices.isItemChecked(position)) {
                if (selected.size < 8) selected.add(member.userId) else b.memberChoices.setItemChecked(position, false)
            } else selected.remove(member.userId)
            count()
        }
        b.applyAssignees.setOnClickListener {
            vm.fields["assigneeIds"] = selected.joinToString(",")
            onSelected()
            sheet.dismiss()
        }
        b.root.isFocusableInTouchMode = true
        b.root.requestFocus()
        render("")
        sheet.setContentView(b.root)
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        sheet.show()
        sheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }

    companion object {
        fun switchTrack() = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(0xFF171719.toInt(), 0xFFEAEBEC.toInt()))
    }
}
