# -*- coding: utf-8 -*-
"""1.1.120 -- o resumo de grupo deixa de ser decidido so' pela marca do Android.

Cobranca no aparelho (16/12, 18:08): "mesmo as notificacoes normais que tao chegando nao tao
ativando o perfil ... quando eu desmarcou comecou a exibir o flash". O Xiaomi do pedido marca
TODO aviso de chat como grupo, entao a chave ligada (que vem ligada desde o 1.1.119) comia
mensagem normal. O nucleo passa a reconhecer o resumo pelo que ele e': uma contagem.
"""
import pathlib

passos = []

JAVA = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java')
KOT = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas/NotificacoesApp.kt')

# string crua: o que esta' aqui e' o que vai para o .java, sem python comer barra
NVO = r'''    /**
     * O aviso e' a linha de resumo que o sistema junta, nao uma mensagem de alguem.
     *
     * Perguntar ao Android se a notificacao e' um resumo nao chega perto de bastar. Em ROM
     * que agrupa por conversa -- o Xiaomi da cobranca de 16/12, 18:08 -- todo aviso de chat
     * chega com a marca de grupo, e a chave "Ignorar o resumo do grupo" passava a comer
     * mensagem normal: nenhum perfil acionava, e desligar a chave era o unico jeito de ver
     * o Flash. Entao o resumo e' reconhecido pelo que ele e': uma contagem ("7 novas
     * mensagens", "Novas mensagens: 7", "+99 mais"). Sobra qualquer palavra fora do
     * vocabulario de contagem = alguem escreveu alguma coisa = nao e' resumo.
     *
     * Errar para o lado de nao reconhecer e' o barato: o resumo que escapa aciona o perfil
     * uma vez a mais, enquanto um aviso classificado por engano cala o perfil inteiro.
     */
    public static boolean pareceResumo(boolean marcadoGrupo, String titulo, String texto) {
        if (!marcadoGrupo) return false;
        String alvo = texto == null ? "" : texto.trim();
        if (alvo.isEmpty()) alvo = titulo == null ? "" : titulo.trim();
        return soContagem(alvo);
    }

    /** As palavras que uma linha de contagem pode ter, em todo idioma que o WCA fala. */
    private static final Set<String> VOCAB_RESUMO = new HashSet<>(Arrays.asList(
        "novo", "nova", "novos", "novas", "new", "neue", "neues", "nuovo", "nuova", "nuovi", "nuove",
        "nouveau", "nouvelle", "nouvelles", "nouveaux", "новых", "нового", "новые", "nowych", "nowe",
        "mensagem", "mensagens", "message", "messages", "nachricht", "nachrichten", "messaggio", "messaggi",
        "сообщений", "сообщения", "сообщение", "wiadomosci", "wiadomości",
        "notificação", "notificacao", "notificacoes", "notificações", "notification", "notifications",
        "aviso", "avisos", "recado", "recados", "alerta", "alertas",
        "conteúdo", "conteudo", "oculto", "oculta", "ocultos", "ocultas", "hidden", "escondido",
        "mais", "more", "menos", "other", "others", "outros", "outras", "otros", "autres", "andere",
        "altre", "другие", "restantes", "pendentes", "lidas", "não", "nao", "unread", "sem",
        "e", "and", "y", "et", "und", "de", "da", "dos", "das", "le", "la"));

    /** So' estas palavras, sem numero nenhum, ainda assim sao o resumo com conteudo escondido. */
    private static final Set<String> VOCAB_OCULTO = new HashSet<>(Arrays.asList(
        "conte\u00fado", "conteudo", "oculto", "oculta", "ocultos", "ocultas", "ocultar",
        "hidden", "escondido", "escondida"));

    /** A linha inteira e' numero e vocabulario de contagem? */
    private static boolean soContagem(String linha) {
        if (linha.isEmpty()) return true;   // resumo com o conteudo escondido pelo aplicativo
        // StringTokenizer com os sinais escritos por extenso: sem expressao regular, sem
        // escape para o javac recusar. Cada parte ou e' numero, ou tem de estar no vocabulario.
        java.util.StringTokenizer partes = new java.util.StringTokenizer(
                linha.toLowerCase(Locale.ROOT), " \t\u2026.:,;-+()[]{}\"'");
        int vistas = 0;
        boolean temNumero = false, soOculta = true;
        while (partes.hasMoreTokens()) {
            String parte = partes.nextToken();
            if (parte.isEmpty()) continue;
            vistas++;
            if (ehNumero(parte)) { temNumero = true; soOculta = false; continue; }
            if (!VOCAB_RESUMO.contains(parte)) return false;
            if (!VOCAB_OCULTO.contains(parte)) soOculta = false;
        }
        if (vistas == 0) return false;   // sobrou so' sinal grafico: nao da para afirmar
        // com numero e' contagem de avisos; sem numero so' passa se a linha inteira for a
        // frase de conteudo escondido ("Conteudo oculto"), que e' como o resumo chega para
        // quem esconde o texto na tela de bloqueio.
        return temNumero || soOculta;    }

    private static boolean ehNumero(String parte) {
        if (parte.length() == 0) return false;
        for (int i = 0; i < parte.length(); i++) if (!Character.isDigit(parte.charAt(i))) return false;
        return true;
    }

    /**
     * A notificacao postada casa com os filtros do gatilho de notificacao.
'''

j = JAVA.read_text(encoding='utf-8')
DOC = '''    /**
     * A notificacao postada casa com os filtros do gatilho de notificacao.
'''
if 'pareceResumo' in j:
    passos.append('MotorFluxo.java (ja)')
else:
    assert j.count(DOC) == 1, 'a ancora do javadoc apareceu %d vezes' % j.count(DOC)
    JAVA.write_text(j.replace(DOC, NVO, 1), encoding='utf-8')
    passos.append('MotorFluxo.java: pareceResumo + vocabulario')

# ---- o kotlin para de escrever a marca crua no campo "grupo"
k = KOT.read_text(encoding='utf-8')
antes = '''        return mapOf(
            "pacote" to pacote, "app" to texto(app, 120),
            "titulo" to texto(ex?.get(Notification.EXTRA_TITLE), 400),
            "texto" to (if (grande.isNotEmpty()) grande else curto),'''
depois = '''        val titulo = texto(ex?.get(Notification.EXTRA_TITLE), 400)
        val corpo = if (grande.isNotEmpty()) grande else curto
        // 16/12, 18:08: a marca do Android sozinha nao diz que e' resumo. No aparelho com
        // agrupamento por conversa todo aviso de chat vem marcado, e a chave ligada comia
        // mensagem normal. A palavra final passou a ser do nucleo, que olha a contagem no
        // texto -- e e' la (MotorFluxo.pareceResumo) que isso pode ser medido na JVM.
        val resumo = MotorFluxo.pareceResumo(runCatching { sbn.isGroup }.getOrDefault(false), titulo, corpo)
        return mapOf(
            "pacote" to pacote, "app" to texto(app, 120),
            "titulo" to titulo,
            "texto" to corpo,'''
if 'MotorFluxo.pareceResumo(' in k:
    passos.append('NotificacoesApp.kt (ja)')
else:
    assert k.count(antes) == 1, 'a ancora do mapOf apareceu %d vezes' % k.count(antes)
    k = k.replace(antes, depois, 1)
    velho = '''            // A linha que junta os avisos do mesmo chat. sbn.isGroup e' API 24 e e' publico:
            // o que o Tasker mostra como "Group Summary" -- aqui vira filtro de gatilho.
            "grupo" to (if (runCatching { sbn.isGroup }.getOrDefault(false)) "true" else "false"),'''
    novo = '''            // A linha que junta os avisos do mesmo chat: a marca do Android (API 24, o
            // "Group Summary" do Tasker) e' so' a primeira metade. Sem ela nada e' resumo;
            // com ela, ainda precisa parecer uma contagem.
            "grupo" to (if (resumo) "true" else "false"),'''
    assert k.count(velho) == 1, 'a linha do grupo mudou de forma'
    KOT.write_text(k.replace(velho, novo, 1), encoding='utf-8')
    passos.append('NotificacoesApp.kt: grupo passa por pareceResumo')

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
