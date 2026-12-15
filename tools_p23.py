# -*- coding: utf-8 -*-
"""1.1.117 -- motor: o resumo de grupo ('7 novas mensagens') deixa de acionar o perfil.

Passos independentes e idempotentes (roda mais de uma vez sem repetir nada).
"""
import pathlib

T = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas')
feitos = []


def tocar(nome, caminho, pares):
    s = caminho.read_text(encoding='utf-8')
    mudou = False
    for antes, depois in pares:
        if depois in s and antes not in s:
            continue                      # ja aplicado
        if antes not in s:
            raise SystemExit('ANCORA AUSENTE em %s: %r' % (nome, antes[:70]))
        if s.count(antes) != 1:
            raise SystemExit('ANCORA NAO UNICA em %s: %r' % (nome, antes[:70]))
        s = s.replace(antes, depois)
        mudou = True
    if mudou:
        caminho.write_text(s, encoding='utf-8')
    feitos.append(nome)


# ---------------------------------------------------------------- MotorFluxo.java
MOTOR = T / 'MotorFluxo.java'
tocar('motor: campo do gatilho', MOTOR, [
    ("""        public final String notificacaoApp, notificacaoCampo;
        public final boolean notificacaoNovos;""",
     """        public final String notificacaoApp, notificacaoCampo;
        public final boolean notificacaoNovos;
        /**
         * Ignora o resumo de grupo: a linha que o proprio Android monta juntando os avisos
         * de um chat ("Divulgação 02", "7 novas mensagens"). Nao e' mensagem de ninguem --
         * e' a soma delas -- e muda de texto a cada mensagem nova, entao passa no filtro de
         * "so' notificacoes novas" e acionava o perfil uma segunda vez por conversa.
         */
        public final boolean notificacaoSemGrupo;"""),
    ("""            this(tipo, comparacao, texto, formatos, cartao, enquetePergunta, enqueteTitulo, enqueteOpcoes,
                 chamadaTipo, "", "AMBOS", true);""",
     """            this(tipo, comparacao, texto, formatos, cartao, enquetePergunta, enqueteTitulo, enqueteOpcoes,
                 chamadaTipo, "", "AMBOS", true, false);"""),
    ("""                       String chamadaTipo, String notificacaoApp, String notificacaoCampo,
                       boolean notificacaoNovos) {""",
     """                       String chamadaTipo, String notificacaoApp, String notificacaoCampo,
                       boolean notificacaoNovos, boolean notificacaoSemGrupo) {"""),
    ("""            this.notificacaoNovos = !deNotificacao || notificacaoNovos;""",
     """            this.notificacaoNovos = !deNotificacao || notificacaoNovos;
            this.notificacaoSemGrupo = !deNotificacao || notificacaoSemGrupo;"""),
])
tocar('motor: a casa ignora o resumo', MOTOR, [
    ("""        if (g.notificacaoNovos && "false".equals(campo(campos, "nova"))) return false;""",
     """        if (g.notificacaoNovos && "false".equals(campo(campos, "nova"))) return false;
        // O resumo de grupo nao e' mensagem de ninguem: com a chave ligada ele fica de fora.
        // Sem a marca no mapa (leitura antiga, teste) o aviso vale como individual.
        if (g.notificacaoSemGrupo && "true".equals(campo(campos, "grupo"))) return false;"""),
])

# ------------------------------------------------------------- NotificacoesApp.kt
APP = T / 'NotificacoesApp.kt'
tocar('aviso: o campo grupo no mapa', APP, [
    ("""            "tag" to (sbn.tag ?: ""), "id" to sbn.id.toString(),""",
     """            "tag" to (sbn.tag ?: ""), "id" to sbn.id.toString(),
            // A linha que junta os avisos do mesmo chat. sbn.isGroup e' API 24 e e' publico:
            // o que o Tasker mostra como "Group Summary" -- aqui vira filtro de gatilho.
            "grupo" to (if (runCatching { sbn.isGroup }.getOrDefault(false)) "true" else "false"),"""),
])
tocar('aviso: {notif_grupo}', APP, [
    ("""        "notif_categoria" to "categoria",""",
     """        "notif_categoria" to "categoria", "notif_grupo" to "grupo","""),
])
tocar('trilha: guarda se era resumo', APP, [
    ("""            .put("novo", campos["nova"] ?: "true")""",
     """            .put("novo", campos["nova"] ?: "true")
            .put("grupo", campos["grupo"] ?: "false")"""),
])

# ----------------------------------------------------------------- LeitorFluxos.kt
LEITOR = T / 'LeitorFluxos.kt'
tocar('leitor: le a nova chave', LEITOR, [
    ("""                        g.optBoolean("notificacaoNovos",true))""",
     """                        g.optBoolean("notificacaoNovos",true),g.optBoolean("notificacaoSemGrupo",false))"""),
])

# ------------------------------------------------------------ ArmazenamentoFluxos.kt
ARMA = T / 'ArmazenamentoFluxos.kt'
tocar('validador: a chave nova e booleana', ARMA, [
    ("""                    require(!g.has("notificacaoNovos") || g.opt("notificacaoNovos") is Boolean)""",
     """                    require(!g.has("notificacaoSemGrupo") || g.opt("notificacaoSemGrupo") is Boolean)
                    require(!g.has("notificacaoNovos") || g.opt("notificacaoNovos") is Boolean)"""),
])

print('%d passos ok: %s' % (len(feitos), ', '.join(feitos)))
