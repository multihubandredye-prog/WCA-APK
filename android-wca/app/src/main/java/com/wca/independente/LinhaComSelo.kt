package com.wca.independente

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Texto e selo lado a lado; limita apenas o texto quando a largura é pequena. */
class LinhaComSelo(context: Context) : LinearLayout(context) {
    init { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (childCount >= 2) {
            val texto = getChildAt(0) as? TextView
            val selo = getChildAt(1)
            if (texto != null && selo.visibility != View.GONE) {
                measureChild(selo, widthMeasureSpec, heightMeasureSpec)
                val limite = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE
                    else (MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight - selo.measuredWidth).coerceAtLeast(0)
                if (texto.maxWidth != limite) texto.maxWidth = limite
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
