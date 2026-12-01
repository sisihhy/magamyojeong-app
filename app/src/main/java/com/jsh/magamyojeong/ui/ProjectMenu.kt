package com.jsh.magamyojeong.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.jsh.magamyojeong.data.Project

internal fun showProjectMenu(anchor: View, vm: AppViewModel, project: Project) {
    if (project.createdBy != vm.user?.id) return
    val context = anchor.context
    val sheet = BottomSheetDialog(context)
    val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(20), context.dp(8), context.dp(20), context.dp(24))
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadii = FloatArray(8) { if (it < 4) context.dp(24).toFloat() else 0f }
        }
    }
    content.addView(View(context).apply { background = context.rounded(0xFFDCDCDC.toInt(), 2) },
        LinearLayout.LayoutParams(context.dp(40), context.dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = context.dp(16)
        })
    content.addView(TextView(context).apply {
        text = project.projectName; textSize = 14f; setTextColor(Palette.muted)
        gravity = Gravity.CENTER; setPadding(0, 0, 0, context.dp(16))
    }, LinearLayout.LayoutParams(-1, -2))
    val actions = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = context.rounded(0xFFF7F7F9.toInt(), 10)
        clipToOutline = true
    }
    fun row(label: String, destructive: Boolean = false, action: () -> Unit) = TextView(context).apply {
        text = label; textSize = 16f; gravity = Gravity.CENTER
        setTextColor(if (destructive) Palette.red else Palette.ink)
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        minHeight = context.dp(52); isClickable = true; isFocusable = true
        val ripple = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        setBackgroundResource(ripple.resourceId)
        setOnClickListener { sheet.dismiss(); action() }
    }
    fun divider() = actions.addView(View(context).apply { setBackgroundColor(0xFFEAEAEC.toInt()) }, LinearLayout.LayoutParams(-1, context.dp(1)))
    actions.addView(row("프로젝트 수정") { vm.editProject(project) }, LinearLayout.LayoutParams(-1, -2))
    divider()
    actions.addView(row(if (project.isCompleted) "다시 진행하기" else "완료하고 보관") {
        AlertDialog.Builder(context)
            .setTitle(if (project.isCompleted) "프로젝트를 다시 열까요?" else "프로젝트를 완료할까요?")
            .setMessage(if (project.isCompleted) "진행 중 탭으로 이동해요." else "완료 탭에 보관하며 업무와 자료를 계속 조회할 수 있어요.")
            .setNegativeButton("취소", null)
            .setPositiveButton("확인") { _, _ -> vm.changeProjectStatus(project, if (project.isCompleted) "ACTIVE" else "COMPLETED") }.show()
    }, LinearLayout.LayoutParams(-1, -2))
    divider()
    actions.addView(row("프로젝트 삭제", destructive = true) {
        AlertDialog.Builder(context).setTitle("프로젝트 삭제")
            .setMessage("‘${project.projectName}’을 모든 팀원의 프로젝트 목록에서 삭제할까요? 초대코드로 더 이상 참여할 수 없어요. 기존 기록과 파일은 서버에 보존돼요.")
            .setNegativeButton("취소", null)
            .setPositiveButton("삭제") { _, _ -> vm.changeProjectStatus(project, "DELETED") }.show()
    }, LinearLayout.LayoutParams(-1, -2))
    content.addView(actions, LinearLayout.LayoutParams(-1, -2))
    val closeGroup = LinearLayout(context).apply {
        background = context.rounded(0xFFF7F7F9.toInt(), 10); clipToOutline = true
        addView(row("닫기") {}, LinearLayout.LayoutParams(-1, -2))
    }
    content.addView(closeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(8) })
    sheet.setContentView(content)
    sheet.setOnShowListener {
        sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(Color.TRANSPARENT)
        sheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }
    sheet.show()
}
