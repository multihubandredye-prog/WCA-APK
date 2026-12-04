package com.wca.independente

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

/** Espaçamento consistente entre ações em cartões e modais verticais. */
open class LayoutEspacado(context: Context) : LinearLayout(context) {
    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
        if (orientation == VERTICAL && child is Button) {
            val lp = child.layoutParams as? LayoutParams ?: return
            val space = (4 * resources.displayMetrics.density).toInt()
            lp.topMargin = space; lp.bottomMargin = space
            child.layoutParams = lp
        }
    }
}
