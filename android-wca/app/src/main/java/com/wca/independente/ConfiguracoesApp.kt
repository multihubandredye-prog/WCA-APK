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
    fun abrir(activity: Activity) {
        // Antes a janela so' aparecia DEPOIS de montar tudo (9 temas, 5 radios,
        // 6 caixas, 3 seletores de cor): o toque na engrenagem parecia morto.
        // Agora o dialogo abre vazio e o conteudo entra no proximo quadro, com a
        // animacao de abertura ja rodando.
        montar(activity)
    }

    /** Monta o conteudo. Separado para a janela poder aparecer antes. */
    private fun montar(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val t: (String)->String = { IdiomaWca.t(activity,it) }
        val p=TemaWca.paleta(activity);val d=activity.resources.displayMetrics.density
        fun dp(n:Int)=(n*d).toInt()
        fun shape(color:Int,stroke:Int)=GradientDrawable().apply { cornerRadius=dp(11).toFloat();setColor(color);setStroke(dp(1).coerceAtLeast(1),stroke) }
        // Caixas de marcar e radios REDONDOS, como os do editor de perfis (HTML).
        // O CheckBox nativo desenha o quadrado com o \u2713, e o tint do Material
        // pinta esse quadrado inteiro de acento. Aqui o desenho e' trocado por um
        // circulo com borda: vazio quando desmarcado, cheio com o ponto escuro
        // quando marcado (o mesmo desenho do editor).
        // O desenho tem que casar com o espaco do botao: 24dp de circulo num
        // botao de 24dp. Antes o circulo era 22dp dentro de 24dp e o "ponto"
        // central ficava deslocado, o que deixava as caixas tortas na tela.
        fun redondo(marcado:Boolean):android.graphics.drawable.Drawable {
            val lado=dp(24)
            val circulo=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                setColor(if(marcado) p.acento else p.interno)
                setStroke(dp(2).coerceAtLeast(2), if(marcado) p.acento else p.secundario)
                setSize(lado,lado)
            }
            if(!marcado) return circulo
            val ponto=GradientDrawable().apply { shape=GradientDrawable.OVAL;setColor(p.bg);setSize(lado,lado) }
            val recuo=dp(7)
            return android.graphics.drawable.LayerDrawable(arrayOf(circulo,InsetDrawable(ponto,recuo,recuo,recuo,recuo)))
        }
        fun caixaRedonda():StateListDrawable = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), redondo(true))
            addState(intArrayOf(), redondo(false))
        }
        val larguraCaixa=dp(24)
        /** Caixa de marcar proporcional: circulo de 24dp, texto alinhado nele. */
        fun caixa(texto:String, marcado:Boolean, aoMudar:(Boolean)->Unit):CheckBox =
            CheckBox(activity).apply {
                setText(texto)
                textSize=14f;setTextColor(p.texto)
                buttonDrawable=caixaRedonda()
                minWidth=larguraCaixa
                minHeight=dp(40)
                setPadding(dp(4),dp(8),dp(8),dp(8))
                buttonDrawable?.setBounds(0,0,larguraCaixa,larguraCaixa)
                isChecked=marcado
                setOnCheckedChangeListener { _,on -> aoMudar(on) }
            }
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
            radio.addView(RadioButton(activity).apply {
                text=label;textSize=14f
                isChecked=id==IdiomaWca.selecionado(activity)
                setTextColor(p.texto)
                buttonDrawable=caixaRedonda();minWidth=larguraCaixa;minHeight=dp(40)
                setPadding(dp(4),dp(8),dp(8),dp(8))
                buttonDrawable?.setBounds(0,0,larguraCaixa,larguraCaixa)
                setOnClickListener {
                    if(IdiomaWca.selecionado(activity)!=id) { IdiomaWca.definir(activity,id);visualAlterado=true;dialog.dismiss() }
                }
            })
        }
        box.addView(radio)
        box.addView(caixa(t("Animação ao abrir e fechar janelas"), IdiomaWca.animacoes(activity)) { on -> IdiomaWca.definirAnimacoes(activity,on) })
        box.addView(TextView(activity).apply { text=t("As bordas animadas não são alteradas.");textSize=12f;setTextColor(p.secundario);setPadding(0,dp(4),0,dp(6)) })
        // ---- Flash de teste: mostra TODO evento recebido, mesmo sem perfil.
        // Fica aqui, e nao na tela de tarefas, porque nao depende de perfil: serve
        // para descobrir o que o webhook manda antes de montar o gatilho.
        box.addView(heading("Flash de teste"))
        box.addView(caixa(t("Mostrar todo evento recebido"), com.wca.independente.flash.FlashEventos.ligado(activity)) { marcado ->
            if (marcado) com.wca.independente.flash.FlashEventos.definirLigado(activity,true)
            // Desmarcar tinha um problema: os eventos que JÁ estavam na fila
            // continuavam aparecendo um depois do outro. Agora desligar limpa
            // a fila do modo global e fecha o cartão que estiver na tela.
            else com.wca.independente.flash.FlashEventos.desligar(activity)
        })
        // Avisos sem tipo (recebidos da API sem "Type"): fora do modo global por
        // padrão. O evento continua aparecendo na aba RECEBIMENTOS.
        box.addView(caixa(t("Mostrar também eventos sem tipo (Unknown)"), com.wca.independente.flash.FlashEventos.semTipo(activity)) { marcado ->
            com.wca.independente.flash.FlashEventos.definirSemTipo(activity,marcado)
        })
        box.addView(TextView(activity).apply {
            text=t("A API manda esses avisos sem texto (recibos, sincronização de grupo). Eles continuam na aba RECEBIMENTOS.")
            textSize=12f;setTextColor(p.secundario);setPadding(0,dp(2),0,dp(6))
        })
        // ---- Cores do Flash: uma linha por cor (Título e borda, Texto, Fundo).
        box.addView(heading("Cores do Flash"))
        // Sem amostras fixas: o pedido foi apenas tocar e abrir a paleta completa.
        // Para voltar ao tema existe o botao na propria paleta.
        fun campoCor(rotulo:String, atual:String, guardar:(String)->Unit) {
            var marcada = if(atual.isBlank()) "" else atual.uppercase()
            val campo=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
            val linha=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(6),0,dp(6)) }
            linha.addView(TextView(activity).apply { text=rotulo;textSize=14f;setTextColor(p.texto) },LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
            // Amostra da cor atual (ou tracejado neutro quando usa o tema).
            val mostra=TextView(activity).apply {
                text=""
                contentDescription=t("Cor atual")
            }
            fun pintar() {
                runCatching { Color.parseColor(marcada) }
                    .onSuccess { mostra.background=shape(it,p.borda) }
                    .onFailure { mostra.background=shape(p.interno,p.borda) }
            }
            pintar()
            mostra.setOnClickListener {
                val atualCor=runCatching { Color.parseColor(marcada.ifBlank { "#B5FB2A" }) }.getOrDefault(0xFFB5FB2A.toInt())
                val vista=CirculoDeCores(activity) { argb ->
                    val hex=String.format("#%06X",argb and 0xFFFFFF)
                    marcada=hex;guardar(hex);pintar()
                }
                vista.definir(atualCor)
                android.app.AlertDialog.Builder(activity)
                    .setTitle(t(rotulo))
                    .setView(vista)
                    .setPositiveButton(t("USAR"),null)
                    .setNeutralButton(t("VOLTAR AO TEMA")) { _, _ ->
                        marcada="";guardar("");pintar()
                    }
                    .setNegativeButton(t("CANCELAR"),null)
                    .show()
            }
            linha.addView(mostra,LinearLayout.LayoutParams(dp(34),dp(34)))
            campo.addView(linha)
            box.addView(campo)
        }
        campoCor(t("Título e borda"), com.wca.independente.flash.FlashEventos.corGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirCorGlobal(activity,it) }
        campoCor(t("Texto"), com.wca.independente.flash.FlashEventos.textoGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirTextoGlobal(activity,it) }
        campoCor(t("Fundo"), com.wca.independente.flash.FlashEventos.fundoGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirFundoGlobal(activity,it) }
        box.addView(TextView(activity).apply {
            text=t("Toque no quadradinho para abrir a paleta. Sem escolha, o cartão usa o tema do aplicativo.")
            textSize=12f;setTextColor(p.secundario);setPadding(0,dp(2),0,dp(6))
        })
        box.addView(caixa(t("Avisar pela notificação com o WCA fechado"), com.wca.independente.flash.FlashEventos.avisos(activity)) { marcado ->
            com.wca.independente.flash.FlashEventos.definirAvisos(activity,marcado)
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
            text=t("TESTAR FLASH");textSize=13f;setTextColor(p.acento);background=shape(p.interno,p.acento)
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
