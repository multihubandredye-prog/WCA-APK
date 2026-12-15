# -*- coding: utf-8 -*-
"""1.1.121 -- a contagem de nao lidas sai do titulo e vira campo (medido na JVM)."""
import pathlib

passos = []
JAVA = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java')
KOT = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas/NotificacoesApp.kt')

JAVA_NOVO = r'''    /**
     * O titulo de um chat chega com o contador de nao lidas escrevido dentro dele:
     * "Divulgação 02 (135 mensagens): ~Diego" (16/12, 18:43, print do cartao do Flash).
     *
     * A contagem nao e' titulo de nada: e' o badge que o aplicativo mantem ali, e ele muda a
     * cada mensagem nova -- entrava no cartao que a pessoa escreveu e fazia o mesmo aviso
     * parecer novidade outra vez na marca de "so' notificacoes novas". Entao o campo titulo
     * sai limpo e o numero ganha campo proprio ("nao_lidas"), vazio quando o aviso nao traz
     * contagem nenhuma.
     *
     * Cai apenas o parentese que e' contagem: "(3 paradas)", "(2019)" ou um "(oi)" no nome do
     * grupo ficam onde estao, porque nao tem palavra de mensagem dentro.
     *
     * @return [titulo sem o contador, contador] -- contador vazio quando nao havia nenhum
     */
    public static String[] separarContagemDoTitulo(String titulo) {
        String bruto = titulo == null ? "" : titulo;
        java.util.regex.Matcher m = CONTAGEM_DO_TITULO.matcher(bruto);
        if (!m.find()) return new String[]{bruto.trim(), ""};
        String limpo = (bruto.substring(0, m.start()) + bruto.substring(m.end())).trim();
        limpo = limpo.replaceAll(" +:", ":").replaceAll(" {2,}", " ").trim();
        return new String[]{limpo, m.group(1)};
    }

    /** O parentese com numero e palavra de mensagem: a unica forma que e' contador. */
    private static final java.util.regex.Pattern CONTAGEM_DO_TITULO = java.util.regex.Pattern.compile(
            " *[(\\[] *([0-9]{1,4})[- ]*(?:(?:novas?|new|neue|nuovi|nuove|nouvelles?|nouveaux|"
            + "новых?|nowych|de|do|der)[- ]*)?(?:mensagens?|messages?|mensajes|mesajes|messaggi|"
            + "nachrichten|notifica[cç][oõ]es?|notifications?|avisos?|recados?|"
            + "сообщени(?:й|я|е)|msgs?)[ -]*[)\\]]",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);

    /**
     * A notificacao postada casa com os filtros do gatilho de notificacao.
'''
j = JAVA.read_text(encoding='utf-8')
DOC = '''    /**
     * A notificacao postada casa com os filtros do gatilho de notificacao.
'''
if 'separarContagemDoTitulo' in j:
    passos.append('MotorFluxo.java (ja)')
else:
    assert j.count(DOC) == 1, 'a ancora do javadoc apareceu %d vezes' % j.count(DOC)
    JAVA.write_text(j.replace(DOC, JAVA_NOVO, 1), encoding='utf-8')
    passos.append('MotorFluxo.java: separarContagemDoTitulo')

k = KOT.read_text(encoding='utf-8')
trocas = [
    ('''    val CAMPOS = listOf("pacote", "app", "titulo", "texto", "subtexto", "linhas", "categoria",
        "carimbo", "hora", "data", "data_hora")''',
     '''    val CAMPOS = listOf("pacote", "app", "titulo", "texto", "subtexto", "linhas", "categoria",
        "carimbo", "hora", "data", "data_hora", "nao_lidas")'''),
    ('''        "notif_hora" to "hora", "notif_data" to "data", "notif_data_hora" to "data_hora",''',
     '''        // 16/12, 18:43, print do cartao: "a variavel ta mostrando tambem as mensagens nao lidas,
        // seria melhor colocar uma variavel separada para isso". O contador que o WhatsApp escreve
        // dentro do titulo saiu do titulo e passou a ter nome proprio.
        "notif_nao_lidas" to "nao_lidas",
        "notif_hora" to "hora", "notif_data" to "data", "notif_data_hora" to "data_hora",'''),
    ('''        val titulo = texto(ex?.get(Notification.EXTRA_TITLE), 400)
        val corpo = if (grande.isNotEmpty()) grande else curto''',
     '''        val bruto = texto(ex?.get(Notification.EXTRA_TITLE), 400)
        // "Divulgação 02 (135 mensagens): ~Diego" -> titulo "Divulgação 02: ~Diego", contador "135"
        val particao = MotorFluxo.separarContagemDoTitulo(bruto)
        val titulo = particao[0]
        val naoLidas = particao[1]
        val corpo = if (grande.isNotEmpty()) grande else curto'''),
    ('''            "titulo" to titulo,''',
     '''            "titulo" to titulo, "nao_lidas" to naoLidas,'''),
]
for de, para in trocas:
    # a ancora nova tem de ser testada primeiro: em duas das quatro trocas o texto velho
    # continua dentro do novo, e a pasada repetida duplicava o bloco (16/12, 19:2x)
    if para in k and de not in k:
        continue
    elif de in k:
        k = k.replace(de, para, 1)
    else:
        raise SystemExit('ancara do kotlin nao bate: %r' % de[:50])
KOT.write_text(k, encoding='utf-8')
passos.append('NotificacoesApp.kt: campo nao_lidas')
print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
