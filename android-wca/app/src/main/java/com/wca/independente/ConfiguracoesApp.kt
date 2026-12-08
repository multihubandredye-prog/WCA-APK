package com.wca.independente

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView

/** Preferências visuais locais, independentes da API e do Tasker. */
object ConfiguracoesApp {
    fun abrir(activity: Activity) {
        val t: (String)->String = { IdiomaWca.t(activity,it) }
        val p=TemaWca.paleta(activity);val d=activity.resources.displayMetrics.density
        fun dp(n:Int)=(n*d).toInt()
        fun shape(color:Int,stroke:Int)=GradientDrawable().apply { cornerRadius=dp(11).toFloat();setColor(color);setStroke(dp(1).coerceAtLeast(1),stroke) }
        val dialog=DialogoAnimado(activity);dialog.setCanceledOnTouchOutside(true)
        var visualAlterado=false
        dialog.setOnDismissListener { if (visualAlterado && !activity.isFinishing && !activity.isDestroyed) activity.recreate() }
        val box=CartaoAnimado(activity).apply { tag="wca_theme_manual" }
        box.addView(TextView(activity).apply { text=t("Configurações do aplicativo");textSize=19f;setTypeface(null,Typeface.BOLD);setTextColor(p.acento);gravity=Gravity.CENTER;setPadding(0,0,0,dp(14)) })
        fun heading(label:String)=TextView(activity).apply { text=t(label);textSize=14f;setTypeface(null,Typeface.BOLD);setTextColor(p.texto);setPadding(0,dp(10),0,dp(8)) }
        box.addView(heading("Tema"))
        val grid=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
        TemaWca.paletas.chunked(2).forEach { pair ->
            val row=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
            pair.forEach { tema ->
                val selecionado=TemaWca.selecionado(activity)==tema.id
                val card=LinearLayout(activity).apply {
                    orientation=LinearLayout.VERTICAL;setPadding(dp(10),dp(9),dp(10),dp(8));background=shape(p.interno,if(selecionado)p.acento else p.borda)
                    isClickable=true;isFocusable=true;contentDescription=t(tema.nome)+(if(selecionado) ", "+t("Selecionado") else "")
                    setOnClickListener { if(TemaWca.selecionado(activity)!=tema.id) { TemaWca.definir(activity,tema.id);visualAlterado=true;dialog.dismiss() } }
                }
                // Marca de seleção monocromática.
                card.addView(TextView(activity).apply { text=(if(selecionado) "✓  " else "")+t(tema.nome);textSize=13f;maxLines=1;setTypeface(null,if(selecionado)Typeface.BOLD else Typeface.NORMAL);setTextColor(if(selecionado)p.acento else p.texto) })
                val swatches=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL;setPadding(0,dp(7),0,0) }
                listOf(tema.bg,tema.superficie,tema.interno,tema.acento).forEach { cor ->
                    swatches.addView(View(activity).apply { background=shape(cor,tema.borda) },LinearLayout.LayoutParams(0,dp(16),1f).apply { marginEnd=dp(3) })
                }
                card.addView(swatches);row.addView(card,LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f).apply { setMargins(0,0,dp(6),dp(6)) })
            }
            if(pair.size==1)row.addView(View(activity),LinearLayout.LayoutParams(0,1,1f));grid.addView(row)
        }
        box.addView(grid);box.addView(heading("Idioma"))
        val languages=listOf("auto" to t("Idioma do aparelho"),"pt" to "Português","en" to "English","it" to "Italiano","fr" to "Français","ru" to "Русский")
        val radio=RadioGroup(activity).apply { orientation=RadioGroup.VERTICAL }
        languages.forEach { (id,label) ->
            radio.addView(RadioButton(activity).apply { text=label;textSize=14f;isChecked=id==IdiomaWca.selecionado(activity);setTextColor(p.texto);buttonTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(p.acento,p.secundario));setOnClickListener {
                if(IdiomaWca.selecionado(activity)!=id) { IdiomaWca.definir(activity,id);visualAlterado=true;dialog.dismiss() }
            } })
        }
        box.addView(radio)
        box.addView(CheckBox(activity).apply { text=t("Animação ao abrir e fechar janelas");textSize=14f;setTextColor(p.texto);buttonTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(p.acento,p.secundario));isChecked=IdiomaWca.animacoes(activity);setOnCheckedChangeListener { _,on -> IdiomaWca.definirAnimacoes(activity,on) } })
        box.addView(TextView(activity).apply { text=t("As bordas animadas não são alteradas.");textSize=12f;setTextColor(p.secundario);setPadding(0,dp(4),0,dp(6)) })
        // ---- Flash de teste: mostra TODO evento recebido, mesmo sem perfil.
        // Fica aqui, e nao na tela de tarefas, porque nao depende de perfil: serve
        // para descobrir o que o webhook manda antes de montar o gatilho.
        box.addView(heading("Flash de teste"))
        box.addView(CheckBox(activity).apply {
            text=t("Mostrar todo evento recebido")
            textSize=14f;setTextColor(p.texto)
            buttonTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(p.acento,p.borda))
            isChecked=com.wca.independente.flash.FlashEventos.ligado(activity)
            setOnCheckedChangeListener { _, marcado -> com.wca.independente.flash.FlashEventos.definirLigado(activity,marcado) }
        })
        // Permissão da janela flutuante: é ela que faz o cartão aparecer por cima
        // do WhatsApp, com contagem regressiva, arrastável e redimensionável.
        val sobrepor = android.provider.Settings.canDrawOverlays(activity)
        box.addView(Button(activity).apply {
            text=t(if(sobrepor) "Janela sobre outros apps: liberada" else "PERMITIR JANELA SOBRE OUTROS APPS")
            textSize=13f;setTextColor(p.texto);background=shape(p.interno,p.borda)
            setOnClickListener {
                runCatching {
                    activity.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + activity.packageName))
                    )
                }
            }
        })
        box.addView(TextView(activity).apply {
            text=t(if(sobrepor)
                "Com o WCA fechado, o cartão aparece por cima de qualquer aplicativo e fecha sozinho no tempo definido."
                else "Sem esta permissão, com o WCA fechado o flash só aparece na barra de notificações (o Android bloqueia abrir janelas a partir do segundo plano).")
            textSize=12f;setTextColor(p.secundario);setPadding(0,dp(4),0,dp(6))
        })
        box.addView(CheckBox(activity).apply {
            text=t("Avisar pela notificação com o WCA fechado")
            textSize=14f;setTextColor(p.texto)
            buttonTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(p.acento,p.borda))
            isChecked=com.wca.independente.flash.FlashEventos.avisos(activity)
            setOnCheckedChangeListener { _, marcado -> com.wca.independente.flash.FlashEventos.definirAvisos(activity,marcado) }
        })
        // Segundos do modo global. A tarefa FLASH de um perfil tem o proprio tempo.
        box.addView(EditText(activity).apply {
            hint=t("Segundos na tela (1 a 300)")
            textSize=14f;setTextColor(p.texto);setHintTextColor(p.secundario);inputType=android.text.InputType.TYPE_CLASS_NUMBER
            setText(com.wca.independente.flash.FlashEventos.segundosGlobais(activity).toString())
            setPadding(0,dp(6),0,dp(6))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    val v=s?.toString()?.toIntOrNull() ?: return
                    if(v in 1..300) com.wca.independente.flash.FlashEventos.definirSegundosGlobais(activity,v)
                }
            })
        })
        box.addView(TextView(activity).apply {
            text=t("Servem para o modo acima. A tarefa Flash de um perfil usa o tempo definido no próprio perfil.")
            textSize=12f;setTextColor(p.secundario);setPadding(0,dp(2),0,dp(6))
        })
        box.addView(Button(activity).apply { text=t("FECHAR");setTextColor(p.texto);background=shape(p.interno,p.borda);setOnClickListener { dialog.dismiss() } })
        val scroll=object:ScrollView(activity) {
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
                val max=(activity.resources.displayMetrics.heightPixels*.78f).toInt()
                super.onMeasure(widthMeasureSpec,View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST))
            }
        }.apply { isFillViewport=false;addView(box) }
        dialog.setContentView(scroll);dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener { dialog.window?.setLayout((activity.resources.displayMetrics.widthPixels-dp(32)).coerceAtMost(dp(480)),ViewGroup.LayoutParams.WRAP_CONTENT) }
        dialog.show()
    }
}
