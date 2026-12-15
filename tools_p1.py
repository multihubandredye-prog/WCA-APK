# -*- coding: utf-8 -*-
"""Seletor de aplicativo (com icone) e o acesso as notificacoes entrando na tela
de permissoes do aplicativo (16/12, cobrado no aparelho sobre a 1.1.112).

Lote A -- NotificacoesApp.kt: a lista completa com a marca "lancavel", o icone em
data URL e usadaEmAlgumPerfil() no padrao da localizacao e dos contatos.
Lote B -- TelaTarefas.kt: a ponte do icone.
Lote C -- MainActivity.kt: o atalho PERMITIR ACESSO AS NOTIFICACOES na lista de
permissoes necessarias, condicionado a existir perfil que espera aviso.
"""
import pathlib

TAREFAS = pathlib.Path('android-wca/app/src/main/java/com/wca/independente')


def um(texto, alvo, troca, onde):
    n = texto.count(alvo)
    assert n == 1, '%s: ancora aparece %d vezes -> %r' % (onde, n, alvo[:70])
    return texto.replace(alvo, troca, 1)


# ---------------------------------------------------------------- A) NotificacoesApp
p = TAREFAS / 'tarefas/NotificacoesApp.kt'
s = p.read_text(encoding='utf-8')

antigo = s[s.index('    /**\n     * Os aplicativos instalados que abrem alguma coisa'):]
assert antigo.rstrip().endswith('}')
novo = '''    @Volatile private var listaCache: String? = null

    /**
     * Todos os aplicativos do aparelho: [{pacote, nome, lancavel}], ordenado pelo nome.
     *
     * O seletor do editor mostra primeiro os que abrem alguma coisa -- e' o que a pessoa
     * reconhece como "meus apps" -- e tem a chave "todos os aplicativos" para os que só
     * postam aviso e nunca aparecem na launcher. A marca vai junto de cada linha, numa
     * lista só: trocar a chave na tela nao custa outra leitura do PackageManager.
     *
     * Le-se uma vez por execucao do aplicativo (instalar app novo no meio de um cadastro
     * de perfil e' raro) e o teto de 900 protege o tablet carregado de servicos; a janela
     * pinta 60 por pagina, entao a WebView nunca recebe a lista inteira no DOM.
     */
    fun instalados(c: Context): String {
        listaCache?.let { return it }
        val saida = runCatching {
            val pm = c.packageManager
            val json = JSONArray()
            pm.getInstalledApplications(0)
                .map { info ->
                    Triple(info.packageName,
                        texto(runCatching { pm.getApplicationLabel(info) }.getOrDefault(info.packageName), 120),
                        runCatching { pm.getLaunchIntentForPackage(info.packageName) != null }.getOrDefault(false))
                }
                .sortedBy { it.second.lowercase(java.util.Locale.ROOT) }
                .take(900)
                .forEach { (pacote, nome, lancavel) ->
                    json.put(JSONObject().put("pacote", pacote).put("nome", nome).put("lancavel", lancavel))
                }
            json.toString()
        }.getOrDefault("[]")
        if (saida != "[]") listaCache = saida
        return saida
    }

    /**
     * O icone de um aplicativo, em data URL (PNG de 96 px) para a WebView desenhar direto.
     *
     * Nao vai na lista: 900 icones empacotados de uma vez pesariam megabytes na ponte. A
     * janela pede o icone de cada linha que aparece, e guarda o que ja recebeu.
     */
    private val icones = java.util.LinkedHashMap<String, String>()

    fun icone(c: Context, pacote: String): String {
        if (!pacote.matches(Regex("[A-Za-z0-9._+-]{1,200}"))) return ""
        synchronized(icones) { icones[pacote]?.let { return it } }
        val url = runCatching {
            val desenho = c.packageManager.getApplicationIcon(pacote)
            val lado = 96
            val bmp = android.graphics.Bitmap.createBitmap(lado, lado, android.graphics.Bitmap.Config.ARGB_8888)
            val tela = android.graphics.Canvas(bmp)
            desenho.setBounds(0, 0, lado, lado)
            desenho.draw(tela)
            val bytes = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bytes)
            bmp.recycle()
            "data:image/png;base64," + android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP)
        }.getOrDefault("")
        synchronized(icones) {
            if (icones.size > 160) icones.clear()
            icones[pacote] = url
        }
        return url
    }

    @Volatile private var cacheUsada: Pair<Long, Boolean>? = null

    /**
     * Algum perfil espera notificacao de algum aplicativo?
     *
     * Mesma regra da localizacao e dos contatos (16/12): o acesso as notificacoes e' uma
     * permissao do aparelho, entao entra na lista de "PERMISSOES NECESSARIAS" da primeira
     * abertura -- e so' ali, quando algum perfil realmente vai precisar. Ler o arquivo
     * cru, e nao o LeitorFluxos: um perfil ainda invalido tambem precisa do aviso.
     */
    fun usadaEmAlgumPerfil(c: Context): Boolean = runCatching {
        val arquivo = java.io.File(java.io.File(c.filesDir, "tarefas"), "fluxos.json")
        val marca = if (arquivo.isFile) arquivo.lastModified() else -1L
        val anterior = cacheUsada
        if (anterior != null && anterior.first == marca) anterior.second
        else {
            val achou = temAvisoDeApp(JSONObject(ArmazenamentoFluxos.listar(c)))
            cacheUsada = marca to achou
            achou
        }
    }.getOrDefault(false)

    private fun temAvisoDeApp(raiz: JSONObject): Boolean {
        val fluxos = raiz.optJSONArray("fluxos") ?: return false
        for (i in 0 until fluxos.length()) {
            val f = fluxos.optJSONObject(i) ?: continue
            if (f.optString("tipoGatilho") == "NOTIFICACAO") return true
            val gs = f.optJSONArray("gatilhos") ?: continue
            for (j in 0 until gs.length()) {
                if (gs.optJSONObject(j)?.optString("tipo") == "NOTIFICACAO") return true
            }
        }
        return false
    }
}
'''
s = s.replace(antigo, novo, 1)
p.write_text(s, encoding='utf-8')
print('A) NotificacoesApp: lista com lancavel, icone em data URL, usadaEmAlgumPerfil')

# ---------------------------------------------------------------- B) TelaTarefas
p = TAREFAS / 'tarefas/TelaTarefas.kt'
t = p.read_text(encoding='utf-8')
a = "        @JavascriptInterface fun permissaoNotificacoes(): Boolean ="
b = """        @JavascriptInterface fun iconeAplicativo(pacote: String): String =
            NotificacoesApp.icone(activity.applicationContext, pacote)
        @JavascriptInterface fun permissaoNotificacoes(): Boolean ="""
t = um(t, a, b, 'TelaTarefas')
p.write_text(t, encoding='utf-8')
print('B) TelaTarefas: ponte do icone')

# ---------------------------------------------------------------- C) MainActivity
p = TAREFAS / 'MainActivity.kt'
m = p.read_text(encoding='utf-8')
a = """        // Só aparece quando alguma tarefa mexe nas fotos da agenda (029/030).
        val agendaMissing = AgendaContatos.usadaEmAlgumPerfil(this) && !AgendaContatos.permitida(this)"""
b = a + """
        // Só aparece quando algum perfil espera notificação de aplicativo (16/12). O
        // acesso é do Android (Ajustes > Acesso especial > Apps de notificação): o WCA não
        // pode pedir sozinho, só levar a pessoa até a tela -- como na sobreposição do Flash.
        val ouvinteFaltando = com.wca.independente.tarefas.NotificacoesApp.usadaEmAlgumPerfil(this) &&
            !com.wca.independente.tarefas.NotificacoesApp.acessoLiberado(this)"""
m = um(m, a, b, 'MainActivity: flag')
a = "            !localizacaoMissing && !agendaMissing && !instalacaoFaltando && !flashSemSobreposicao) return"
b = "            !localizacaoMissing && !agendaMissing && !ouvinteFaltando && !instalacaoFaltando && !flashSemSobreposicao) return"
m = um(m, a, b, 'MainActivity: guarda de saida')
a = """        if (agendaMissing) shortcut("PERMITIR ACESSO AOS CONTATOS", "Uma tarefa atualiza as fotos de perfil do WhatsApp na agenda do aparelho. O Android precisa de permissão para ler e alterar os contatos.") {
            pedirAgenda()
        }"""
b = a + """
        if (ouvinteFaltando) shortcut("PERMITIR ACESSO ÀS NOTIFICAÇÕES", "Um perfil é acionado quando um aplicativo posta uma notificação. O Android chama isso de “aplicativos de notificação”: sem esse acesso nenhum aviso chega ao WCA, e nada é lido ou enviado sem perfil correspondente.") {
            com.wca.independente.tarefas.NotificacoesApp.abrirAcesso(this)
        }"""
m = um(m, a, b, 'MainActivity: atalho')
p.write_text(m, encoding='utf-8')
print('C) MainActivity: o acesso às notificações entrou na lista de permissões')
