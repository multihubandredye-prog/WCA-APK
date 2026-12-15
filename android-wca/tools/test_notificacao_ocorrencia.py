# -*- coding: utf-8 -*-
"""O perfil de notificacao que so' tem Flash de teste tem de executar (16/12).

Relato no aparelho, sobre a 1.1.113: gatilho "Notificacao de aplicativo" no
WhatsApp Business, uma unica tarefa "Flash de teste", acesso liberado, e nada
acontecia. A agenda de ocorrencias foi escrita para envios: ela filtra as acoes
por OrdemAgenda.agendavel -- que devolve false para FLASH -- e depois exige
destinatarios. O perfil abortava em "Nenhuma tarefa de envio no perfil.", a
excecao morria no runCatching do receberNotificacao e o diagnostico ia para o
callback vazio do servico. Silencio completo.

Como nao ha compilador Kotlin aqui, estas asserções seguram o contrato do
conserto: a tarefa de tela entra, o cartao e' montado dos campos do aviso, a
execucao devolve um resumo e o ouvinte conta o que chegou.
"""
import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
JAVA = RAIZ / 'app/src/main/java/com/wca/independente'
GERENCIADOR = (JAVA / 'tarefas/GerenciadorFluxos.kt').read_text(encoding='utf-8')
APP = (JAVA / 'tarefas/NotificacoesApp.kt').read_text(encoding='utf-8')
SERVICO = (JAVA / 'tarefas/ServicoNotificacoes.kt').read_text(encoding='utf-8')
PONTE = (JAVA / 'tarefas/TelaTarefas.kt').read_text(encoding='utf-8')
ATIVIDADE = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
FLASH = (JAVA / 'flash/FlashEventos.kt').read_text(encoding='utf-8')
EDITOR = (RAIZ / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')


def corpo(texto, nome):
    m = re.search(r'\b(?:fun|override fun)\s+' + re.escape(nome) + r'\s*\(', texto)
    assert m, 'fun %s nao existe' % nome
    # A assinatura de executarOcorrencia ocupa tres linhas e ainda traz um default com
    # chaves dentro (avisar:(String)->Unit={}), entao o corpo comeca depois do parenteses
    # fechado -- nao no primeiro { que aparece.
    i, abre_p = m.end() - 1, m.end() - 1
    nivel = 0
    while i < len(texto):
        if texto[i] == '(':
            nivel += 1
        elif texto[i] == ')':
            nivel -= 1
            if nivel == 0:
                break
        i += 1
    assert i > abre_p, 'fun %s sem parenteses fechados' % nome
    abre = texto.index('{', i)
    nivel, i = 0, abre
    while i < len(texto):
        if texto[i] == '{':
            nivel += 1
        elif texto[i] == '}':
            nivel -= 1
            if nivel == 0:
                return texto[m.start():i + 1]
        i += 1
    raise AssertionError('fun %s sem fim' % nome)


class AgendaTest(unittest.TestCase):
    def test_flash_nao_e_agendavel_mesmo(self):
        # Se alguem mudar o OrdemAgenda, o ramo de tela continua preciso: o teste abaixo
        # depende de o flash nao entrar na fila de destinos.
        agenda = (JAVA / 'tarefas/OrdemAgenda.java').read_text(encoding='utf-8')
        self.assertIn('default:\n                return false;', agenda[agenda.index('agendavel'):])

    def test_a_ocorrencia_aceita_os_campos_do_aviso(self):
        self.assertIn('notificacao:Map<String,String>', corpo(GERENCIADOR, 'executarOcorrencia'))

    def test_a_tarefa_de_tela_entra_na_ocorrencia(self):
        trecho = corpo(GERENCIADOR, 'executarOcorrencia')
        self.assertIn('MotorFluxo.TipoAcao.FLASH', trecho, 'a coleta das tarefas de tela sumiu')
        self.assertIn('check(acoes.isNotEmpty() || tela.isNotEmpty())', trecho,
                      'a ocorrencia voltou a exigir tarefa de envio')
        self.assertIn('FlashEventos.mostrarDoAviso', trecho, 'o flash do perfil nao e mais exibido')

    def test_destinatario_so_e_exigido_quando_ha_envio(self):
        trecho = corpo(GERENCIADOR, 'executarOcorrencia')
        self.assertIn('check(OrdemAgenda.destinos', trecho, 'a guarda de destinatario sumiu')
        self.assertIn('if (acoes.isNotEmpty()) check(OrdemAgenda.destinos', trecho,
                      'Destinatário ausente voltou a derrubar o perfil que só tem flash')

    def test_a_tarefa_de_tela_nao_se_repete_na_retomada(self):
        trecho = corpo(GERENCIADOR, 'executarOcorrencia')
        self.assertIn('feito.contains(posicao+"|")', trecho)
        self.assertIn('dbh.marcarDestinoFeito(id, rev, quando, posicao, "", "")', trecho,
                      'sem marcar como feito, a retomada mostra o mesmo cartao de novo')


class CartaoTest(unittest.TestCase):
    def test_o_cartao_veio_dos_campos_do_aviso(self):
        montar = corpo(FLASH, 'montarDoAviso')
        for campo in ('Aplicativo', 'Pacote', 'Título', 'Texto', 'Subtexto', 'Linhas', 'Categoria', 'Recebido'):
            self.assertIn('"%s"' % campo, montar, 'o cartao do aviso nao mostra %s' % campo)
        self.assertIn('tipo = "NOTIFICACAO"', montar)
        self.assertIn('"aviso:" + (campos["pacote"] ?: "") + ":" + (campos["carimbo"] ?: "")', montar,
                      'sem chave estavel o mesmo aviso aparece duas vezes na fila')

    def test_o_cartao_nao_e_do_whatsapp(self):
        # O evento do aparelho nao tem conta, conversa nem remetente: o cartao nao pode
        # fingir que tem (o montar() do evento de mensagem tem essas tres linhas).
        mostrar = corpo(FLASH, 'mostrarDoAviso')
        self.assertIn('enfileirar(c, montarDoAviso(', mostrar)
        self.assertIn('SEGUNDOS_PADRAO', mostrar)


class OuvinteTest(unittest.TestCase):
    def test_o_servico_reporta_o_que_recebe(self):
        self.assertIn('NotificacoesApp.registrarAviso(app, campos, codigo)', SERVICO,
                      'o servico voltou a jogar o diagnostico fora')
        self.assertIn('override fun onListenerConnected()', SERVICO)
        self.assertIn('override fun onListenerDisconnected()', SERVICO)

    def test_a_desconexao_pedido_rebind(self):
        disconnect = corpo(SERVICO, 'onListenerDisconnected')
        self.assertIn('NotificacoesApp.reconectar', disconnect,
                      'sem rebind o ouvinte fica morto ate' + ' desligar e ligar o acesso no Ajustes')

    def test_rebind_pelo_androidx_nao(self):
        reconectar = corpo(APP, 'reconectar')
        self.assertIn('NotificationListenerService.requestRebind', reconectar)
        self.assertIn('ServicoNotificacoes::class.java', reconectar)
        self.assertIn('if (!acessoLiberado(c)) return@runCatching false', reconectar)
        self.assertNotIn('import androidx', APP)

    def test_a_trilha_fica_no_aparelho_e_curta(self):
        registrar = corpo(APP, 'registrarAviso')
        self.assertIn('wca_avisos_recentes', APP)   # a trilha mora no aparelho, nao na WebView
        self.assertIn('TRILHA - 1', registrar, 'a trilha cresceu sem teto')
        for chave in ('pacote', 'app', 'titulo', 'quando', 'resultado'):
            self.assertIn('"%s"' % chave, registrar)

    def test_a_ponte_expoe_a_trilha(self):
        self.assertIn('fun avisosRecentes(): String', PONTE)
        self.assertIn('fun ouvinteNotificacoesConectado(): Boolean', PONTE)

    def test_a_tela_inicial_reconecta_antes_do_return(self):
        permissoes = corpo(ATIVIDADE, 'atualizarPermissoes')
        self.assertGreater(permissoes.index('reconectar(this)'), permissoes.index('ouvinteFaltando'),
                           'o rebind precisa vir antes do "nada faltando, volta"')
        self.assertLess(permissoes.index('reconectar(this)'),
                        permissoes.index('if (!missingInternet'),
                        'o rebind depois do return nunca roda quando esta tudo certo')


class CartaoDoGatilhoTest(unittest.TestCase):
    def test_o_cartao_do_gatilho_mostra_a_trilha(self):
        self.assertIn('function avisosDoOuvinte()', EDITOR)
        self.assertIn('function rotuloAviso(codigo)', EDITOR)
        self.assertIn("tr('AVISOS RECEBIDOS PELO WCA')", EDITOR)
        self.assertIn('ouvinteConectado()', EDITOR)

    def test_a_trilha_nao_vira_rascunho(self):
        # Nada de estado de tela dentro do perfil: so' notificacaoApp/Campo/Novos/texto.
        self.assertNotIn('g.notificacaoTrilha', EDITOR)
        for chave in ('avisosDoOuvinte()', 'trilho.slice(0,5)'):
            self.assertIn(chave, EDITOR)

    def test_rotulos_da_trilha_estao_em_todos_os_catalogos(self):
        base = RAIZ / 'app/src/main/assets/idiomas'
        trecho = EDITOR[EDITOR.index('16/12, cobrado no aparelho'):EDITOR.index('}else if(g.tipo===\'CARROSSEL\')')]
        rotulos = re.findall(r"tr\('([^']+)'\)", trecho)
        bloco = re.search(r"const ROTULOS_AVISO=\[.*?\];", EDITOR, re.S).group(0)
        rotulos += [par[1] for par in re.findall(r"\['([A-Z_]+)','([^']+)'\]", bloco)]
        self.assertTrue(rotulos, 'a trilha nao tem rotulos para conferir')
        for idioma in ('pt', 'en', 'it', 'fr', 'ru'):
            d = json.loads((base / ('%s.json' % idioma)).read_text(encoding='utf-8'))
            faltando = [r for r in set(rotulos) if r not in d]
            self.assertFalse(faltando, '%s sem: %s' % (idioma, ', '.join(faltando[:4])))


if __name__ == '__main__':
    unittest.main()
