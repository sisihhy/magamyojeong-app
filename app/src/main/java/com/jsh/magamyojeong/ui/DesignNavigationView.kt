package com.jsh.magamyojeong.ui

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.MenuItem
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import com.jsh.magamyojeong.R

/** 05 변경 시안: 320×52 container, 4dp inset, 20dp icons, 10sp labels. */
class DesignNavigationView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    val menu = PopupMenu(context, this).menu.apply { android.view.MenuInflater(context).inflate(R.menu.bottom_nav, this) }
    private var listener: ((MenuItem) -> Boolean)? = null
    init {
        orientation = HORIZONTAL
        setPadding(context.dp(4),context.dp(4),context.dp(4),context.dp(4))
        repeat(menu.size()) { index ->
            val item = menu.getItem(index)
            val column = LinearLayout(context).apply {
                id = item.itemId
                orientation = VERTICAL
                gravity = Gravity.CENTER
                isClickable = true; isFocusable = true
                contentDescription = "${item.title} 탭"
                addView(ImageView(context).apply { setImageDrawable(item.icon?.mutate()) }, LayoutParams(context.dp(20),context.dp(20)))
                addView(TextView(context).apply { text=item.title; textSize=10f; gravity=Gravity.CENTER; includeFontPadding=false }, LayoutParams(-1,context.dp(14)).apply { topMargin=context.dp(2) })
                setOnClickListener { if (listener?.invoke(item) == true) select(item.itemId) }
            }
            addView(column, LayoutParams(0,-1,1f))
        }
    }
    fun setOnItemSelectedListener(value: (MenuItem) -> Boolean) { listener=value }
    fun select(itemId: Int) {
        repeat(childCount) { index ->
            val column=getChildAt(index) as LinearLayout
            val selected=column.id==itemId
            column.isSelected=selected
            column.background=if(selected) context.rounded(0xFFF8F8FA.toInt(),100) else null
            val color=if(selected) 0xFF333D4B.toInt() else 0xFF878A93.toInt()
            (column.getChildAt(0) as ImageView).setColorFilter(color)
            (column.getChildAt(1) as TextView).setTextColor(color)
        }
    }
}
