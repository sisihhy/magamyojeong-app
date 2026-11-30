package com.jsh.magamyojeong.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView
import com.jsh.magamyojeong.data.TaskStatus

/** Measured from magam-fairy-home-screen-recreated.html; CSS px map to dp/sp. */
object Palette {
    val primary = Color.rgb(51, 138, 255)
    val soft = Color.rgb(248, 248, 250)
    val ink = Color.rgb(32, 38, 48)
    val muted = Color.rgb(135, 138, 147)
    val red = Color.rgb(232, 78, 90)
    val green = Color.rgb(54, 119, 91)
    val amber = Color.rgb(184, 102, 18)
    val panel = Color.rgb(247, 248, 250)
    val line = Color.rgb(232, 235, 240)
    val navMuted = Color.rgb(135, 146, 162)
}

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

fun Context.rounded(color: Int, radius: Int = 16, stroke: Int? = null) =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

// XML로 생성된 뷰에 값과 상태 색상만 바인딩한다.
fun bindStatus(view: TextView, status: TaskStatus) {
    view.text = status.label
    val (text, fill) = when (status) {
        TaskStatus.NOT_STARTED -> Color.rgb(135,138,147) to Color.rgb(234,235,236)
        TaskStatus.IN_PROGRESS -> Color.rgb(0,170,210) to Color.rgb(244,247,251)
        TaskStatus.IN_REVIEW -> Palette.amber to Color.rgb(255,245,227)
        TaskStatus.DONE -> Color.rgb(0,140,81) to Color.rgb(224,248,233)
    }
    view.setTextColor(text)
    view.background = view.context.rounded(fill, 4)
}
fun dueText(task: com.jsh.magamyojeong.data.WorkTask): String =
    if (task.status == TaskStatus.DONE) "완료" else when (val days = com.jsh.magamyojeong.data.WorkPolicy.daysLeft(task)) {
        0L -> "오늘 마감"
        else -> if (days < 0) "${-days}일 지남" else "${days}일 남음"
    }
fun View.show(visible: Boolean) { visibility = if (visible) View.VISIBLE else View.GONE }
fun android.widget.EditText.setValue(value: String) {
    if (text.toString() != value) setText(value)
}

fun com.jsh.magamyojeong.databinding.ViewEmptyBinding.display(title: String, subtitle: String, visible: Boolean) {
    root.show(visible)
    emptyTitle.text = title
    emptySubtitle.text = subtitle
    emptySubtitle.show(subtitle.isNotEmpty())
}
