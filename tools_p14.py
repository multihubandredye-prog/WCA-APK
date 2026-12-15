# -*- coding: utf-8 -*-
"""1.1.115 -- provas do flash maleavel e das variaveis por contexto."""
import pathlib

EV = pathlib.Path('android-wca/tools/test_variaveis_evento.py')
MT = pathlib.Path('android-wca/tools/mutacao_layout_variaveis.py')
OC = pathlib.Path('android-wca/tools/test_notificacao_ocorrencia.py')


def um(caminho, antigo, novo, nome):
    bruto = caminho.read_text(encoding='utf-8')
    if novo in bruto:
        print('  ja estava:', nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    caminho.write_text(bruto.replace(antigo, novo, 1), encoding='utf-8')
    print('  ok:', nome)


DOC = '''class CartaoDoFlashTest(unittest.TestCase):
    """O Flash do PERFIL e' maleavel: titulo e texto proprios, com variaveis (16/12).

    Cobranca do aparelho, com o print da 'Caixa de Dialogo' do Tasker (o texto la dentro
    carrega %evtprm1..8): em tarefa de perfil a pessoa quer escolher o que aparece no cartao
    -- exibir so' o titulo de um aviso, por exemplo.

    A regra de 10/12 ("o Flash nao e' caixa de texto, nao ganha o botao VARIÁVEIS") caiu
    junto com a premissa: o cartao passou a ter campo de texto, entao o painel volta a ser
    obrigatorio nele -- sem o painel ninguem descobre {notif_titulo} e o alvo do painel,
    que hoje e' uma caixa de texto de verdade, deixa de cair no campo numerico.
    """

    def setUp(self):
        self.html = EDITOR.read_text(encoding='utf-8')

    def flash(self):
        """O ramo do cartao do Flash: do `if(a.tipo==='FLASH'){` ate o proximo rotulo."""
        i = self.html.index("if(a.tipo==='FLASH'){")
        j = self.html.find('const campoAparencia=', i)
        self.assertGreater(j, i, 'o ramo do Flash mudou de forma')
        return self.html[i:j]

    def test_o_flash_do_perfil_tem_titulo_e_texto_livres(self):
        bloco = self.flash()
        for campo in ("tr('Título do cartão (opcional)')", "tr('Texto do cartão (opcional)')"):
            self.assertIn(campo, bloco, 'o Flash do perfil perdeu o campo livre %s' % campo)
        self.assertIn("a.flashTitulo", bloco, 'o titulo do cartao nao sai da tarefa')
        self.assertIn("a.flashTexto", bloco, 'o texto do cartao nao sai da tarefa')
        # o texto livre e' um campo de texto: os limites do Android (120 / 2000)
        self.assertIn(".slice(0,120)", bloco, 'o titulo do cartao pode ser maior que o salvo')
        self.assertIn(".slice(0,2000)", bloco, 'o texto do cartao pode ser maior que o salvo')
        self.assertIn("tr('Segundos na tela')", bloco, 'o campo de segundos sumiu do Flash')
        self.assertIn(",'number')", bloco, 'o campo de segundos precisa ser numerico (teclado certo e fora do alvo do painel)')
        self.assertIn("placeholder=tr('Padrão das Configurações')", bloco,
                      'vazio tem de dizer que usa o padrao, senao parece que o valor de antes sumiu')

    def test_o_flash_ganha_o_painel_de_variaveis(self):
        bloco = self.flash()
        self.assertIn('caixaVariaveis(box)', bloco,
                      'o cartao do Flash voltou a negar o painel: sem ele ninguem descobre {notif_titulo}')
        self.assertNotIn("semVariaveis='1'", bloco, 'o Flash ainda se declara sem variaveis')
        # o exemplo do placeholder tem de ser uma variavel que existe na janela
        self.assertIn("placeholder=tr('Ex.: {notif_titulo}')", bloco,
                      'o campo livre do cartao nao mostra a variavel que ele aceita')

    def test_o_texto_livre_e_trocado_junto_com_o_resto(self):
        java = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/VariaveisEvento.java").read_text(encoding='utf-8')
        for campo in ('flashTitulo', 'flashTexto'):
            self.assertIn('String %s = trocar(a.%s, fonte, proprias);' % (campo, campo), java,
                          '%s nao passa pelo trocacao: a variavel sairia literal no cartao' % campo)
            self.assertIn('!java.util.Objects.equals(%s, a.%s)' % (campo, campo), java,
                          '%s nao conta na "mexeu": a tarefa sairia do cache sem trocar nada' % campo)
            self.assertIn('saida.%s = %s;' % (campo, campo), java,
                          '%s nao e copiado na acao: o Android veria texto vazio' % campo)
        motor = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java").read_text(encoding='utf-8')
        self.assertIn('public String flashTitulo = "", flashTexto = "";', motor,
                      'o campo nao existe na acao (35 chamadas ao construtor: e atribuido depois)')

    def test_o_leitor_de_fluxos_le_os_campos_do_flash(self):
        leitor = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/LeitorFluxos.kt").read_text(encoding='utf-8')
        self.assertIn('fun aplicarFlash(', leitor, 'a leitura do flash sumiu')
        self.assertIn('o.optString("flashTitulo", "").take(120)', leitor,
                      'o titulo lido nao bate com o limite da tela')
        self.assertIn('o.optString("flashTexto", "").take(2000)', leitor,
                      'o texto lido nao bate com o limite da tela')
        corpo = leitor[leitor.index('fun lerCom('):leitor.index('fun lerCom(') + 9000]
        self.assertIn('aplicarFlash(acoes[acoes.size - 1], copia)', corpo,
                      'a acao lida do perfil nao recebe o texto livre: o cartao sairia automatico')

    def test_o_perfil_leva_os_campos_para_o_cartao(self):
        gerente = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/GerenciadorFluxos.kt").read_text(encoding='utf-8')
        self.assertIn('preenchida.flashTitulo, preenchida.flashTexto', gerente,
                      'a ocorrencia mostra o cartao sem o texto do perfil')
        self.assertIn('enviada.flashTitulo,enviada.flashTexto', gerente,
                      'o caminho de mensagem mostra o cartao sem o texto do perfil')

    def test_o_cartao_mostra_o_que_a_pessoa_escreveu(self):
        flash = (RAIZ / "app/src/main/java/com/wca/independente/flash/FlashEventos.kt").read_text(encoding='utf-8')
        for chamada in ('fun montar(', 'fun montarDoAviso(', 'fun mostrarDoAviso('):
            i = flash.index(chamada)
            assinatura = flash[i:flash.index(')', i) + 1]
            self.assertIn('tituloLivre', assinatura + flash[i:i + 900],
                          '%s nao recebe o texto livre' % chamada)
        self.assertEqual(flash.count('linhas = if (corpo.isEmpty()) linhas else listOf("" to corpo)'), 2,
                         'o texto livre nao substitui a lista de campos nos dois caminhos (evento e aviso)')
        self.assertIn('tituloLivre.trim().ifBlank {', flash,
                      'sem titulo escrito o cartao perderia o titulo automatico')
        # linha sem rotulo nao pode virar ": meu texto" em lugar nenhum
        self.assertNotIn('cartao.linhas.joinToString("\\n") { "${it.first}: ${it.second}" }', flash,
                         'o texto copiado ainda prefixa o rotulo vazio')
        for arquivo in ('flash/JanelaFlash.kt', 'MainActivity.kt'):
            desenho = (RAIZ / 'app/src/main/java/com/wca/independente' / arquivo).read_text(encoding='utf-8')
            self.assertIn('if (rotulo.isEmpty()) valor else', desenho,
                          '%s desenha ": texto" quando o rotulo esta em branco' % arquivo)

    def test_a_hora_do_aviso_e_legivel(self):
        app = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/NotificacoesApp.kt").read_text(encoding='utf-8')
        self.assertIn('"notif_hora" to "hora"', app,
                      '{notif_hora} ainda aponta para o carimbo em milissegundos')
        for campo in ('"hora"', '"data"', '"data_hora"'):
            self.assertIn(campo, app.split('val CAMPOS')[1].split('\\n')[0] + app,
                          'falta o campo %s no contrato dos campos' % campo)
        self.assertIn('java.text.SimpleDateFormat(molde', app, 'o carimbo nao e convertido em texto')
        for molde in ('"HH:mm:ss"', '"dd/MM/yyyy"', '"dd/MM/yyyy HH:mm:ss"'):
            self.assertIn(molde, app, 'falta o formato %s' % molde)
        for nome in ('"notif_data"', '"notif_data_hora"', '"notif_pacote"', '"notif_linhas"'):
            self.assertIn(nome, app, '%s nao foi exposto ao trocacao' % nome)

    def test_as_variaveis_do_aviso_aparecem_na_janela(self):
        self.assertIn('const VARIAVEIS_DO_AVISO=[', self.html, 'a tabela de variaveis do aviso sumiu')
        for nome in ('notif_app', 'notif_pacote', 'notif_titulo', 'notif_texto', 'notif_sub',
                     'notif_linhas', 'notif_categoria', 'notif_hora', 'notif_data', 'notif_data_hora'):
            self.assertIn("['%s'," % nome, self.html, '%s nao esta na janela de variaveis' % nome)
        self.assertIn("['aviso',tr('O aviso que chegou')]", self.html, 'o grupo do aviso nao esta na ordem dos grupos')
        # a lista completa sai no cartao do gatilho: a frase antiga citava 4 das 8
        self.assertIn('{notif_pacote}', self.html, 'a nota do gatilho ainda lista variaveis pela metade')

    def test_o_grupo_do_aviso_so_aparece_no_perfil_de_aviso(self):
        self.assertIn("function gatilhosDoPerfil(f){", self.html, 'sumiu a leitura dos gatilhos do perfil')
        self.assertIn("g.tipo==='NOTIFICACAO'", self.html, 'o gatilho de aviso nao e reconhecido')
        corpo = self.html[self.html.index('const comAviso='):self.html.index('const comAviso=') + 700]
        self.assertIn("par[0]==='aviso'?comAviso:!soAviso", corpo,
                      'a janela voltou a montar grupo sem olhar o perfil')
        self.assertIn("if(!naAvulsa&&!soAviso){", self.html,
                      'num perfil so de aviso as variaveis do WhatsApp continuam na frente do painel')
        self.assertIn("if(comAviso)VARIAVEIS_DO_AVISO.forEach", self.html,
                      'as variaveis do aviso voltaram a ser montadas sem contexto')
        # os grupos que nao foram montados nao podem estourar no filtro da busca
        self.assertIn("const s=secoes[par[0]];if(!s)return;", self.html,
                      'o filtro da busca assume grupo que a janela nao montou')

'''

# a classe inteira (do docstring ate o ultimo teste antigo do cartao) e' reescrita
inicio = EV.read_text(encoding='utf-8').index('class CartaoDoFlashTest')
fim = EV.read_text(encoding='utf-8').index('class VoltarJanelaTest')
atual = EV.read_text(encoding='utf-8')[inicio:fim]
if 'test_o_grupo_do_aviso_so_aparece_no_perfil_de_aviso' in atual:
    print('  ja estava: classe do flash')
else:
    # os tres testes seguintes do bloco antigo continuam valendo: alvo do painel,
    # caixaVariaveis sem alvo e nenhum botao no cartao marcado.
    guarda = atual[atual.index('    def test_o_alvo_do_painel_so_e_campo_de_texto(self):'):]
    EV.write_text(EV.read_text(encoding='utf-8')[:inicio] + DOC + guarda + EV.read_text(encoding='utf-8')[fim:],
                  encoding='utf-8')
    print('  ok: classe do flash reescrita')

# ------------------------------------------------------------------ mutacao
um(MT,
   """    # 10/12, 16:35: o botao de variaveis invadiu o cartao do Flash e o alvo do painel
    # era por exclusao (pegava campo numerico e radio de cor).
    ("flash voltou a ganhar o botao de variaveis", lambda t: cortar(t, "box.dataset.semVariaveis='1';"),
     "tools/test_variaveis_evento.py"),""",
   """    # 10/12, 16:35: o alvo do painel era por exclusao (pegava campo numerico e radio de cor).
    # 16/12: o Flash do perfil ganhou campo de texto livre (a 'Caixa de Diálogo' do Tasker),
    # entao a ancora que protege o cartao passou a ser o vinculo dos campos novos -- tirar o
    # vinculo desliga o campo do rascunho salvo, que e' exatamente o erro de 10/12 de novo.
    ("o campo livre do flash saiu do vinculo do rascunho", lambda t: cortar(t, "vincular(a,'flashTitulo',campoTitulo);"),
     "tools/test_variaveis_evento.py"),""",
   'mutacao')

# ------------------------------------------------------------------ teste da ocorrencia
um(OC,
   """    def test_campos_tem_a_mesma_caras_do_contrato(self):""",
   """    def test_campos_de_tempo_sao_legiveis(self):
        self.String = type('String', (object,), {'valueOf': staticmethod(lambda o: str(o))})
        self.mod = jvm.getstatic('com/wca/independente/tarefas/NotificacoesApp', 'INSTANCE',
                                 'Lcom/wca/independente/tarefas/NotificacoesApp;')
        \"\"\"{notif_hora} num texto de tarefa nao pode ser 13 digitos de epoch.

        O print do Tasker mostra %evtprm1 no meio de uma frase: variavel de tempo tem de ser
        hora de relogio. `carimbo` continua intacto -- e ele que deduplica e ordena a trilha.
        \"\"\"
        def sbn(extras, package_name, post_time, tag=None):
            return SimpleNamespace(extras=extras,
                                   packageName=SimpleNamespace(packageName=package_name),
                                   postTime=post_time, tag=tag)
        campos = self.mod.campos(sbn(extras={
            'android.title': self.String('Chamada'),
            'android.text': self.String('Fale agora com o cliente.')}, package_name='com.whatsapp',
            post_time=1700000000000, tag='ia'))
        for chave, digitos in (('hora', 8), ('data', 10), ('data_hora', 19)):
            with self.subTest(chave=chave):
                self.assertEqual(len(campos[chave]), digitos, campos[chave])
                self.assertNotIn(campos[chave], '1700000000000')
        self.assertEqual(campos['carimbo'], '1700000000000', 'o carimbo bruto e o que a trilha usa')
        self.assertEqual(campos['pacote'], 'com.whatsapp')

    def test_campos_tem_a_mesma_caras_do_contrato(self):""",
   'oc: hora')

um(OC,
   """        self.assertEqual(codigos, ['NADA_FEITO'], codigos)""",
   """        self.assertEqual(codigos, ['NADA_FEITO'], codigos)
        # a acao que chegou ao cartao tem de carregar o texto livre do perfil
        self.assertIn('preenchida.flashTitulo, preenchida.flashTexto', self.fonte,
                      'a ocorrencia mostra o cartao automatico mesmo com texto escrito no perfil')""",
   'oc: flash')

print('provas aplicadas')
