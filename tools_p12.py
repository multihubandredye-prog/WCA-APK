# -*- coding: utf-8 -*-
"""1.1.115 -- Flash do perfil maleavel (titulo e texto proprios, com variaveis).

O pedido no aparelho, com o print da 'Caixa de Diálogo' do Tasker (%evtprm1..8 no
texto): quando o Flash e' uma tarefa de PERFIL, a pessoa quer escolher o que
aparece -- exibir so' o titulo do aviso, por exemplo. O cartao automatico nao
deixa: ele sempre escreve todos os campos do evento.

Entra titulo e texto livres na tarefa de Flash, trocados pelas variaveis do
perfil no mesmo variaveis do WhatsApp. Vazio = o cartao automatico de sempre,
entao nenhum perfil existente muda de comportamento. O Flash global das
Configuracoes nao e' tocado: continua mostrando o evento cru da API.
"""
import pathlib

BASE = pathlib.Path('android-wca/app/src/main/java/com/wca/independente')
MOTOR = BASE / 'tarefas/MotorFluxo.java'
VARIAVEIS = BASE / 'tarefas/VariaveisEvento.java'
LEITOR = BASE / 'tarefas/LeitorFluxos.kt'
APP = BASE / 'tarefas/NotificacoesApp.kt'
FLASH = BASE / 'flash/FlashEventos.kt'
JANELA = BASE / 'flash/JanelaFlash.kt'
GERENCIADOR = BASE / 'tarefas/GerenciadorFluxos.kt'
ATIVIDADE = BASE / 'MainActivity.kt'


def aplicar(caminho, lotes):
    bruto = caminho.read_text(encoding='utf-8')
    for nome, antigo, novo in lotes:
        if novo in bruto:
            print('  ja estava:', nome)
            continue
        assert bruto.count(antigo) == 1, 'NO-FOUND[%s/%s] (%d) %s' % (caminho.name, nome, bruto.count(antigo), antigo[:80])
        bruto = bruto.replace(antigo, novo, 1)
        print('  ok:', nome)
    caminho.write_text(bruto, encoding='utf-8')


# ------------------------------------------------------------------ MotorFluxo.Acao
aplicar(MOTOR, [
    ('campos do flash',
     """        public final java.util.List<String> carrosselTitulos;""",
     """        public final java.util.List<String> carrosselTitulos;
        /**
         * Flash do PERFIL (16/12, cobrado com o print da 'Caixa de Diálogo' do Tasker):
         * titulo e texto que a pessoa escreve, com as variaveis trocadas na hora.
         *
         * Vazios, o cartao e' o automatico de sempre -- todos os campos do evento. O
         * pedido e' poder exibir so' o que interessa (apenas o titulo de um aviso, por
         * exemplo), entao o texto livre substitui a lista de campos quando existe.
         *
         * Vao como campos atribuidos depois do construtor, e nao parametros dele: a
         * classe tem 35 chamadas ao construtor no projeto e nenhuma outra tarefa tem
         * a ver com o flash.
         */
        public String flashTitulo = "", flashTexto = "";"""),
])

# ------------------------------------------------------------------ VariaveisEvento
aplicar(VARIAVEIS, [
    ('trocar o texto livre',
     """        String conteudo = trocar(a.conteudo, fonte, proprias);""",
     """        String conteudo = trocar(a.conteudo, fonte, proprias);
        // O flash do perfil nao tem mensagem de envio: o que a pessoa escreve fica
        // nestes dois campos, e eles passam pelo MESMO trocacao do resto da tarefa.
        String flashTitulo = trocar(a.flashTitulo, fonte, proprias);
        String flashTexto = trocar(a.flashTexto, fonte, proprias);"""),
    ('contar na mexeu',
     """            || !titulos.equals(a.carrosselTitulos) || !java.util.Objects.equals(legenda, legendaOriginal)
            || texto != a.tarefaTexto;""",
     """            || !titulos.equals(a.carrosselTitulos) || !java.util.Objects.equals(legenda, legendaOriginal)
            || texto != a.tarefaTexto
            || !java.util.Objects.equals(flashTitulo, a.flashTitulo)
            || !java.util.Objects.equals(flashTexto, a.flashTexto);"""),
    ('levar na copia',
     """        return new MotorFluxo.Acao(a.tipo, conteudo, opcoes, texto, a.respostaId, imagem,
            a.encerramentoMinutos, a.tarefaLocalizacao, a.idStatus, a.alvos, a.imagemBotoes, titulo, rodape,
            titular, tipoChave, a.mencoes, a.carrosselImagens, botao, titulos, a.chamadaDuracao, a.chamadaAudioUrl);""",
     """        MotorFluxo.Acao saida = new MotorFluxo.Acao(a.tipo, conteudo, opcoes, texto, a.respostaId, imagem,
            a.encerramentoMinutos, a.tarefaLocalizacao, a.idStatus, a.alvos, a.imagemBotoes, titulo, rodape,
            titular, tipoChave, a.mencoes, a.carrosselImagens, botao, titulos, a.chamadaDuracao, a.chamadaAudioUrl);
        saida.flashTitulo = flashTitulo; saida.flashTexto = flashTexto;
        return saida;"""),
])

# ------------------------------------------------------------------ LeitorFluxos
aplicar(LEITOR, [
    ('helper',
     """    fun lerTarefaTexto(a: JSONObject): TarefaTexto? {""",
     """    /**
     * Titulo e texto livres do Flash do perfil (16/12).
     *
     * O corte de tamanho e' o mesmo da tela: o que passar disso seria cortado na hora
     * de desenhar o cartao, entao corta-se ja' na leitura e o perfil salvo e' o que roda.
     */
    private fun aplicarFlash(a: MotorFluxo.Acao, o: JSONObject) {
        a.flashTitulo = o.optString("flashTitulo", "").take(120)
        a.flashTexto = o.optString("flashTexto", "").take(2000)
    }

    fun lerTarefaTexto(a: JSONObject): TarefaTexto? {"""),
    ('chamada',
     """                            copia.optInt("chamadaDuracao",0),copia.optString("chamadaAudioUrl","")))
                    }
                }""",
     """                            copia.optInt("chamadaDuracao",0),copia.optString("chamadaAudioUrl","")))
                        // So' o ramo sem midia: um Flash nunca tem lista de imagens, entao o
                        // ultimo item da lista e' justamente a acao que acabou de entrar.
                        aplicarFlash(acoes[acoes.size - 1], copia)
                    }
                }"""),
])

# ------------------------------------------------------------------ NotificacoesApp
aplicar(APP, [
    ('variaveis de tempo',
     """        "notif_categoria" to "categoria", "notif_hora" to "carimbo",""",
     """        "notif_categoria" to "categoria",
        // O nome promete uma hora, e e' o que a pessoa vai ver: `carimbo` e' o
        // postTime em milissegundos (serve ao banco e a trilha), mas num texto de tarefa
        // 13 digitos nao servem para nada. As tres formas seguem a regra da casa
        // (VariaveisEvento: {time}, {date}, {datetime}).
        "notif_hora" to "hora", "notif_data" to "data", "notif_data_hora" to "data_hora","""),
    ('campos com hora legivel',
     """            "carimbo" to sbn.postTime.toString(),""",
     """            "carimbo" to sbn.postTime.toString(),
            "hora" to hora(sbn.postTime, "HH:mm:ss"), "data" to hora(sbn.postTime, "dd/MM/yyyy"),
            "data_hora" to hora(sbn.postTime, "dd/MM/yyyy HH:mm:ss"),"""),
    ('funcao hora',
     """    /** Texto de um extra: nunca null, sempre cortado (vai para a tela e para o rascunho). */""",
     """    /** O carimbo do aviso em texto, nos tres formatos que a pessoa pode pedir. */
    private fun hora(millis: Long, molde: String): String = runCatching {
        java.text.SimpleDateFormat(molde, java.util.Locale.getDefault()).format(java.util.Date(millis))
    }.getOrDefault(millis.toString())

    /** Texto de um extra: nunca null, sempre cortado (vai para a tela e para o rascunho). */"""),
    ('contrato dos campos',
     """    val CAMPOS = listOf("pacote", "app", "titulo", "texto", "subtexto", "linhas", "categoria", "carimbo")""",
     """    val CAMPOS = listOf("pacote", "app", "titulo", "texto", "subtexto", "linhas", "categoria",
        "carimbo", "hora", "data", "data_hora")"""),
])

# ------------------------------------------------------------------ FlashEventos
aplicar(FLASH, [
    ('mostrarDoEvento com texto livre',
     """    fun mostrarDoEvento(c: Context, e: MotorFluxo.Evento, segundos: String, aparencia: List<String>, registro: JSONObject? = null) {""",
     """    fun mostrarDoEvento(c: Context, e: MotorFluxo.Evento, segundos: String, aparencia: List<String>, registro: JSONObject? = null,
                       flashTitulo: String = "", flashTexto: String = "") {"""),
    ('montar la',
     """                e, tempo,
                cor.ifBlank { corGlobal(c) },
                texto.ifBlank { textoGlobal(c) },
                fundo.ifBlank { fundoGlobal(c) },""",
     """                e, tempo,
                cor.ifBlank { corGlobal(c) },
                texto.ifBlank { textoGlobal(c) },
                fundo.ifBlank { fundoGlobal(c) },"""),
    ('montar assinatura',
     """    fun montar(e: MotorFluxo.Evento, segundos: Int, cor: String, texto: String, fundo: String,
               imagem: String = "", midia: String = ""): Cartao {""",
     """    fun montar(e: MotorFluxo.Evento, segundos: Int, cor: String, texto: String, fundo: String,
               imagem: String = "", midia: String = "", tituloLivre: String = "", textoLivre: String = ""): Cartao {"""),
    ('montar titulo e corpo',
     """        return Cartao(
            tipo = e.tipo.name,
            titulo = "Evento: " + tipoLegivel(e.tipo.name),
            linhas = linhas,""",
     """        val corpo = textoLivre.trim()
        return Cartao(
            tipo = e.tipo.name,
            titulo = tituloLivre.trim().ifBlank { "Evento: " + tipoLegivel(e.tipo.name) },
            // Rotulo vazio = linha solta no cartao (MainActivity e JanelaFlash desenham
            // "rotulo: valor"; sem isto sairia ": meu texto"). O texto livre e' o pedido.
            linhas = if (corpo.isEmpty()) linhas else listOf("" to corpo),"""),
    ('chamada interna do montar',
     """                imagem = midia?.first.orEmpty(),
                midia = midia?.second.orEmpty()
            )""",
     """                imagem = midia?.first.orEmpty(),
                midia = midia?.second.orEmpty(),
                tituloLivre = flashTitulo, textoLivre = flashTexto
            )"""),
    ('mostrarDoAviso com texto livre',
     """    fun mostrarDoAviso(c: Context, campos: Map<String, String>, segundos: String, aparencia: List<String>) {""",
     """    fun mostrarDoAviso(c: Context, campos: Map<String, String>, segundos: String, aparencia: List<String>,
                       flashTitulo: String = "", flashTexto: String = "") {"""),
    ('montarDoAviso',
     """    fun montarDoAviso(campos: Map<String, String>, segundos: Int, cor: String, texto: String, fundo: String): Cartao {""",
     """    fun montarDoAviso(campos: Map<String, String>, segundos: Int, cor: String, texto: String, fundo: String,
                      tituloLivre: String = "", textoLivre: String = ""): Cartao {"""),
    ('montarDoAviso retorno',
     """        return Cartao(
            tipo = "NOTIFICACAO",
            titulo = "Aviso: " + app,
            linhas = linhas,""",
     """        val corpo = textoLivre.trim()
        return Cartao(
            tipo = "NOTIFICACAO",
            titulo = tituloLivre.trim().ifBlank { "Aviso: " + app },
            linhas = if (corpo.isEmpty()) linhas else listOf("" to corpo),"""),
    ('chamada interna do aviso',
     """        enfileirar(c, montarDoAviso(campos, tempo, cor.ifBlank { corGlobal(c) }, texto.ifBlank { textoGlobal(c) },
            fundo.ifBlank { fundoGlobal(c) }))""",
     """        enfileirar(c, montarDoAviso(campos, tempo, cor.ifBlank { corGlobal(c) }, texto.ifBlank { textoGlobal(c) },
            fundo.ifBlank { fundoGlobal(c) }, flashTitulo, flashTexto))"""),
    ('resumo do aviso sem rotulo vazio',
     """        val resumo = cartao.linhas.joinToString("\\n") { "${it.first}: ${it.second}" }.take(3500)""",
     """        val resumo = cartao.linhas.joinToString("\\n") { if (it.first.isEmpty()) it.second else "${it.first}: ${it.second}" }.take(3500)"""),
    ('linha da barra sem rotulo vazio',
     """            .setContentText(cartao.linhas.firstOrNull()?.let { "${it.first}: ${it.second}" }.orEmpty())""",
     """            .setContentText(cartao.linhas.firstOrNull()?.let { if (it.first.isEmpty()) it.second else "${it.first}: ${it.second}" }.orEmpty())"""),
])

# ------------------------------------------------------------------ desenhar o cartao
aplicar(JANELA, [
    ('linha solta',
     """        for ((rotulo, valor) in cartao.linhas) {
            corpo.addView(TextView(c).apply {
                text = "$rotulo: $valor\"""",
     """        for ((rotulo, valor) in cartao.linhas) {
            corpo.addView(TextView(c).apply {
                // rotulo vazio = texto livre da tarefa, sem prefixo
                text = if (rotulo.isEmpty()) valor else "$rotulo: $valor\""""),
])
aplicar(ATIVIDADE, [
    ('linha solta',
     """        for ((rotulo, valor) in cartao.linhas) {
            val linha = TextView(this).apply {
                text = "$rotulo: $valor\"""",
     """        for ((rotulo, valor) in cartao.linhas) {
            val linha = TextView(this).apply {
                // rotulo vazio = texto livre da tarefa, sem prefixo (16/12)
                text = if (rotulo.isEmpty()) valor else "$rotulo: $valor\""""),
])

# ------------------------------------------------------------------ GerenciadorFluxos
aplicar(GERENCIADOR, [
    ('caminho de mensagem',
     """                        runCatching { com.wca.independente.flash.FlashEventos.mostrarDoEvento(c,e,enviada.conteudo,enviada.alvos,registro) }""",
     """                        runCatching { com.wca.independente.flash.FlashEventos.mostrarDoEvento(c,e,enviada.conteudo,enviada.alvos,registro,enviada.flashTitulo,enviada.flashTexto) }"""),
    ('caminho da ocorrencia',
     """                runCatching { com.wca.independente.flash.FlashEventos.mostrarDoAviso(c, notificacao, preenchida.conteudo, preenchida.alvos) }""",
     """                runCatching { com.wca.independente.flash.FlashEventos.mostrarDoAviso(c, notificacao, preenchida.conteudo, preenchida.alvos, preenchida.flashTitulo, preenchida.flashTexto) }"""),
])

print('Kotlin/Java do flash maleavel aplicado.')
