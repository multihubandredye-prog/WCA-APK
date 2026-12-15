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
MOTOR = (JAVA / 'tarefas/MotorFluxo.java').read_text(encoding='utf-8')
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
        self.assertIn('feito.contains("$posicao|")', trecho)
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
        self.assertIn('NotificacoesApp.registrarAviso(app, campos, codigo, substituir = adiado)', SERVICO,
                      'o servico voltou a jogar o diagnostico fora')
        # com tempo de espera o codigo que chega primeiro e' ADIADO: a linha da espera tem de
        # ser reescrita quando o perfil roda, nao virar duas linhas para o mesmo aviso.
        self.assertIn('if (codigo == "ADIADO") adiado = true', SERVICO,
                      'a trilha abriria duas linhas para o mesmo aviso depois da espera')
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
        self.assertIn('substituir: Boolean = false', registrar,
                      'sem reescrever a linha, a espera do perfil duplicaria o aviso na trilha')
        self.assertIn('return@runCatching', registrar, 'achou a linha do aviso e abriu outra mesmo assim')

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
    def test_o_cartao_do_gatilho_nao_mostra_mais_a_trilha(self):
        # 16/12, 16:45, print das cinco linhas repetidas: "essas informacoes nao sao necesarias,
        # nao e' necessario ter isso". A coleta continua no aparelho (os tres testes acima); o
        # que saiu foi o lugar onde ela aparecia.
        for fora in ('function avisosDoOuvinte()', 'function rotuloAviso(codigo)',
                     "tr('AVISOS RECEBIDOS PELO WCA')", 'function ouvinteConectado()', 'app-trilho'):
            self.assertNotIn(fora, EDITOR, 'a trilha voltou para a tela: %s' % fora)

    def test_a_trilha_nao_vira_rascunho(self):
        # Nada de estado de tela dentro do perfil: so' notificacaoApp/Campo/Novos/texto/chave.
        self.assertNotIn('g.notificacaoTrilha', EDITOR)
        self.assertNotIn('trilho.slice(0,5)', EDITOR, 'sobrou pedaco da lista no rascunho')

    def test_a_guia_explica_os_rotulos_que_o_motor_da(self):
        # 16/12, 16:45: a lista saiu da tela, mas a explicacao de cada rotulo tem de continuar
        # nos cinco idiomas -- e' a resposta da pergunta " EXECUTOU e NAO CASOU juntos?".
        base = RAIZ / 'app/src/main/assets/idiomas'
        ajuda = (RAIZ / 'app/src/main/assets/ajuda-wca.html').read_text(encoding='utf-8')
        frase = [l for l in ajuda.split('\n') if 'Os rótulos que o WCA dá a cada evento querem dizer' in l]
        self.assertEqual(len(frase), 1, 'a guia nao traz a frase dos rotulos')
        chave = frase[0].strip().strip('<p>').strip('</p>')
        for rotulo in ('EXECUTOU', 'NADA EXECUTOU', 'NÃO CASOU COM NENHUM PERFIL', 'JÁ RODOU ANTES',
                       'AGUARDANDO O TEMPO', 'WCA INDISPONÍVEL', 'WCA OCUPADO', 'ERRO NO WCA'):
            self.assertIn(rotulo, chave, 'a guia esqueceu o rotulo %s' % rotulo)
        for idioma in ('pt', 'en', 'it', 'fr', 'ru'):
            d = json.loads((base / ('%s.json' % idioma)).read_text(encoding='utf-8'))
            self.assertIn(chave, d, '%s sem a frase dos rotulos' % idioma)

    def test_o_resumo_do_grupo_nao_e_so_a_marca_do_android(self):
        # 16/12, 18:08, no aparelho: "mesmo as notificacoes normais que tao chegando nao tao
        # ativando o perfil ... quando eu desmarcou comecou a exibir o flash". O Xiaomi marca
        # todo aviso de chat como grupo, entao a chave ligada (padrao desde o 1.1.119) calava
        # o perfil inteiro. A palavra final passou a ser do nucleo, onde isso e' medido.
        self.assertIn('MotorFluxo.pareceResumo(runCatching { sbn.isGroup }', APP,
                      'o ouvinte voltou a escrever a marca crua do Android no campo grupo')
        self.assertNotIn('"grupo" to (if (runCatching { sbn.isGroup }', APP, 'sobrou a marca crua no mapa')
        for chamada in ('public static boolean pareceResumo(boolean marcadoGrupo, String titulo, String texto)',
                        'if (!marcadoGrupo) return false;', 'if (vistas == 0) return false;',
                        'if (!VOCAB_RESUMO.contains(parte)) return false;', 'return temNumero || soOculta;'):
            self.assertIn(chamada, MOTOR, 'o nucleo perdeu a decisao do resumo: %s' % chamada[:40])
        # e o filtro do gatilho continua lendo o campo, nao a marca
        self.assertIn('g.notificacaoSemGrupo && "true".equals(campo(campos, "grupo"))', MOTOR)

class FlashMaleavelTest(unittest.TestCase):
    """O Flash do perfil mostra o que a pessoa escreveu (16/12, print da 'Caixa de Diálogo').

    O cartao automatico nao deixava escolher: um aviso do WhatsApp entrava com sete linhas
    (aplicativo, pacote, titulo, texto, subtexto, linhas, categoria, recebido) quando o
    interesse era uma só. Agora a tarefa de Flash tem título e texto próprios, trocados pelas
    variáveis do perfil -- e o automaticos continuam quando se deixa em branco.
    """

    def test_a_acao_carrega_os_campos_livres(self):
        motor = (JAVA / 'tarefas/MotorFluxo.java').read_text(encoding='utf-8')
        self.assertIn('public String flashTitulo = "", flashTexto = "";', motor,
                      'a acao nao onde guardar o texto do cartao')
        java = (JAVA / 'tarefas/VariaveisEvento.java').read_text(encoding='utf-8')
        for campo in ('flashTitulo', 'flashTexto'):
            self.assertIn('String %s = trocar(a.%s, fonte, proprias);' % (campo, campo), java,
                          '%s nao e trocado: {notif_titulo} sairia literal no cartao' % campo)
        leitor = (JAVA / 'tarefas/LeitorFluxos.kt').read_text(encoding='utf-8')
        self.assertIn('o.optString("flashTitulo", "").take(120)', leitor, 'o titulo nao e lido do rascunho')
        self.assertIn('o.optString("flashTexto", "").take(2000)', leitor, 'o texto nao e lido do rascunho')

    def test_a_ocorrencia_passa_o_texto_para_o_cartao(self):
        self.assertIn('montarDoAviso(campos, tempo, cor.ifBlank { corGlobal(c) }, texto.ifBlank { textoGlobal(c) },', corpo(FLASH, 'mostrarDoAviso'))
        self.assertIn('flashTitulo, flashTexto', corpo(FLASH, 'mostrarDoAviso'),
                      'a ocorrencia chama o cartao sem o texto do perfil')
        self.assertIn('preenchida.flashTitulo, preenchida.flashTexto', GERENCIADOR,
                      'o motor jogou fora o texto da tarefa na hora de mostrar')

    def test_o_texto_livre_manda_no_cartao(self):
        for funcao in ('montar', 'montarDoAviso'):
            corpo_fn = corpo(FLASH, funcao)
            self.assertIn('linhas = if (corpo.isEmpty()) linhas else listOf("" to corpo)', corpo_fn,
                          '%s ignorou o texto escrito: o cartao sai com tudo de novo' % funcao)
            self.assertIn('tituloLivre.trim().ifBlank {', corpo_fn,
                          '%s perdeu o titulo automatico para quem nao escreveu nada' % funcao)

    def test_a_hora_do_aviso_e_de_relogio(self):
        # {notif_hora} num texto de tarefa nao pode ser 1700000000000: o print do Tasker mostra
        # a variavel no meio de uma frase. `carimbo` fica intacto -- e ele que deduplica.
        campos = corpo(APP, 'campos')
        self.assertIn('"hora" to hora(sbn.postTime, "HH:mm:ss")', campos, '{notif_hora} ainda e o carimbo bruto')
        self.assertIn('"data_hora" to hora(sbn.postTime, "dd/MM/yyyy HH:mm:ss")', campos, 'faltou a data e hora')
        self.assertIn('"carimbo" to sbn.postTime.toString(),', campos, 'o carimbo do banco nao pode mudar')
        contrato = APP[APP.index('val CAMPOS'):APP.index('val CAMPOS') + 300]
        for campo in ('"hora"', '"data"', '"data_hora"'):
            self.assertIn(campo, contrato, 'o campo %s nao esta no contrato' % campo)

    def test_o_roteiro_da_tela_bate_com_o_codigo(self):
        aviso = EDITOR[EDITOR.index('const VARIAVEIS_DO_AVISO=['):EDITOR.index('const VARIAVEIS_GRUPOS=[')]
        # a janela tem de cobrir o mapa inteiro: com {notif_nao_lidas} (16/12, 18:43) e o
        # comentario que explica de onde ela vem, o notif_hora caiu fora dos 900 de antes
        inicio = APP.index('val VARIAVEIS')
        mapa = APP[inicio:APP.index('\n    )', inicio) + 6]
        for nome in ('notif_app', 'notif_pacote', 'notif_titulo', 'notif_texto', 'notif_sub',
                     'notif_linhas', 'notif_categoria', 'notif_hora', 'notif_data', 'notif_data_hora',
                     'notif_nao_lidas'):
            self.assertIn("['%s'," % nome, aviso, '%s nao esta na janela' % nome)
            self.assertIn('"%s"' % nome, mapa, '%s nao existe no trocacao do Android' % nome)
        # o cartao do Flash da tela tem de ser o mesmo contrato que o leitor le
        for campo in ("tr('Título do cartão (opcional)')", "tr('Texto do cartão (opcional)')"):
            self.assertIn(campo, EDITOR, 'faltou o campo %s no editor' % campo)
        for avulsa in ('tarefas-avulsas.html',):
            gerada = (RAIZ / 'app/src/main/assets' / avulsa).read_text(encoding='utf-8')
            self.assertIn('a.flashTitulo', gerada, '%s nao recebeu o flash maleavel' % avulsa)

    def test_o_flash_de_segundos_em_branco_salva(self):
        # 16/12: a prova de tela pegou um perfil de aviso com uma tarefa de Flash sem conseguir
        # gravar -- a regra de conteudo obrigatorio nao isentava o Flash, e "Preencha todas as
        # tarefas." aparecia para quem deixou os segundos em branco (o cartao diz que em branco
        # usa o padrao das Configuracoes). Sem isto o texto livre do cartao era inutil.
        regra = EDITOR[EDITOR.index("if(!String(a.conteudo||'').trim()"):][:800]
        self.assertIn("a.tipo!=='FLASH'", regra, 'o Flash voltou a ser barrado por conteudo vazio')
        for tipo in ("'LOCALIZACAO'", "'MARCAR_LIDA'"):
            self.assertIn("a.tipo!==%s" % tipo, regra, 'a lista de isencao encolheu: %s' % tipo)


if __name__ == '__main__':
    unittest.main()
