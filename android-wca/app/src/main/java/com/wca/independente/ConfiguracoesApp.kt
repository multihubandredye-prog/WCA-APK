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
    /**
     * Paleta global (roda HSV + faixa de brilho), usada aqui e nas páginas HTML.
     *
     * A tela de Configurações e as tarefas FLASH dos dois editores abrem a MESMA
     * roda: antes o editor só tinha 14 amostras fixas e um campo hexadecimal, e
     * `<input type=color>` não abre dentro do WebView (o Chromium do Android não
     * mostra o seletor). Quem chama recebe o "#RRGGBB" ou null (cancelou).
     */
    fun paleta(activity: Activity, rotulo: String, atual: String, aoEscolher: (String?) -> Unit) {
        val p=TemaWca.paleta(activity)
        val d=activity.resources.displayMetrics.density
        fun dp(n:Int)=(n*d).toInt()
        val cor=runCatching { android.graphics.Color.parseColor(atual) }.getOrNull() ?: p.acento
        var escolhida:String?=null
        // A roda devolve cada toque; ao fechar com USAR, vale a última cor tocada
        // (sem toque nenhum, a que já estava salva).
        val caixa=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(12),dp(8),dp(12),dp(8))
        }
        val roda=CirculoDeCores(activity) { argb ->
            escolhida=String.format("#%06X",argb and 0xFFFFFF)
        }
        roda.definir(cor)
        caixa.addView(roda,LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val dialogo=android.app.AlertDialog.Builder(activity)
            .setTitle(IdiomaWca.t(activity,rotulo))
            .setView(caixa)
            .setPositiveButton(IdiomaWca.t(activity,"USAR")) { _, _ -> aoEscolher(escolhida ?: String.format("#%06X",cor and 0xFFFFFF)) }
            .setNeutralButton(IdiomaWca.t(activity,"VOLTAR AO TEMA")) { _, _ -> aoEscolher("") }
            .setNegativeButton(IdiomaWca.t(activity,"CANCELAR")) { _, _ -> aoEscolher(null) }
            .create()
        dialogo.show()
        dialogo.window?.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius=dp(12).toFloat();setColor(p.bg);setStroke(dp(1).coerceAtLeast(1),p.borda)
        })
        runCatching { dialogo.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(p.acento) }
        runCatching { dialogo.getButton(android.app.AlertDialog.BUTTON_NEUTRAL)?.setTextColor(p.secundario) }
        runCatching { dialogo.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(p.secundario) }
    }

    fun abrir(activity: Activity) {
        // Uma passada so', de proposito. A montagem custa pouco agora que o
        // catalogo de idiomas fica em cache (antes cada t() relia 330 KB do
        // asset) e a paleta e' resolvida por indice, em memoria.
        //
        // A ideia de abrir a janela vazia e preencher no proximo quadro foi
        // descartada: o DialogoAnimado monta o conteudo no construtor e anima a
        // abertura; preencher depois faria o cartao "crescer" na frente do
        // usuario, trocando o atraso por um salto visual.
        montar(activity)
    }

    /** Monta o conteudo. Separado para o teste da tela nao depender do dialogo. */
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
            // O ponto central tinha 7dp de recuo fixo: ficava com 10dp num circulo
            // de 24dp, e a borda de 2dp "comia" mais um pouco -- o resultado era um
            // miolo grande, encostado no anel, e o conjunto parecia torto. Agora o
            // recuo e' proporcional (anel de 24dp, folga de 6dp, ponto de 12dp).
            val ponto=GradientDrawable().apply { shape=GradientDrawable.OVAL;setColor(p.bg);setSize(lado,lado) }
            val recuo=dp(6)
            return android.graphics.drawable.LayerDrawable(arrayOf(circulo,InsetDrawable(ponto,recuo,recuo,recuo,recuo)))
        }
        fun caixaRedonda():StateListDrawable = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), redondo(true))
            addState(intArrayOf(), redondo(false))
        }
        val larguraCaixa=dp(24)
        /**
         * Caixa de marcar proporcional: circulo de 24dp, texto alinhado nele.
         *
         * `tamanhoFixo` existe para as tres cores do Flash: ali varias caixas
         * dividem a linha (o quadradinho da cor fica a direita), e sem largura
         * fixa cada uma ficava com um tamanho diferente na tela.
         */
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
        // Todos os idiomas com a MESMA largura: antes "Русский" era o item mais
        // curto e a linha dos circulos balançava de um para o outro.
        languages.forEach { (id,label) ->
            radio.addView(RadioButton(activity).apply {
                text=label;textSize=14f
                isChecked=id==IdiomaWca.selecionado(activity)
                setTextColor(p.texto)
                buttonDrawable=caixaRedonda();minWidth=larguraCaixa;minHeight=dp(40)
                setPadding(dp(4),dp(8),dp(8),dp(8))
                buttonDrawable?.setBounds(0,0,larguraCaixa,larguraCaixa)
                layoutParams=RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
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
        // Estado atual, para não restar dúvida de qual modo está ligado:
        // o global (todo evento) é o que esta tela controla; o do perfil é o da
        // tarefa FLASH, com tempo e cores próprios.
        fun rotuloEstado():String =
            if (com.wca.independente.flash.FlashEventos.ligado(activity)) t("Ligado para todo evento recebido")
            else t("Desligado: só o Flash dos perfis aparece")
        val estado=TextView(activity).apply {
            text=rotuloEstado();textSize=12f;setTextColor(p.secundario);setPadding(0,dp(2),0,dp(6))
        }
        box.addView(estado)
        box.addView(caixa(t("Mostrar todo evento recebido"), com.wca.independente.flash.FlashEventos.ligado(activity)) { marcado ->
            if (marcado) com.wca.independente.flash.FlashEventos.definirLigado(activity,true)
            // Desmarcar tinha um problema: os eventos que JÁ estavam na fila
            // continuavam aparecendo um depois do outro. Agora desligar limpa
            // a fila do modo global e fecha o cartão que estiver na tela.
            else com.wca.independente.flash.FlashEventos.desligar(activity)
            estado.text=rotuloEstado()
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
        // Paleta global (roda HSV + faixa de brilho), a mesma para as tres cores.
        // O "USAR" ANTES nao fazia nada: o valor ja era gravado a cada toque e o
        // botao existe so para fechar. Agora tocar na roda ja pinta a amostra e
        // grava; USAR so fecha (e mantem o que esta na tela).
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
                // Amostra do tamanho do circulo das caixas (24dp): antes eram 34dp
                // e a coluna da direita ficava maior que todo o resto da tela.
                runCatching { Color.parseColor(marcada) }
                    .onSuccess { mostra.background=android.graphics.drawable.GradientDrawable().apply {
                        shape=android.graphics.drawable.GradientDrawable.OVAL;setColor(it);setStroke(dp(2).coerceAtLeast(2),p.borda)
                    } }
                    .onFailure { mostra.background=android.graphics.drawable.GradientDrawable().apply {
                        shape=android.graphics.drawable.GradientDrawable.OVAL;setColor(p.interno);setStroke(dp(2).coerceAtLeast(2),p.secundario)
                    } }
            }
            pintar()
            mostra.setOnClickListener {
                // Mesma roda usada pelas tarefas FLASH do editor (paleta global).
                paleta(activity, rotulo, marcada) { hex ->
                    if (hex == null) return@paleta            // CANCELAR: nada muda
                    marcada=hex;guardar(hex);pintar()          // "" = voltar ao tema
                }
            }
            mostra.contentDescription=t("Cor atual")+" "+rotulo
            linha.addView(mostra,LinearLayout.LayoutParams(dp(24),dp(24)))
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
        // Desligar daqui continua valendo (e o cartão na tela também tem o botão).
        box.addView(caixa(t("Desligar o Flash de todo evento recebido"), !com.wca.independente.flash.FlashEventos.ligado(activity)) { desligar ->
            if (desligar) com.wca.independente.flash.FlashEventos.desligar(activity)
            else com.wca.independente.flash.FlashEventos.definirLigado(activity,true)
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
                // O TESTAR FLASH fechava a tela inteira de Configuracoes. Agora a
                // janela do Flash aparece por cima, o dialogo some enquanto isso e
                // VOLTA quando o cartao termina (Configuracoes nao se perde).
                val espera=com.wca.independente.flash.FlashEventos.segundosGlobais(activity)
                dialog.hide()
                com.wca.independente.flash.FlashEventos.enfileirar(activity.applicationContext,cartao)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    if (!activity.isFinishing && !activity.isDestroyed) runCatching { dialog.show() }
                }, (espera.toLong() + 1) * 1000L)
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
