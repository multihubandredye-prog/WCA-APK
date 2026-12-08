package com.wca.independente

import android.app.Activity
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
import android.graphics.drawable.StateListDrawable
import android.graphics.drawable.InsetDrawable

/** Preferências visuais locais, independentes da API e do Tasker. */
object ConfiguracoesApp {
    /** As mesmas 14 amostras do editor de perfis (PALETA_FLASH no HTML). */
    private val PALETA_FLASH = listOf(
        "#B5FB2A","#36D399","#2AD4C4","#38BDF8","#6366F1","#A855F7","#F472B6",
        "#FB7185","#FB923C","#FBBF24","#E2E8F0","#94A3B8","#1E293B","#0A1822"
    )
    fun abrir(activity: Activity) {
        val t: (String)->String = { IdiomaWca.t(activity,it) }
        val p=TemaWca.paleta(activity);val d=activity.resources.displayMetrics.density
        fun dp(n:Int)=(n*d).toInt()
        fun shape(color:Int,stroke:Int)=GradientDrawable().apply { cornerRadius=dp(11).toFloat();setColor(color);setStroke(dp(1).coerceAtLeast(1),stroke) }
        // Caixas de marcar e radios REDONDOS, como os do editor de perfis (HTML).
        // O CheckBox nativo desenha o quadrado com o \u2713, e o tint do Material
        // pinta esse quadrado inteiro de acento. Aqui o desenho e' trocado por um
        // circulo com borda: vazio quando desmarcado, cheio com o ponto escuro
        // quando marcado (o mesmo desenho do editor).
        fun redondo(marcado:Boolean):android.graphics.drawable.Drawable {
            val lado=dp(22)
            val circulo=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                setColor(if(marcado) p.acento else p.interno)
                setStroke(dp(2).coerceAtLeast(2), if(marcado) p.acento else p.secundario)
                setSize(lado,lado)
            }
            if(!marcado) return circulo
            val ponto=GradientDrawable().apply { shape=GradientDrawable.OVAL;setColor(p.bg);setSize(lado,lado) }
            return android.graphics.drawable.LayerDrawable(arrayOf(circulo,InsetDrawable(ponto,dp(6),dp(6),dp(6),dp(6))))
        }
        fun caixaRedonda():StateListDrawable = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), redondo(true))
            addState(intArrayOf(), redondo(false))
        }
        val larguraCaixa=dp(24)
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
            radio.addView(RadioButton(activity).apply { text=label;textSize=14f;isChecked=id==IdiomaWca.selecionado(activity);setTextColor(p.texto);buttonDrawable=caixaRedonda();minWidth=larguraCaixa;setOnClickListener {
                if(IdiomaWca.selecionado(activity)!=id) { IdiomaWca.definir(activity,id);visualAlterado=true;dialog.dismiss() }
            } })
        }
        box.addView(radio)
        box.addView(CheckBox(activity).apply { text=t("Animação ao abrir e fechar janelas");textSize=14f;setTextColor(p.texto);buttonDrawable=caixaRedonda();minWidth=larguraCaixa;isChecked=IdiomaWca.animacoes(activity);setOnCheckedChangeListener { _,on -> IdiomaWca.definirAnimacoes(activity,on) } })
        box.addView(TextView(activity).apply { text=t("As bordas animadas não são alteradas.");textSize=12f;setTextColor(p.secundario);setPadding(0,dp(4),0,dp(6)) })
        // ---- Flash de teste: mostra TODO evento recebido, mesmo sem perfil.
        // Fica aqui, e nao na tela de tarefas, porque nao depende de perfil: serve
        // para descobrir o que o webhook manda antes de montar o gatilho.
        box.addView(heading("Flash de teste"))
        box.addView(CheckBox(activity).apply {
            text=t("Mostrar todo evento recebido")
            textSize=14f;setTextColor(p.texto)
            buttonDrawable=caixaRedonda();minWidth=larguraCaixa
            isChecked=com.wca.independente.flash.FlashEventos.ligado(activity)
            setOnCheckedChangeListener { _, marcado ->
                if (marcado) com.wca.independente.flash.FlashEventos.definirLigado(activity,true)
                // Desmarcar tinha um problema: os eventos que JÁ estavam na fila
                // continuavam aparecendo um depois do outro. Agora desligar limpa
                // a fila do modo global e fecha o cartão que estiver na tela.
                else com.wca.independente.flash.FlashEventos.desligar(activity)
            }
        })
        // ---- Cores do Flash (as mesmas do editor de perfis).
        box.addView(heading("Cores do Flash"))
        // Três seletores na mesma linha de amostras, um embaixo do outro:
        //   Título e borda -> cor
        //   Texto          -> texto
        //   Fundo          -> fundo
        // A amostra escolhida ganha a borda de acento. O quadradinho colorido abre
        // o seletor do sistema (a roda de cores), porque 14 amostras fixas não
        // cobrem "uma cor personalizada"; a roda abre já no tom atual.
        fun campoCor(rotulo:String, atual:String, guardar:(String)->Unit) {
            val campo=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
            val linha=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
            linha.addView(TextView(activity).apply { text=rotulo;textSize=14f;setTextColor(p.texto) },LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
            // Ordem de declaração importa: `marcada` vem antes de quem o lê, e o
            // `livre` antes da roda (a roda escreve nele). Com um deles depois do
            // uso, o compilador do CI para em "Unresolved reference".
            var marcada = if(atual.isBlank()) "" else atual.uppercase()
            val botoes=ArrayList<TextView>()
            fun pintar() {
                botoes.forEach { b ->
                    val escolhida = b.text.toString()==marcada
                    b.background=shape(if(escolhida) p.bg else (b.tag as Int), if(escolhida) p.acento else p.borda)
                }
            }
            val livre=EditText(activity).apply {
                hint="#RRGGBB";textSize=13f;setTextColor(p.texto);setHintTextColor(p.secundario)
                setText(atual);setSingleLine(true)
                addTextChangedListener(object:android.text.TextWatcher {
                    override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int) {}
                    override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int) {}
                    override fun afterTextChanged(s:android.text.Editable?) {
                        val v=s?.toString().orEmpty().trim()
                        if(v.matches(Regex("#[0-9A-Fa-f]{6}"))) { marcada=v.uppercase();guardar(marcada);pintar() }
                    }
                })
            }
            // Quadradinho livre: abre o seletor do sistema já na cor atual.
            val roda=TextView(activity).apply {
                text="";textSize=1f
                background=shape(0x00000000,p.acento)
                contentDescription=t("Escolher uma cor")
            }
            roda.setOnClickListener {
                val atualCor=runCatching { Color.parseColor(marcada.ifBlank { "#B5FB2A" }) }.getOrDefault(0xFFB5FB2A.toInt())
                val cores=android.app.AlertDialog.Builder(activity)
                val vista=CirculoDeCores(activity) { argb ->
                    val hex=String.format("#%06X",argb and 0xFFFFFF)
                    marcada=hex;guardar(hex);livre.setText(hex);pintar()
                }
                vista.definir(atualCor)
                cores.setView(vista)
                    .setPositiveButton(t("USAR"),null)
                    .setNegativeButton(t("CANCELAR"),null)
                    .show()
            }
            linha.addView(roda,LinearLayout.LayoutParams(dp(34),dp(34)))
            campo.addView(linha)
            val amostras=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
            PALETA_FLASH.forEach { cor ->
                val amostra=TextView(activity).apply {
                    text=cor;textSize=1f;tag=Color.parseColor(cor)
                    background=shape(tag as Int,p.borda)
                    contentDescription=cor
                }
                amostras.addView(amostra,LinearLayout.LayoutParams(0,dp(26),1f).apply { marginEnd=dp(3) })
                amostra.minimumHeight=dp(26)
                amostra.setOnClickListener {
                    marcada=cor;guardar(cor);livre.setText(cor);pintar()
                }
                botoes+=amostra
            }
            campo.addView(amostras,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(26)).apply { topMargin=dp(6) })
            campo.addView(livre,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin=dp(4) })
            campo.addView(Button(activity).apply {
                text=t("USAR O TEMA");textSize=12f;setTextColor(p.secundario);background=shape(p.interno,p.borda)
                setOnClickListener { marcada="";guardar("");livre.setText("");pintar() }
            })
            pintar()
            box.addView(campo)
        }
        campoCor(t("Título e borda"), com.wca.independente.flash.FlashEventos.corGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirCorGlobal(activity,it) }
        campoCor(t("Texto"), com.wca.independente.flash.FlashEventos.textoGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirTextoGlobal(activity,it) }
        campoCor(t("Fundo"), com.wca.independente.flash.FlashEventos.fundoGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirFundoGlobal(activity,it) }
        box.addView(TextView(activity).apply {
            text=t("Toque numa amostra ou digite #RRGGBB. Vazio usa o tema do aplicativo.")
            textSize=12f;setTextColor(p.secundario);setPadding(0,dp(2),0,dp(6))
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
            buttonDrawable=caixaRedonda();minWidth=larguraCaixa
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
        // Um cartão de teste na hora: serve para ver as cores escolhidas e conferir
        // a janela sobreposta sem depender de um evento real do webhook.
        box.addView(Button(activity).apply {
            text=t("MOSTRAR UM FLASH DE TESTE");textSize=13f;setTextColor(p.acento);background=shape(p.interno,p.acento)
            setOnClickListener {
                val agora=System.currentTimeMillis()
                val cartao=com.wca.independente.flash.FlashEventos.Cartao(
                    tipo="TESTE",
                    titulo=t("Flash de teste"),
                    linhas=listOf(
                        "Evento" to "flash_teste",
                        t("Conta") to t("Teste pelas Configurações"),
                        t("Conversa") to "5511999999999@s.whatsapp.net",
                        t("Texto") to t("Este é um cartão de teste: nada foi enviado nem recebido.")
                    ),
                    segundos=com.wca.independente.flash.FlashEventos.segundosGlobais(activity),
                    cor=com.wca.independente.flash.FlashEventos.corGlobal(activity),
                    texto=com.wca.independente.flash.FlashEventos.textoGlobal(activity),
                    fundo=com.wca.independente.flash.FlashEventos.fundoGlobal(activity),
                    chave="teste:"+agora,
                    json=org.json.JSONObject().put("tipo","TESTE").put("quando",agora)
                        .put("conta",t("Teste pelas Configurações")).toString(2)
                )
                com.wca.independente.flash.FlashEventos.enfileirar(activity.applicationContext,cartao)
                dialog.dismiss()
            }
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
