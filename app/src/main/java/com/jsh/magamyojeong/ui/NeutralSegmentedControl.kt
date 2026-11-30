package com.jsh.magamyojeong.ui

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView

/** White inset selected pill on a light grey track; no brand-colour selection. */
class NeutralSegmentedControl @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    private var cells = emptyList<Pair<MaterialCardView, TextView>>()
    var selectedIndex = 0; private set
    var onSelectionChanged: ((Int) -> Unit)? = null
    init { orientation = HORIZONTAL; setPadding(context.dp(4),context.dp(4),context.dp(4),context.dp(4)); background=context.rounded(0xFFF3F3F6.toInt(),12) }
    fun setOptions(labels: List<String>, ids: List<Int> = emptyList()) {
        removeAllViews()
        cells=labels.mapIndexed { i,label ->
            val text=TextView(context).apply { text=label; textSize=13f; gravity=Gravity.CENTER; if(i<ids.size) id=ids[i]; isClickable=true;isFocusable=true;setOnClickListener { if(this@NeutralSegmentedControl.isEnabled) select(i,true) } }
            val card=MaterialCardView(context).apply { radius=context.dp(9).toFloat();strokeWidth=0;useCompatPadding=false;addView(text,LayoutParams(-1,-1)) }
            addView(card,LayoutParams(0,-1,1f).apply { if(i>0) leftMargin=context.dp(3) })
            card to text
        }
        select(selectedIndex.coerceIn(0,(labels.size-1).coerceAtLeast(0)))
    }
    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        cells.forEach { (card,text) -> card.isEnabled=enabled;text.isEnabled=enabled }
    }
    fun select(index: Int, notify: Boolean = false) {
        selectedIndex=index
        cells.forEachIndexed { i,(card,text) ->
            val chosen=i==index
            card.setCardBackgroundColor(if(chosen) android.graphics.Color.WHITE else android.graphics.Color.TRANSPARENT)
            card.cardElevation=if(chosen) context.dp(1).toFloat() else 0f
            text.setTextColor(if(chosen) 0xFF171719.toInt() else 0xFF666672.toInt())
            text.setTypeface(null,if(chosen) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            text.isSelected=chosen; text.contentDescription="${text.text}${if(chosen) ", 선택됨" else ""}"
        }
        if(notify) onSelectionChanged?.invoke(index)
    }
}
