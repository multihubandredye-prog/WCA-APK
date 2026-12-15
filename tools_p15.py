# -*- coding: utf-8 -*-
"""1.1.115 -- provas: caminhos certos, classe nova e o bloco 9 no DOM."""
import pathlib

EV = pathlib.Path('android-wca/tools/test_variaveis_evento.py')
OC = pathlib.Path('android-wca/tools/test_notificacao_ocorrencia.py')
DOM = pathlib.Path('android-wca/tools/test_notificacao_dom.cjs')

# ---------------------------------------------------------------- a) caminhos dos arquivos
trocas = [
    ('(RAIZ / "app/src/main/java/com/wca/independente/tarefas/VariaveisEvento.java")', '(BASE / "VariaveisEvento.java")'),
    ('(RAIZ / "app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java")', '(BASE / "MotorFluxo.java")'),
    ('(RAIZ / "app/src/main/java/com/wca/independente/tarefas/LeitorFluxos.kt")', '(BASE / "LeitorFluxos.kt")'),
    ('(RAIZ / "app/src/main/java/com/wca/independente/tarefas/GerenciadorFluxos.kt")', '(BASE / "GerenciadorFluxos.kt")'),
    ('(RAIZ / "app/src/main/java/com/wca/independente/tarefas/NotificacoesApp.kt")', '(BASE / "NotificacoesApp.kt")'),
    ('(RAIZ / "app/src/main/java/com/wca/independente/flash/FlashEventos.kt")',
     '(BASE.parent / "flash/FlashEventos.kt")'),
    ("""        for arquivo in ('flash/JanelaFlash.kt', 'MainActivity.kt'):
            desenho = (RAIZ / 'app/src/main/java/com/wca/independente' / arquivo).read_text(encoding='utf-8')""",
     """        for arquivo in ('flash/JanelaFlash.kt', 'MainActivity.kt'):
            desenho = (BASE.parent / arquivo).read_text(encoding='utf-8')"""),
    ("""        for chamada in ('fun montar(', 'fun montarDoAviso(', 'fun mostrarDoAviso('):
            i = flash.index(chamada)
            assinatura = flash[i:flash.index(')', i) + 1]
            self.assertIn('tituloLivre', assinatura + flash[i:i + 900],
                          '%s nao recebe o texto livre' % chamada)""",
     """        for chamada, marca in (('fun montar(', 'tituloLivre'), ('fun montarDoAviso(', 'tituloLivre'),
                               ('fun mostrarDoAviso(', 'flashTitulo')):
            i = flash.index(chamada)
            self.assertIn(marca, flash[i:i + 1400], '%s nao recebe o texto livre' % chamada)"""),
]
bruto = EV.read_text(encoding='utf-8')
for antigo, novo in trocas:
    assert antigo in bruto, 'NO-FOUND (EV) %s' % antigo[:60]
    bruto = bruto.replace(antigo, novo)
EV.write_text(bruto, encoding='utf-8')
print('  ok: caminhos das provas')

# ---------------------------------------------------------------- b) classe nova na ocorrencia
NOVO = '''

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
        mapa = APP[APP.index('val VARIAVEIS'):APP.index('val VARIAVEIS') + 900]
        for nome in ('notif_app', 'notif_pacote', 'notif_titulo', 'notif_texto', 'notif_sub',
                     'notif_linhas', 'notif_categoria', 'notif_hora', 'notif_data', 'notif_data_hora'):
            self.assertIn("['%s'," % nome, aviso, '%s nao esta na janela' % nome)
            self.assertIn('"%s"' % nome, mapa, '%s nao existe no trocacao do Android' % nome)
        # o cartao do Flash da tela tem de ser o mesmo contrato que o leitor le
        for campo in ("tr('Título do cartão (opcional)')", "tr('Texto do cartão (opcional)')"):
            self.assertIn(campo, EDITOR, 'faltou o campo %s no editor' % campo)
        for avulsa in ('tarefas-avulsas.html',):
            gerada = (RAIZ / 'app/src/main/assets' / avulsa).read_text(encoding='utf-8')
            self.assertIn('a.flashTitulo', gerada, '%s nao recebeu o flash maleavel' % avulsa)
'''
oc = OC.read_text(encoding='utf-8')
if 'class FlashMaleavelTest' not in oc:
    OC.write_text(oc.rstrip('\n') + '\n' + NOVO, encoding='utf-8')
    print('  ok: classe nova na ocorrencia')

# ---------------------------------------------------------------- c) bloco 9 no DOM
BLOCO = '''// 9 -- 16/12, com o print da "Caixa de Diálogo" do Tasker (%evtprm1..8 no texto): o Flash do
// perfil precisa ser maleavel, e as variaveis do aviso so fazem sentido onde ha aviso.
{
    const {w, enviados} = abrir(ED, false, true);
    botao(w, 'EDITAR').click();
    w.eval(`atual.tipoGatilho='NOTIFICACAO';
atual.gatilhos=[{tipo:'NOTIFICACAO',comparacao:'IGUAL',texto:'',notificacaoApp:'com.whatsapp',notificacaoCampo:'TITULO'}];
atual.etapas[0].acoes=[{tipo:'FLASH',conteudo:'',alvos:[]}];render();`);
    let corpo = tela(w);
    assert.ok(corpo.includes('Título do cartão') && corpo.includes('Texto do cartão'),
              'o Flash do perfil nao deu os campos livres: ' + corpo.slice(0, 240));
    assert.ok(corpo.includes('Ex.: {notif_titulo}'), 'o campo livre nao mostra a variavel que aceita');
    assert.ok(corpo.includes('VARIÁVEIS { }'), 'o cartao do Flash voltou a negar o painel de variaveis');
    assert.ok(corpo.includes('Deixe em branco para mostrar todos os dados do evento'),
              'ninguem sabe que deixar em branco e o cartao de sempre');
    // escrever e salvar tem de levar os dois campos para o rascunho
    const campoTitulo = legenda(w, 'Título do cartão');
    assert.ok(campoTitulo, 'o campo do titulo nao e uma caixa de texto');
    campoTitulo.value = 'Aviso de {notif_app}';
    campoTitulo.dispatchEvent(new w.Event('input', {bubbles: true}));
    const campoTexto = [...w.document.querySelectorAll('textarea')]
        .find(x => (x.placeholder || '').includes('notif_titulo'));
    assert.ok(campoTexto, 'o texto livre do cartao nao e uma textarea');
    campoTexto.value = '{notif_titulo}';
    campoTexto.dispatchEvent(new w.Event('input', {bubbles: true}));
    w.eval('salvar()');
    const tarefa = enviados[enviados.length - 1].fluxos[0].etapas[0].acoes[0];
    assert.equal(tarefa.tipo, 'FLASH');
    assert.equal(tarefa.flashTitulo, 'Aviso de {notif_app}', 'o titulo do cartao nao foi gravado');
    assert.equal(tarefa.flashTexto, '{notif_titulo}', 'o texto do cartao nao foi gravado');
    // o grupo do aviso entra no perfil de notificacao...
    w.eval(`abrirJanelaVariaveis(()=>document.querySelector('textarea'))`);
    let janela = (w.document.querySelector('.var-dialog').textContent || '').replace(/\\s+/g, ' ');
    assert.ok(janela.includes('O aviso que chegou'), 'perfil de aviso nao ganhou o grupo do aviso');
    for (const nome of ['notif_pacote', 'notif_linhas', 'notif_hora', 'notif_data_hora']) {
        assert.ok(janela.includes(nome), `${nome} continua fora da janela`);
    }
    assert.ok(!janela.includes('{name}'), 'num perfil so de aviso as variaveis do WhatsApp ficaram na frente');
    w.eval(`document.querySelector('.var-fechar').click()`);
    // ...e nao entra num perfil de mensagem
    w.eval(`atual.tipoGatilho='PALAVRA';
atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}];render();
abrirJanelaVariaveis(()=>document.querySelector('textarea'));`);
    janela = (w.document.querySelector('.var-dialog').textContent || '').replace(/\\s+/g, ' ');
    assert.ok(!janela.includes('O aviso que chegou'),
              'perfil de mensagem ganhou variavel de aviso que nunca teria valor');
    assert.ok(janela.includes('Quem enviou') && janela.includes('{name}'),
              'sumiu o grupo de sempre do perfil de mensagem');
    w.eval(`document.querySelector('.var-fechar').click()`);
    // a busca nao pode estourar num grupo que a janela nao montou
    w.eval(`const b=document.querySelector('.var-busca input')||document.querySelector('.var-dialog input');
b.value='notificacao';b.dispatchEvent(new Event('input',{bubbles:true}));`);
    w.window.close();
}
'''
dom = DOM.read_text(encoding='utf-8')
ancora = "console.log('Notificação de aplicativo:"
if 'O aviso que chegou' not in dom:
    assert dom.count(ancora) == 1
    DOM.write_text(dom.replace(ancora, BLOCO + ancora, 1), encoding='utf-8')
    print('  ok: bloco 9 no DOM')
