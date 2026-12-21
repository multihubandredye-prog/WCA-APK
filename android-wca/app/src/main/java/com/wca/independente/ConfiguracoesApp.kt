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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.drawable.StateListDrawable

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
        val ctx: android.content.Context = EscalaTela.contextoComEscala(activity)
        val d=activity.resources.displayMetrics.density
        fun dp(n:Int)=(n*d).toInt()
        val cor=runCatching { android.graphics.Color.parseColor(atual) }.getOrNull() ?: p.acento
        var escolhida:String?=null
        // A roda devolve cada toque; ao fechar com USAR, vale a última cor tocada
        // (sem toque nenhum, a que já estava salva).
        val caixa=LinearLayout(ctx).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(12),dp(8),dp(12),dp(8))
        }
        val roda=CirculoDeCores(ctx) { argb ->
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

    /** Uma opção de um campo de seleção: identificador, nome e as cores do desenho. */
    private data class Opcao(val id: String, val nome: String, val cores: List<Int> = emptyList())

    /**
     * Folha de opções de um campo de seleção, no desenho do aplicativo.
     *
     * Substitui a grade de 15 cartões de tema e a lista de seis radios de idioma:
     * o mesmo conteúdo, agora sob demanda, em linhas curtas com a marca de
     * selecionado. [colunas] = 2 para os temas (com as amostras de cor) e 1 para
     * o idioma, que é só texto.
     */
    private fun seletor(activity: Activity, titulo: String, opcoes: List<Opcao>, atual: String, colunas: Int, aoEscolher: (String) -> Unit) {
        val ctx: android.content.Context = EscalaTela.contextoComEscala(activity)
        if (activity.isFinishing || activity.isDestroyed) return
        val t: (String) -> String = { IdiomaWca.t(activity, it) }
        val p = TemaWca.paleta(activity)
        val d = activity.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        fun shape(color: Int, stroke: Int) = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat(); setColor(color)
            setStroke(dp(1).coerceAtLeast(1), stroke)
        }
        val dialog = DialogoAnimado(activity); dialog.setCanceledOnTouchOutside(true)
        val box = CartaoAnimado(ctx)
        box.addView(TextView(ctx).apply {
            text = titulo; Responsivo.tamanho(this, 17f); setTypeface(null, Typeface.BOLD)
            setTextColor(p.acento); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(12))
        })
        val lista = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        opcoes.chunked(colunas).forEach { grupo ->
            val linha = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            grupo.forEach { opcao ->
                val marcado = opcao.id == atual
                val item = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(11), dp(9), dp(11), dp(9))
                    background = shape(p.interno, if (marcado) p.acento else p.borda)
                    isClickable = true; isFocusable = true
                    contentDescription = opcao.nome + (if (marcado) ", " + t("Selecionado") else "")
                    setOnClickListener { dialog.dismiss(); aoEscolher(opcao.id) }
                }
                if (opcao.cores.isNotEmpty()) {
                    val swatches = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                    opcao.cores.forEach { cor ->
                        swatches.addView(View(ctx).apply { background = shape(cor, p.borda) },
                            LinearLayout.LayoutParams(0, dp(16), 1f).apply { marginEnd = dp(3) })
                    }
                    item.addView(swatches, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) })
                }
                val nome = TextView(ctx).apply {
                    text = (if (marcado) "✓  " else "") + opcao.nome
                    Responsivo.tamanho(this, 13f); maxLines = 1
                    setTypeface(null, if (marcado) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (marcado) p.acento else p.texto)
                }
                item.addView(nome, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                linha.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(0, 0, dp(6), dp(6)) })
            }
            if (grupo.size < colunas) linha.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            lista.addView(linha)
        }
        box.addView(lista)
        box.addView(Button(ctx).apply {
            text = t("FECHAR"); Responsivo.tamanho(this, 13f); setTextColor(p.texto)
            background = shape(p.interno, p.borda)
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) })
        val scroll = object : ScrollView(ctx) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val max = (activity.resources.displayMetrics.heightPixels * .62f).toInt()
                super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST))
            }
        }.apply { isFillViewport = false; addView(box) }
        dialog.setContentView(scroll)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener {
            dialog.window?.setLayout((activity.resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(460)), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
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
        val p=TemaWca.paleta(activity)
        // 21/12: o conteudo e' montado num contexto ja' com a escala de HOJE
        // (createConfigurationContext -- EscalaTela.contextoComEscala). Assim o
        // "Tamanho da interface" re-escala a janela aberta em QUALQUER Android,
        // mesmo onde o updateConfiguration nao cola (o print do Android 14).
        var ctx: android.content.Context = EscalaTela.contextoComEscala(activity)
        // 20/12: a densidade e' lida A CADA medida -- o "Tamanho da interface"
        // reescala a janela aberta refeito o conteudo no lugar.
        fun dp(n:Int)=(n*ctx.resources.displayMetrics.density).toInt()
        fun shape(color:Int,stroke:Int)=GradientDrawable().apply { cornerRadius=dp(11).toFloat();setColor(color);setStroke(dp(1).coerceAtLeast(1),stroke) }
        // Caixas de marcar e radios REDONDOS, como os do editor de perfis (HTML).
        // O CheckBox nativo desenha o quadrado com o \u2713, e o tint do Material
        // pinta esse quadrado inteiro de acento. Aqui o desenho e' trocado por um
        // circulo com borda: vazio quando desmarcado, cheio com o ponto escuro
        // quando marcado (o mesmo desenho do editor).
        // O desenho tem que casar com o espaco do botao: 24dp de circulo num
        // botao de 24dp. Antes o circulo era 22dp dentro de 24dp e o "ponto"
        // central ficava deslocado, o que deixava as caixas tortas na tela.
        //
        // O marcar NAO pode mudar o tamanho do desenho. Antes o desmarcado era um
        // circulo simples (22dp) e o marcado um LayerDrawable com o mesmo circulo
        // mais um ponto por cima: o CompoundButton mede o desenho pelo que o
        // drawable "diz" ter, e o LayerDrawable (com o ponto dentro de um
        // InsetDrawable) devolvia uma medida maior que o circulo -- no aparelho o
        // marcado aparecia como um anel grosso, visivelmente maior que os vazios
        // (print de 08/12, 16:14:20). Agora os DOIS estados sao o mesmo
        // LayerDrawable de 22dp, sempre com o ponto no centro; o que muda e' so' a
        // cor: desmarcado = fundo interno + borda secundaria (ponto da cor do
        // fundo, isto e', invisivel), marcado = anel de acento com o ponto do bg.
        fun redondo(marcado:Boolean):android.graphics.drawable.Drawable {
            val lado=dp(22)
            val circulo=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                setColor(if(marcado) p.acento else p.interno)
                setStroke(dp(2).coerceAtLeast(2), if(marcado) p.acento else p.secundario)
                // O tamanho vai no LayerDrawable; aqui so' a forma.
                setSize(lado,lado)
            }
            val ponto=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                setColor(if(marcado) p.bg else p.interno)
                setSize(lado,lado)
            }
            // Recuo proporcional: anel de 22dp, folga de 5dp, ponto de 12dp.
            val recuo=dp(5)
            val camadas=android.graphics.drawable.LayerDrawable(arrayOf(circulo,ponto))
            // O tamanho intrinseco e' fixo e igual nos dois estados: e' ele que o
            // botao usa para reservar o espaco do circulo ao lado do texto. O
            // recuo do ponto vai no LayerDrawable (um InsetDrawable por dentro
            // aplicaria o recuo DUAS vezes, encolhendo o miolo).
            camadas.setLayerSize(0,lado,lado)
            camadas.setLayerSize(1,lado-2*recuo,lado-2*recuo)
            camadas.setLayerInset(1,recuo,recuo,recuo,recuo)
            camadas.setBounds(0,0,lado,lado)
            return camadas
        }
        // O mesmo desenho nos dois estados (22dp); nenhum deles "cresce" ao marcar.
        fun caixaRedonda():StateListDrawable = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), redondo(true))
            addState(intArrayOf(), redondo(false))
        }
        /**
         * Caixa de marcar IGUAL à das Configurações da API (painel HTML).
         *
         * O padrão antigo (minHeight 40dp, fonte 14, recuo 8dp) deixava a linha
         * alta e o círculo longe do texto — o "padrão esquisito" apontado no
         * print. O painel da API usa círculo de 22dp, fonte 13 e 6dp de recuo.
         */
        fun caixa(texto:String, marcado:Boolean, aoMudar:(Boolean)->Unit):CheckBox =
            CheckBox(ctx).apply {
                setText(texto)
                Responsivo.tamanho(this, 13f);setTextColor(p.texto)
                buttonDrawable=caixaRedonda()
                minWidth=dp(22)
                setPadding(dp(2),dp(6),dp(6),dp(6))
                buttonDrawable?.setBounds(0,0,dp(22),dp(22))
                isChecked=marcado
                setOnCheckedChangeListener { _,on -> aoMudar(on) }
            }
        /**
         * Linha de seleção: rótulo pequeno em cima, valor em negrito e o desenho
         * do que está escolhido à direita (as cores do tema, por exemplo), com
         * um "›" no fim. É o "select" desta tela, sem a caixa nativa do Android.
         */
        fun campoSelecao(rotulo:String, valor:String, previa:List<Int>?, aoTocar:()->Unit):LinearLayout {
            val linha=LinearLayout(ctx).apply {
                orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(14),dp(10),dp(10),dp(10))
                background=shape(p.interno,p.borda)
                isClickable=true;isFocusable=true
                contentDescription=t(rotulo)+": "+valor
                setOnClickListener { aoTocar() }
            }
            val coluna=LinearLayout(ctx).apply { orientation=LinearLayout.VERTICAL }
            coluna.addView(TextView(ctx).apply {
                text=t(rotulo).uppercase();Responsivo.tamanho(this, 10.5f);letterSpacing=.1f
                setTextColor(p.secundario);setPadding(0,0,0,dp(3))
            })
            coluna.addView(TextView(ctx).apply {
                text=valor;Responsivo.tamanho(this, 14.5f);setTypeface(null,Typeface.BOLD);setTextColor(p.texto)
            })
            linha.addView(coluna,LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
            if (previa!=null && previa.isNotEmpty()) {
                val amostras=LinearLayout(ctx).apply { orientation=LinearLayout.HORIZONTAL }
                previa.forEach { cor ->
                    amostras.addView(View(ctx).apply { background=shape(cor,p.borda) },
                        LinearLayout.LayoutParams(dp(20),dp(14)).apply { marginEnd=dp(4) })
                }
                linha.addView(amostras)
            }
            linha.addView(TextView(ctx).apply {
                text="›";Responsivo.tamanho(this, 22f);gravity=Gravity.CENTER;setTextColor(p.acento)
                setPadding(dp(10),0,dp(2),0);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
            return linha
        }
        val dialog=DialogoAnimado(activity);dialog.setCanceledOnTouchOutside(true)
        var visualAlterado=false
        dialog.setOnDismissListener { if (visualAlterado && !activity.isFinishing && !activity.isDestroyed) activity.recreate() }
        // (20/12) O conteudo vira FUNCAO: o "Tamanho da interface" reescala a
        // janela ABERTA refazendo o conteudo no lugar -- nada de fechar/reabrir.
        fun conteudo(): ScrollView {
        val box=CartaoAnimado(ctx).apply { tag="wca_theme_manual" }
        box.addView(TextView(ctx).apply { text=t("Configurações do aplicativo");Responsivo.tamanho(this, 19f);setTypeface(null,Typeface.BOLD);setTextColor(p.acento);gravity=Gravity.CENTER })
        // 20/12: a porta vira um selo logo abaixo do titulo -- so o numero, um
        // pouco maior e sem rotulo; a linha "Porta conectada 3000" ficava esquisita.
        box.addView(TextView(ctx).apply {
            val porta = com.wca.independente.ApiLocal.portaAtual()
            text = porta.toString()
            Responsivo.tamanho(this, 17f); setTypeface(null, Typeface.BOLD); setTextColor(p.acento)
            gravity = Gravity.CENTER
            background = shape(p.interno, p.borda)
            setPadding(dp(14), dp(1), dp(14), dp(1))
            contentDescription = t("Porta conectada") + ": " + porta
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(10); bottomMargin = dp(12)
        })
        fun heading(label:String)=TextView(ctx).apply { text=t(label);Responsivo.tamanho(this, 14f);setTypeface(null,Typeface.BOLD);setTextColor(p.texto);setPadding(0,dp(10),0,dp(8)) }
        // ---- Tema e idioma em CAMPOS DE SELEÇÃO.
        // Antes eram 15 cartões (14 temas + o padrão) numa grade de duas colunas
        // e mais seis opções de idioma em radios: a tela de Configurações virava
        // duas páginas de rolagem só para mostrar escolhas que já estão feitas.
        // Agora cada uma ocupa UMA linha — "Tema: Noite de gala" com as cores
        // atuais à vista — e a lista completa abre ao tocar.
        box.addView(View(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)))
        val temaAtual = TemaWca.paletas.firstOrNull { it.id == TemaWca.selecionado(activity) } ?: TemaWca.paletas.first()
        box.addView(campoSelecao(
            "Tema", t(temaAtual.nome),
            listOf(temaAtual.bg, temaAtual.superficie, temaAtual.acento)
        ) {
            seletor(activity, t("Tema"), TemaWca.paletas.map { tema ->
                Opcao(tema.id, t(tema.nome), listOf(tema.bg, tema.superficie, tema.interno, tema.acento))
            }, TemaWca.selecionado(activity), 2) { id ->
                if (TemaWca.selecionado(activity) != id) {
                    TemaWca.definir(activity, id); visualAlterado = true; dialog.dismiss()
                }
            }
        })
        val idiomas = listOf(
            "auto" to t("Idioma do aparelho"), "pt" to "Português", "en" to "English",
            "it" to "Italiano", "fr" to "Français", "ru" to "Русский"
        )
        val idiomaAtual = IdiomaWca.selecionado(activity)
        box.addView(TextView(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)))
        box.addView(campoSelecao(
            "Idioma", idiomas.firstOrNull { it.first == idiomaAtual }?.second ?: t("Idioma do aparelho"), null
        ) {
            seletor(activity, t("Idioma"), idiomas.map { (id, nome) -> Opcao(id, nome) }, idiomaAtual, 1) { id ->
                if (IdiomaWca.selecionado(activity) != id) {
                    IdiomaWca.definir(activity, id); visualAlterado = true; dialog.dismiss()
                }
            }
        })
        // ---- Porta: agora e' o selo no alto da janela (20/12); a linha antiga
        // ("Porta conectada 3000") saiu porque ficava esquisita no meio da lista.
        box.addView(View(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)))
        // ---- Tamanho da interface: o "DPI" do aplicativo. Multiplica a
        // densidade (EscalaTela) e o zoom das telas HTML (WebViewEscala): ao
        // aumentar, TUDO aumenta; ao diminuir, tudo diminui. Cada toque grava e
        // recria a tela já no novo tamanho — por isso toque único, sem segurar.
        fun aplicarEscala(novo: Float) {
            EscalaTela.definirEscalaUsuario(activity, novo)
            EscalaTela.aplicarAoVivo(activity)
            ctx = EscalaTela.contextoComEscala(activity)
            visualAlterado = true
            // A janela ABERTA se reescala no lugar: o conteudo refeito mede com
            // a densidade nova. O recreate acontece so' quando o usuario FECHA.
            dialog.setContentView(conteudo())
            dialog.window?.setLayout((activity.resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(460)), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        // O número do tamanho é também o REDEFINIR: um toque volta tudo a 100%
        // (17/12, pedido do usuario -- antes so' dava para voltar no tapa-tapa).
        val escalaValor = TextView(ctx).apply {
            // O número mostrado anda 4 pontos abaixo do real: o padrão real é 104%
            // e aparece como "100%" (pedido de 21/12). Os passos seguem de 5 em 5.
            text = ((EscalaTela.escalaUsuario(activity) * 100).toInt() - 4).toString() + "%"
            Responsivo.tamanho(this, 14f); setTypeface(null, Typeface.BOLD); setTextColor(p.acento)
            gravity = Gravity.CENTER
            isClickable = true; isFocusable = true
            contentDescription = t("Redefinir para 100%")
            setOnClickListener {
                if (EscalaTela.escalaUsuario(activity) != EscalaTela.ESCALA_PADRAO) aplicarEscala(EscalaTela.ESCALA_PADRAO)
            }
        }
        /** Passo de 5% -- 17/12: era 10% e, por um erro, o valor pulava direto aos limites. */
        fun botaoEscala(simbolo: String, passo: Int) = TextView(ctx).apply {
            text = simbolo; Responsivo.tamanho(this, 18f); gravity = Gravity.CENTER
            setTextColor(p.acento); isClickable = true; isFocusable = true
            background = shape(p.bg, p.borda)
            setOnClickListener {
                val atual = EscalaTela.escalaUsuario(activity)
                val novo = ((Math.round(atual * 20) + passo) / 20f)
                    .coerceIn(EscalaTela.ESCALA_USUARIO_MIN, EscalaTela.ESCALA_USUARIO_MAX)
                if (novo == atual) return@setOnClickListener
                aplicarEscala(novo)
            }
        }
        val passoEscala = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = shape(p.interno, p.borda); setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        passoEscala.addView(botaoEscala("−", -1), LinearLayout.LayoutParams(dp(32), dp(32)))
        passoEscala.addView(escalaValor, LinearLayout.LayoutParams(dp(50), dp(32)))
        passoEscala.addView(botaoEscala("+", 1), LinearLayout.LayoutParams(dp(32), dp(32)))
        val linhaEscala = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(2))
        }
        linhaEscala.addView(TextView(ctx).apply {
            text = t("Tamanho da interface"); Responsivo.tamanho(this, 13f); setTextColor(p.texto)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        linhaEscala.addView(passoEscala)
        box.addView(linhaEscala)
        // 18/12: o pedido foi NAO exibir a dica da escala ("Aumenta ou diminui tudo...").
        box.addView(caixa(t("Animação ao abrir e fechar janelas"), IdiomaWca.animacoes(activity)) { on -> IdiomaWca.definirAnimacoes(activity,on) })
        box.addView(caixa(t("Toque ao clicar em botões"), SomCliques.ligado(activity)) { on -> SomCliques.definirLigado(activity,on) })
        val sonsDisponiveis = MidiasWca.sons(activity)
        box.addView(campoSelecao(
            "Som do clique",
            if (sonsDisponiveis.isEmpty()) t("Nenhum som baixado") else SomCliques.somEscolhido(activity).removeSuffix(".mp3"),
            null
        ) {
            if (sonsDisponiveis.isEmpty()) {
                AvisoCurto.mostrar(activity, t("Baixe as mídia pelo menu primeiro"))
            } else {
                seletor(activity, t("Som do clique"),
                    sonsDisponiveis.map { f -> Opcao(f.name, f.name.removeSuffix(".mp3")) },
                    SomCliques.somEscolhido(activity), 1) { id ->
                    SomCliques.definirSom(activity, id)
                    SomCliques.tocar(activity)
                    visualAlterado = true; dialog.dismiss()
                }
            }
        })
        box.addView(TextView(ctx).apply { text=t("As bordas animadas não são alteradas.");Responsivo.tamanho(this, 12f);setTextColor(p.secundario);setPadding(0,dp(4),0,dp(6)) })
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
        val estado=TextView(ctx).apply {
            text=rotuloEstado();Responsivo.tamanho(this, 12f);setTextColor(p.secundario);setPadding(0,dp(2),0,dp(6))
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
            val campo=LinearLayout(ctx).apply { orientation=LinearLayout.VERTICAL }
            val linha=LinearLayout(ctx).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(6),0,dp(6)) }
            linha.addView(TextView(ctx).apply { text=rotulo;Responsivo.tamanho(this, 14f);setTextColor(p.texto) },LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
            // Amostra da cor atual (ou tracejado neutro quando usa o tema).
            val mostra=TextView(ctx).apply {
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
            linha.addView(mostra,LinearLayout.LayoutParams(dp(22),dp(22)))
            campo.addView(linha)
            box.addView(campo)
        }
        campoCor(t("Título e borda"), com.wca.independente.flash.FlashEventos.corGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirCorGlobal(activity,it) }
        campoCor(t("Texto"), com.wca.independente.flash.FlashEventos.textoGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirTextoGlobal(activity,it) }
        campoCor(t("Fundo"), com.wca.independente.flash.FlashEventos.fundoGlobal(activity)) { com.wca.independente.flash.FlashEventos.definirFundoGlobal(activity,it) }
        box.addView(caixa(t("Avisar pela notificação"), com.wca.independente.flash.FlashEventos.avisos(activity)) { marcado ->
            com.wca.independente.flash.FlashEventos.definirAvisos(activity,marcado)
        })
        // Segundos do modo global, num passo compacto: antes era um EditText que
        // ocupava a largura inteira da tela para mostrar um numero de um digito
        // (print de 09/12). Agora e' uma caixinha "− 5s +" alinhada a direita.
        // A tarefa FLASH de um perfil continua com o tempo dela.
        val segundos = TextView(ctx).apply {
            text = com.wca.independente.flash.FlashEventos.segundosGlobais(activity).toString() + "s"
            Responsivo.tamanho(this, 14f); setTypeface(null, Typeface.BOLD); setTextColor(p.acento)
            gravity = Gravity.CENTER
            contentDescription = t("Tempo na tela") + ": " +
                com.wca.independente.flash.FlashEventos.segundosGlobais(activity) + "s"
        }
        /** Soma [passo] e devolve false quando ja' esta' no limite (1..300). */
        fun mudarSegundos(passo: Int): Boolean {
            val atual = com.wca.independente.flash.FlashEventos.segundosGlobais(activity)
            val novo = (atual + passo).coerceIn(1, 300)
            if (novo == atual) return false
            com.wca.independente.flash.FlashEventos.definirSegundosGlobais(activity, novo)
            segundos.text = novo.toString() + "s"
            segundos.contentDescription = t("Tempo na tela") + ": " + novo + "s"
            return true
        }
        fun botaoPasso(simbolo: String, quanto: Int) = TextView(ctx).apply {
            text = simbolo; Responsivo.tamanho(this, 18f); gravity = Gravity.CENTER
            setTextColor(p.acento); isClickable = true; isFocusable = true
            background = shape(p.bg, p.borda)
            setOnClickListener { mudarSegundos(quanto) }
            // 1 a 300 segundos a um toque de cada vez seria tedioso no +: segurar
            // o botao repete a cada 120 ms (o toque simples continua +1).
            val repetidor = object : Runnable {
                override fun run() {
                    if (mudarSegundos(quanto)) postDelayed(this, 120L) else removeCallbacks(this)
                }
            }
            setOnLongClickListener { postDelayed(repetidor, 350L); true }
            setOnTouchListener { _, evento ->
                if (evento.actionMasked == android.view.MotionEvent.ACTION_UP ||
                    evento.actionMasked == android.view.MotionEvent.ACTION_CANCEL) removeCallbacks(repetidor)
                false
            }
        }
        val passo = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = shape(p.interno, p.borda); setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        passo.addView(botaoPasso("−", -1), LinearLayout.LayoutParams(dp(32), dp(32)))
        passo.addView(segundos, LinearLayout.LayoutParams(dp(50), dp(32)))
        passo.addView(botaoPasso("+", 1), LinearLayout.LayoutParams(dp(32), dp(32)))
        val linhaSegundos = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(2))
        }
        linhaSegundos.addView(TextView(ctx).apply {
            text = t("Tempo na tela"); Responsivo.tamanho(this, 13f); setTextColor(p.texto)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        linhaSegundos.addView(passo)
        box.addView(linhaSegundos)
        box.addView(TextView(ctx).apply {
            text=t("Servem para o modo acima. A tarefa Flash de um perfil usa o tempo definido no próprio perfil.")
            Responsivo.tamanho(this, 12f);setTextColor(p.secundario);setPadding(0,dp(2),0,dp(6))
        })
        // Um cartão de teste na hora: serve para ver as cores escolhidas e conferir
        // a janela sobreposta sem depender de um evento real do webhook.
        box.addView(Button(ctx).apply {
            text=t("TESTAR FLASH");Responsivo.tamanho(this, 13f);setTextColor(p.acento);background=shape(p.interno,p.acento)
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
                // VOLTA assim que o cartao sai (fechado no X ou ao fim da contagem).
                // Antes a volta era um postDelayed do tempo INTEIRO: fechar o cartao
                // no X deixava a tela de Configuracoes "presa" ate o relogio acabar
                // (relato de 09/12: "demora muito para retornar").
                val espera=com.wca.independente.flash.FlashEventos.segundosGlobais(activity)
                dialog.hide()
                com.wca.independente.flash.FlashEventos.enfileirar(activity.applicationContext,cartao)
                val principal=android.os.Handler(android.os.Looper.getMainLooper())
                var voltou=false
                fun voltar() {
                    if (voltou) return
                    voltou=true
                    if (!activity.isFinishing && !activity.isDestroyed) runCatching { dialog.show() }
                }
                com.wca.independente.flash.FlashEventos.registrarSaidaDaTela { principal.post { voltar() } }
                // Rede de seguranca: se o cartao nao chegar a abrir (sem permissao
                // de sobreposicao, por exemplo), a tela volta no fim do tempo.
                principal.postDelayed({ voltar(); com.wca.independente.flash.FlashEventos.registrarSaidaDaTela(null) }, (espera.toLong() + 1) * 1000L)
            }
        })
        box.addView(Button(ctx).apply { text=t("FECHAR");setTextColor(p.texto);background=shape(p.interno,p.borda);setOnClickListener { dialog.dismiss() } })
        return object:ScrollView(ctx) {
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
                val max=(activity.resources.displayMetrics.heightPixels*.78f).toInt()
                super.onMeasure(widthMeasureSpec,View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST))
            }
        }.apply { isFillViewport=false;addView(box) }
        }
        dialog.setContentView(conteudo());dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener { dialog.window?.setLayout((activity.resources.displayMetrics.widthPixels-dp(32)).coerceAtMost(dp(480)),ViewGroup.LayoutParams.WRAP_CONTENT) }
        dialog.show()
    }
}
