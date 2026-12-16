# -*- coding: utf-8 -*-
"""1.1.125 -- com a licenca vencida nada mexe no WhatsApp: nem o que entra (16/12, 00:31).

Print do RECEBIMENTOS com a licenca expirada (o primeiro cardo e' a mensagem "Teste" que ele mesmo
mandou para o numero dele): "aparentemente tem algo errado porque eu continuo conseguindo criar
perfis. Continuo recebendo as informacoes do Receiver, no caso o recebimento -- como se eu enviar
uma mensagem escrito teste, recebeu normalmente -- mesmo com a licenca expirada; basicamente ali nas
telas ta tudo ativo".

A 1.1.124 moveu o bloqueio do processo para o uso, mas o uso comeca antes do envio: cada evento que
entra pelo webhook hoje vira historico, virou aviso na barra, acendeu o Flash e abriu caminho para
os perfis. E o perfil agendado nao passa por nenhuma das portas olhadas.

As portas agora sao quatro, e a regra e' uma frase so': sem licensa valida nada mexe no WhatsApp.

  ServidorReceiver.receber        -> o evento nao e' gravado, nao redireciona, nao acende Flash
  GerenciadorFluxos.receber       -> diagnostico LICENCA_VENCIDA (nao enqueue)
  GerenciadorFluxos.receberNotificacao -> diagnostico LICENCA_VENCIDA
  GerenciadorFluxos.executarOcorrencia -> porta unica de TODA execucao (agenda, notificacao, retomada)

O que continua liberado e' o que a pessoa precisa para voltar: iniciar a API, cadastrar o numero,
ver as conexoes, o QR, as telas e o pedido de renovacao.
"""
import pathlib

RAIZ = pathlib.Path('android-wca/app/src/main/java/com/wca/independente')
RCV = RAIZ / 'receiver/ServidorReceiver.kt'
GF = RAIZ / 'tarefas/GerenciadorFluxos.kt'
passos = []

# ---------------------------------------------------------------- 1. porta de entrada: o webhook
r = RCV.read_text(encoding='utf-8')
ASSINATURA = '                require(MessageDigest.isEqual(expected, received))\n'
PORTA = ASSINATURA + '''                // 16/12, 00:31, print do RECEBIMENTOS com a licenca vencida: "continuo recebendo as
                // informacoes do Receiver ... basicamente ali nas telas ta tudo ativo". A licenca foi
                // para o uso na 1.1.124, e o uso comeca aqui: sem licensa valida o evento do WhatsApp
                // nao entra no historico, nao vira aviso na barra, nao acende o Flash e nao chega aos
                // perfis. Responde 200 (a API nao deve reenviar) e o motivo fica na contagem de
                // recusas, que a propria tela de recebimentos mostra.
                if (com.wca.independente.ControleLicenca.motivo(context) != null) {
                    resposta("200 OK"); recusou("licença vencida"); return
                }
'''
if 'recusou("licença vencida")' in r:
    passos.append('ServidorReceiver (ja)')
else:
    assert r.count(ASSINATURA) == 1, 'a checagem de assinatura mudou de lugar'
    RCV.write_text(r.replace(ASSINATURA, PORTA, 1), encoding='utf-8')
    passos.append('ServidorReceiver: evento nao entra sem licenca valida (200 + recusa contada)')

# ---------------------------------------------------------------- 2. o motor
g = GF.read_text(encoding='utf-8')
DISPONIVEL = '''    private const val EXECUCAO_LIBERADA = true
    fun disponivel(): Boolean = EXECUCAO_LIBERADA
'''
NOVO = DISPONIVEL + '''    /**
     * Sem licensa valida o motor nao age (16/12, 00:31).
     *
     * A regra nao e' "travar o aplicativo" -- a pessoa continua podendo iniciar a API, cadastrar o
     * numero, ver as conexoes e pedir a renovacao, que e' justamente o que a 1.1.124 devolveu. E'
     * "nada mexe no WhatsApp": nem o que sai (o gate por rota do ApiLocal), nem o que entra (o
     * ServidorReceiver recusa antes de gravar), nem o que dispara (as tres portas abaixo).
     */
    private fun licencaTrava(c: Context): Boolean = try {
        com.wca.independente.ControleLicenca.motivo(c) != null
    } catch (_: Exception) { false }
'''
if 'private fun licencaTrava' in g:
    passos.append('GerenciadorFluxos.licencaTrava (ja)')
else:
    assert g.count(DISPONIVEL) == 1, 'o cabecalho do motor mudou'
    g = g.replace(DISPONIVEL, NOVO, 1)
    passos.append('GerenciadorFluxos: helper licencaTrava()')

PORTAS = [
    # (ancora, substituto, rotulo)
    ('        if (!EXECUCAO_LIBERADA) { informar("INDISPONIVEL");return }\n',
     '        if (!EXECUCAO_LIBERADA) { informar("INDISPONIVEL");return }\n'
     '        if (licencaTrava(context)) { informar("LICENCA_VENCIDA");return }\n',
     'GerenciadorFluxos.receber'),
    ('        if (!EXECUCAO_LIBERADA) { runCatching { diagnostico("INDISPONIVEL") }; return }\n',
     '        if (!EXECUCAO_LIBERADA) { runCatching { diagnostico("INDISPONIVEL") }; return }\n'
     '        // 16/12, 00:31: gatilho de notificacao tambem mexe no WhatsApp -- nao roda sem licenca.\n'
     '        if (licencaTrava(c)) { runCatching { diagnostico("LICENCA_VENCIDA") }; return }\n',
     'GerenciadorFluxos.receberNotificacao'),
    ('        val id=cfg.fluxo.id; val rev=cfg.revisao\n',
     '        val id=cfg.fluxo.id; val rev=cfg.revisao\n'
     '        // Toda execucao passa por aqui -- agenda, notificacao e retomada. O perfil de horario\n'
     '        // nunca viu o ServidorReceiver, entao era a porta que faltava para "tudo ativo" com a\n'
     '        // licenca vencida (16/12, 00:31). A ocorrencia continua reservada no banco: o que nao\n'
     '        // roda e a acao, nao a historia do perfil.\n'
     '        if (licencaTrava(c)) { runCatching { avisar("LICENCA_VENCIDA") }; return }\n',
     'GerenciadorFluxos.executarOcorrencia'),
]
for ancora, substituto, rotulo in PORTAS:
    n = g.count(ancora)
    if n == 0 and substituto.split('\n')[1] in g:
        passos.append('%s (ja)' % rotulo)
        continue
    assert n == 1, '%s: ancora encontrada %d vezes' % (rotulo, n)
    g = g.replace(ancora, substituto, 1)
    passos.append('%s: porta do motor fechada sem licenca' % rotulo)
GF.write_text(g, encoding='utf-8')

print('%d passos:' % len(passos))
for x in passos:
    print('  -', x)
