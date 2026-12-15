# -*- coding: utf-8 -*-
"""Tarefa "Encerrar chamada" (ENCERRAR_CHAMADA):addível, salvável e legível.

10/12, print 09:19 -- ao adicionar a tarefa o editor mostrava "Tarefa anterior
indisponível" no resumo do bloco e "Failed requirement." na barra de status: o
rascunho saía com `tarefaTexto` (o editor não conhecia o tipo na lista de tipos
sem mensagem) e o `require` nu do LeitorFluxos derrubava o salvamento sem dizer
nada.

Estes testes executam o JavaScript embarcado (node) para provar o JSON que o
editor gera e conferem o contrato do lado Kotlin: a lista que devolve null, a
mensagem do require e a rede de proteção `textoErro`, que não pode mais deixar
"Failed requirement." chegar à tela.
"""
from pathlib import Path
import json
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import re
import shutil
import subprocess
import tempfile
import unittest

RAIZ = Path(__file__).resolve().parents[1]
EDIT = (RAIZ / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')
AVUL = (RAIZ / 'app/src/main/assets/tarefas-avulsas.html').read_text(encoding='utf-8')
TAREFAS = RAIZ / 'app/src/main/java/com/wca/independente/tarefas'
LEITOR = (TAREFAS / 'LeitorFluxos.kt').read_text(encoding='utf-8')
ARMAZ = (TAREFAS / 'ArmazenamentoFluxos.kt').read_text(encoding='utf-8')
ERROS = (TAREFAS / 'ErrosFluxos.kt').read_text(encoding='utf-8')
TELA = (TAREFAS / 'TelaTarefas.kt').read_text(encoding='utf-8')
TELA_AV = (TAREFAS / 'TelaEnvioAvulso.kt').read_text(encoding='utf-8')
EXEC = (TAREFAS / 'ExecutorAvulso.kt').read_text(encoding='utf-8')
MAIN = (RAIZ / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
CONFIG = (RAIZ / 'app/src/main/java/com/wca/independente/ConfiguracoesApi.kt').read_text(encoding='utf-8')
EVENTO_CALL = (RAIZ.parent / 'api/infrastructure/whatsapp/event_call.go').read_text(encoding='utf-8')


from extrair_js import funcao, lista  # noqa: E402  (mesma pasta de tools/)

NL = chr(10)
BS = chr(92)

# O prelude abaixo roda o adicionarTarefa EXATO do HTML (extraído por Python e
# colado no script), com o mínimo de ambiente: as funções do editor que ele chama
# são stubs, mas o corpo da tarefa é o código real que o WebView executa.
PRELUDE = r"""
const fs = require('fs');
const html = fs.readFileSync(process.argv[2], 'utf8');
const falhas = [];
const diz = (cond, msg) => { if (!cond) falhas.push('FALHA: ' + msg); };
const tr = (x) => String(x);
const alert = (m) => { global.__alerta = m };
const status = () => {};
const render = () => {};
const herdarDestinosDoTopo = () => {};
const semConversaDeOrigem = () => false;
var seletorTarefa = { acoes: [], posicaoMenu: -1 };
var atual = { acoes: [], etapas: [], tipoGatilho: 'QUALQUER', gatilhos: [] };
var tarefasAbertas = new WeakSet();
var painelTarefaNova = null;
var tarefaNova = null;
// a tarefa vai para seletorTarefa.acoes, mas o ponteiro vivo é painelTarefaNova
// (a função zera seletorTarefa no fim).
let criada = [];
function nova(tipo) {
  seletorTarefa = { acoes: [], posicaoMenu: -1 };
  painelTarefaNova = null;
  adicionarTarefa(tipo);
  criada = seletorTarefa === null ? [painelTarefaNova] : [];
  return painelTarefaNova;
}
"""

CHECKS = r"""
// --- adicionarTarefa: o rascunho que vai para o Android ------------------
const a = nova('ENCERRAR_CHAMADA');
diz(!!a, 'nenhuma tarefa criada');
if (a) {
  diz(a.tipo === 'ENCERRAR_CHAMADA', 'tipo perdido: ' + JSON.stringify(a.tipo));
  diz(!('tarefaTexto' in a), 'saiu com tarefaTexto (era isto que explodia no require): ' + JSON.stringify(Object.keys(a)));
  diz(Array.isArray(a.opcoes) && a.opcoes.length === 0, 'opções: ' + JSON.stringify(a.opcoes));
  diz(a.conteudo === '', 'conteúdo deveria nascer vazio: ' + JSON.stringify(a.conteudo));
  diz(!global.__alerta, 'alert indevido: ' + global.__alerta);
}
for (const t of ['CHAMADA', 'FLASH', 'MARCAR_LIDA']) {
  const tNova = nova(t);
  diz(tNova && !('tarefaTexto' in tNova), t + ' deveria nascer sem tarefaTexto');
}
const tex = nova('TEXTO');
diz(criada.length === 1 && criada[0] === tex, 'a tarefa não entrou na lista do bloco');
diz(tex && tex.tarefaTexto && tex.tarefaTexto.destino === 'CONVERSA_DO_EVENTO',
    'TEXTO perdeu a tarefa de envio: ' + JSON.stringify(tex && tex.tarefaTexto));
diz(tex && Array.isArray(tex.tarefaTexto.destinatarios), 'destinatários de TEXTO');

// --- resumo do bloco: a tarefa precisa ter nome ---------------------------
const inicio = html.indexOf("a.tipo==='TEXTO'?tr(a.tarefaTexto");
const cauda = "tr('Tarefa anterior indisponível')";
diz(inicio >= 0, 'cadeia de rótulos do painel não encontrada');
if (inicio >= 0) {
  const fim = html.indexOf(cauda, inicio);
  diz(fim > inicio, 'fim da cadeia de rótulos não encontrado');
  const expressao = html.slice(inicio, fim + cauda.length);
  const da = (tipo) => { const a = { tipo }; return eval('(' + expressao + ')'); };
  diz(da('ENCERRAR_CHAMADA') === 'Encerrar chamada', 'resumo do bloco: ' + da('ENCERRAR_CHAMADA'));
  diz(da('CHAMADA') === 'Realizar chamada', 'resumo de CHAMADA: ' + da('CHAMADA'));
  diz(da('TEXTO') === 'Texto', 'resumo de TEXTO: ' + da('TEXTO'));
  diz(da('CARROSSEL') === 'Carrossel de imagens', 'resumo de CARROSSEL: ' + da('CARROSSEL'));
  diz(da('MARCAR_LIDA') === 'Marcar como lida', 'resumo de MARCAR_LIDA: ' + da('MARCAR_LIDA'));
  // 12/12: sete tipos salváveis apareciam como "Tarefa anterior indisponível".
  const ESPERADOS = {LISTA_INTERATIVA: 'Lista interativa', PIX_CARD: 'Cartão Pix',
    MENCAO_FANTASMA: 'Menção fantasma', RESPONDER_STATUS: 'Responder ao status',
    STATUS_TEXTO: 'Status de texto', STATUS_IMAGEM: 'Status com imagem', STATUS_VIDEO: 'Status com vídeo'};
  for (const [tipo, rotulo] of Object.entries(ESPERADOS)) {
    diz(da(tipo) === rotulo, 'resumo de ' + tipo + ': ' + da(tipo));
  }
  diz(da('APAGAR_STATUS') === 'Apagar todos os status' || da('APAGAR_STATUS') !== 'Tarefa anterior indisponível',
      'APAGAR_STATUS sem rótulo');
}
console.log(falhas.length ? 'FALHAS:\n' + falhas.join('\n') : 'ok');
process.exit(falhas.length ? 1 : 0);
"""


CONSTES = re.compile(BS + "b([A-Z][A-Z_0-9]{3,})" + BS + "b")


def harness(texto_html, verificacoes, extras=()):
    """Monta o JavaScript que roda no node o adicionarTarefa EXATO do HTML.

    O corpo da funcao e' real; so' as funcoes de tela viram stubs. As constantes
    de que ela depende sao resolvidas em profundidade primeiro, porque
    TIPOS_DE_TAREFA espalha ...TIPOS_GRUPO e o dependido precisa nascer antes.
    `extras` acrescenta trechos do proprio HTML (o contador do resumo, por
    exemplo), ja' que nao sao chamados por adicionarTarefa.
    """
    fonte = funcao(texto_html, 'adicionarTarefa')
    declaradas, vistas = [], set()

    def resolve(const):
        if const in vistas:
            return
        vistas.add(const)
        try:
            decl = lista(texto_html, const)
        except AssertionError:
            return
        for outra in CONSTES.findall(decl):
            resolve(outra)
        declaradas.append(decl)

    for const in CONSTES.findall(fonte):
        resolve(const)
    return NL.join([PRELUDE] + declaradas + list(extras) + [fonte, verificacoes])


def linha_html(texto_html, comeco):
    """Uma linha de declaracao do HTML, recortada pelo comeco (o contador do
    resumo e declarado em linha unica, entao recortar a linha basta)."""
    i = texto_html.index(comeco)
    return texto_html[i:texto_html.index(NL, i)]


CONTADOR_HTML = ('const TIPOS_TAREFA_RESUMO=new Set([', 'const temMidiaResumo=', 'const contaTarefas=')


class EditorGeraTarefaSemTextoTest(unittest.TestCase):
    """Roda no node o adicionarTarefa EXATO dos dois HTML gerados."""

    CONSTES = CONSTES

    @classmethod
    def setUpClass(cls):
        if shutil.which('node') is None:
            raise unittest.SkipTest('node indisponivel neste ambiente')
        cls.dir = tempfile.TemporaryDirectory()
        base = Path(cls.dir.name)
        for nome in ('tarefas-editor.html', 'tarefas-avulsas.html'):
            texto = (RAIZ / 'app/src/main/assets' / nome).read_text(encoding='utf-8')
            (base / ('harness-%s.js' % nome)).write_text(harness(texto, CHECKS), encoding='utf-8')

    @classmethod
    def tearDownClass(cls):
        if hasattr(cls, 'dir'):
            cls.dir.cleanup()

    def executa(self, arquivo):
        base = Path(self.dir.name)
        r = subprocess.run(['node', str(base / ('harness-%s.js' % arquivo)),
                            str(RAIZ / 'app/src/main/assets' / arquivo)],
                           capture_output=True, text=True, timeout=120)
        self.assertEqual(0, r.returncode,
                         'o editor recusou a tarefa:' + r.stdout + r.stderr)
        self.assertTrue(r.stdout.startswith('ok'), r.stdout)

    def test_editor_profile(self):
        self.executa('tarefas-editor.html')

    def test_editor_avulso(self):
        self.executa('tarefas-avulsas.html')


class ResumoDoBlocoTest(unittest.TestCase):
    """O painel e as etiquetas precisam conhecer o tipo, em ambos os HTML."""

    def test_rotulo_existe_na_cadeia_do_painel(self):
        for nome, txt in (('editor', EDIT), ('avulso', AVUL)):
            with self.subTest(arquivo=nome):
                self.assertIn("a.tipo==='ENCERRAR_CHAMADA'?tr('Encerrar chamada'):tr('Tarefa anterior indisponível')", txt)

    def test_o_tipo_e_conhecido_em_toda_a_tela(self):
        for nome, txt in (('editor', EDIT), ('avulso', AVUL)):
            with self.subTest(arquivo=nome):
                self.assertIn("'ENCERRAR_CHAMADA'", txt)
                self.assertGreaterEqual(txt.count('ENCERRAR_CHAMADA'), 8, '%s: o tipo sumiu de algum ramo' % nome)


class AndroidAceitaOQueOEditorSalvaTest(unittest.TestCase):
    def test_leitor_devolve_null_para_o_tipo(self):
        # É a lista que decide "esta tarefa não manda mensagem": fora dela o require
        # de baixo derruba o salvamento (foi o "Failed requirement." de 10/12).
        self.assertIn('"GRUPO_RESTRICAO","GRUPO_TOPICO","LOCALIZACAO","CHAMADA","ENCERRAR_CHAMADA","GERENCIAR_PERFIL")) return null', LEITOR)

    def test_o_require_que_explode_tem_mensagem(self):
        m = re.search(r'require\(a\.opt\("tarefaTexto"\) is JSONObject[^\n]*\{ "([^"]+)" \}', LEITOR)
        self.assertIsNotNone(m, 'o require da tarefa de texto voltou a ficar mudo')
        self.assertEqual('Esta tarefa não envia mensagem de texto.', m.group(1))

    def test_motor_valida_a_tarefa_sem_linhas(self):
        # ArmazenamentoFluxos: o tipo cai no ramo genérico, que só cobra mensagem dos
        # tipos de texto -- e o Conteudo vazio é preenchido pelo CallID no despacho.
        self.assertIn('if (tipoAcao == MotorFluxo.TipoAcao.TEXTO || tipoAcao == MotorFluxo.TipoAcao.STATUS_TEXTO)', ARMAZ)
        self.assertIn('require(conteudo.isNotBlank()) { "Tarefa ${k + 1}: preencha a mensagem." }', ARMAZ)
        # textoSomente(): sem o tipo aqui o perfil inteiro era ignorado sem aviso.
        corpo = LEITOR.split('fun textoSomente()')[1].split('fun origemPermite')[0]
        self.assertIn('MotorFluxo.TipoAcao.ENCERRAR_CHAMADA', corpo)

    def test_nenhum_require_do_pacote_fica_sem_mensagem(self):
        """Invariant: require nu == "Failed requirement." na tela."""
        def fecha(txt, i):
            nivel = 0
            for j in range(i, len(txt)):
                if txt[j] == '(':
                    nivel += 1
                elif txt[j] == ')':
                    nivel -= 1
                    if nivel == 0:
                        return j
            return -1

        mudos = []
        for arquivo in sorted(TAREFAS.glob('*.kt')):
            if arquivo.name == 'ErrosFluxos.kt':
                continue
            txt = arquivo.read_text(encoding='utf-8')
            sem_comentario = re.sub(r'("(?:[^"\\\n]|\\.)*")|//[^\n]*', lambda m: m.group(1) or '', txt)
            for m in re.finditer(r'\brequire\(', sem_comentario):
                fim = fecha(sem_comentario, m.end() - 1)
                if fim < 0:
                    continue
                depois = sem_comentario[fim + 1:fim + 40].lstrip()
                if depois.startswith('{') or depois.startswith(','):
                    continue
                linha = sem_comentario[:m.start()].count('\n') + 1
                mudos.append('%s:%d' % (arquivo.name, linha))
        self.assertEqual([], mudos, 'require sem mensagem: ' + ', '.join(mudos))

    def test_a_barra_nao_mostra_a_frase_do_kotlin(self):
        self.assertIn('"Failed requirement."', ERROS)
        self.assertIn('A tarefa não foi aceita.', ERROS)
        for nome, txt in (('TelaTarefas', TELA), ('TelaEnvioAvulso', TELA_AV)):
            with self.subTest(tela=nome):
                self.assertIn('private fun erro(t: Throwable) = IdiomaWca.t(activity, textoErro(t))', txt)
                self.assertNotIn('t.message?.take(240) ?:', txt)
        self.assertIn('${textoErro(it)}', EXEC)


class AvisoDeTodasAsChamadasTest(unittest.TestCase):
    """A chave já existia escondida em "Mensagens"; agora é um grupo próprio."""

    def test_campo_tem_grupo_e_rotulo_claros(self):
        campo = [l for l in CONFIG.split('\n') if 'WHATSAPP_AUTO_REJECT_CALL' in l][0]
        self.assertIn('"Recusar todas as chamadas recebidas"', campo)
        self.assertIn('"Chamadas", "booleano"', campo)
        self.assertIn('para qualquer número', campo)

    def test_a_api_recusa_toda_oferta_de_chamada(self):
        # Antes de persistir e de tocar o webhook: `AutoRejected` chega true ao app.
        bloco = EVENTO_CALL[:EVENTO_CALL.index('if chatStorageRepo != nil')]
        self.assertIn('RememberCallOffer(evt.CallID, evt.CallCreator, evt.GroupJID)', bloco)
        self.assertIn('if config.WhatsappAutoRejectCall {', bloco)
        self.assertIn('client.RejectCall(rejectCtx, evt.CallCreator, evt.CallID)', bloco)

    def test_a_modal_de_confirmação_vem_antes_da_tela(self):
        ini = MAIN.index('private fun editarConfiguracao()')
        abrir = MAIN[ini:MAIN.index('private fun abrirConfiguracoesDaApi()')]
        # A tela só abre pelo botão SIM: nada de chamar a janela direto.
        self.assertNotIn('ConfiguracoesApi(', abrir, 'a tela ainda abre sem confirmação')
        bloco = abrir[abrir.index('DialogoWca.Builder(this)'):]
        self.assertIn('.setTitle("Abrir as configurações da API?")', bloco)
        self.assertIn('.setMessage("Esta tela altera o comportamento do serviço', bloco)
        self.assertIn('.setNegativeButton("NÃO", null)', bloco)
        self.assertIn('.setPositiveButton("SIM") { _, _ -> abrirConfiguracoesDaApi() }', bloco)
        sem_sim = abrir.replace('.setPositiveButton("SIM") { _, _ -> abrirConfiguracoesDaApi() }', '')
        self.assertNotIn('abrirConfiguracoesDaApi()', sem_sim,
                         'a tela abre antes do "Sim"')
        self.assertIn('.show()', bloco)
        corpo = MAIN[MAIN.index('private fun abrirConfiguracoesDaApi()'):]
        self.assertIn('ConfiguracoesApi(this, worker, ::reiniciarApiDasTelas).abrir()', corpo[:400])
        # 13/12, 15:30: a caixa postal virou item do menu e reinicia o servico pelo MESMO
        # caminho da tela da API. Duas copias do reinicio e exatamente o defeito que ja
        # morou aqui, entao a guarda cobra a funcao compartilhada pelo nome.
        self.assertIn('CaixaPostal(this, worker, ::reiniciarApiDasTelas).abrir()', MAIN)
        self.assertEqual(MAIN.count('private fun reiniciarApiDasTelas'), 1)

    def test_o_resto_da_tela_nao_perdeu_a_entrada(self):
        # "settings" no menu continua apontando para a função que confirma.
        self.assertIn('"settings" to { editarConfiguracao() }', MAIN)


class ExecutaEmTodaChamadaTest(unittest.TestCase):
    """A tarefa tem de rodar em toda chamada, nao so na primeira (10/12, print 10:16).

    O Despachante devolve "" para ENCERRAR_CHAMADA de proposito -- o /call/reject nao
    cria mensagem. Se o Gerenciador tratar a tarefa como envio de mensagem, ele reserva
    o destino, nao consegue confirmar e deixa a reserva presa: a chamada seguinte morre
    em "Envio anterior neste destino sem confirmacao." antes de qualquer POST.
    """

    GER = (TAREFAS / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
    DESP = (TAREFAS / 'DespachanteFluxos.kt').read_text(encoding='utf-8')

    def test_encerrar_chamada_nao_reserva_nem_confirma(self):
        m = re.search(r'else if \(enviada\.tipo==MotorFluxo\.TipoAcao\.CHAMADA \|\| '
                      r'enviada\.tipo==MotorFluxo\.TipoAcao\.ENCERRAR_CHAMADA\)', self.GER)
        self.assertIsNotNone(m, 'a tarefa voltou a cair no ramo de mensagem')
        # o ramo tem de vir antes do else que reserva/confirma o envio
        self.assertLess(m.start(), self.GER.index('dbh.reservarEnvio(db,e.conta,destino)'))
        # corpo do ramo, sem os comentarios (eles citam os nomes que estamos caçando)
        trecho = self.GER[m.start():self.GER.index('} else', m.start())]
        codigo = '\n'.join(l for l in trecho.splitlines() if not l.strip().startswith('//'))
        self.assertNotIn('confirmarEnvio', codigo)
        self.assertNotIn('reservarEnvio', codigo)
        self.assertIn('transporte.enviar(', codigo)

    def test_reserva_nao_fica_presa_sem_identificador(self):
        ini = self.GER.index('dbh.reservarEnvio(db,e.conta,destino)')
        fim = self.GER.index('dbh.confirmarEnvio(db,e.conta,destino,id)')
        trecho = self.GER[ini:fim]
        self.assertIn('if (id.isBlank())', trecho)
        self.assertIn('dbh.liberarReserva(db,e.conta,destino)', trecho)
        self.assertIn('error("A API não confirmou o envio.")', trecho)

    def test_o_despacho_confirma_o_contracto_do_vazio(self):
        self.assertIn('efetiva.tipo==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA) return ""', self.DESP)


class ResponderQuemAcionouTest(unittest.TestCase):
    """10/12, print 10:43: a tarefa de envio herdava a lista do topo e a alternativa
    "Conversa que acionou o perfil" só existia dentro da caixa de destino."""

    BOTAO = "button(tr('MUDAR PARA A CONVERSA QUE ACIONOU O PERFIL'),()=>{t.destino='CONVERSA_DO_EVENTO';t.categoria='';t.destinatarios=[];render()})"

    def test_o_botao_aparece_em_cada_ramo_de_destino(self):
        for nome, txt in (('editor', EDIT), ('avulso', AVUL)):
            with self.subTest(arquivo=nome):
                # texto/midia nos dois ramos (lista herdada e lista escolhida) + localizacao
                self.assertEqual(3, txt.count(self.BOTAO), '%s: botão faltando em algum ramo' % nome)

    def test_o_botao_nao_aparece_para_perfil_de_horario(self):
        # Sem conversa de origem nao ha a quem responder: todo botao precisa da guarda,
        # nao basta uma delas existir (a checagem por mutacao pegou essa armadilha).
        guarda = "if(!semConversaDeOrigem(f)&&t.destino!=='CONVERSA_DO_EVENTO')box.append"
        for nome, txt in (('editor', EDIT), ('avulso', AVUL)):
            with self.subTest(arquivo=nome):
                self.assertEqual(3, txt.count(guarda), '%s: botao sem guarda em algum ramo' % nome)

    def test_o_javascript_embarcado_projaria(self):
        """Sem isto um edicao no HTML quebrava a tela e so aparecia no aparelho."""
        if shutil.which('node') is None:
            self.skipTest('node indisponivel neste ambiente')
        for nome in ('tarefas-editor.html', 'tarefas-avulsas.html'):
            texto = (RAIZ / 'app/src/main/assets' / nome).read_text(encoding='utf-8')
            blocos = re.findall(r'<script>(.*?)</script>', texto, re.S)
            self.assertTrue(blocos, '%s sem <script>' % nome)
            for i, b in enumerate(blocos):
                with tempfile.NamedTemporaryFile('w', suffix='.js', delete=False, encoding='utf-8') as f:
                    f.write(b)
                    caminho = f.name
                try:
                    r = subprocess.run(['node', '--check', caminho],
                                       capture_output=True, text=True, timeout=120)
                    self.assertEqual(0, r.returncode,
                                     '%s bloco %d: %s' % (nome, i, r.stderr[:400]))
                finally:
                    Path(caminho).unlink()


CHECKS_CONTADOR = r"""
// 1) o rascunho real de cada tarefa do menu tem de ser contado como 1
const tiposMenu = [...new Set([...html.matchAll(/opcao\('([^']*)','[^']*','([A-Z_0-9]+)'/g)].map(m => m[2]))];
diz(tiposMenu.length >= 30, 'menu de tarefas quase vazio: ' + tiposMenu.length);
const quebrados = [], naoContados = [];
for (const tipo of tiposMenu) {
  let a = null;
  try { a = nova(tipo); } catch (e) { quebrados.push(tipo + ':' + String(e.message).slice(0, 40)); continue; }
  if (!a) { naoContados.push(tipo + ':sem rascunho'); continue; }
  const n = contaTarefas({ etapas: [{ acoes: [a] }] });
  if (n !== 1) naoContados.push(tipo + ':' + n);
}
diz(!quebrados.length, 'adicionarTarefa quebrou: ' + quebrados.join(', '));
diz(!naoContados.length, 'tarefas que o resumo nao conta: ' + naoContados.join(', '));

// 2) o caso do print 11:09
const perfilDoPrint = { etapas: [{ acoes: [nova('ENCERRAR_CHAMADA'), nova('TEXTO')] }] };
diz(contaTarefas(perfilDoPrint) === 2, 'print 11:09: duas tarefas contadas como ' + contaTarefas(perfilDoPrint));
diz(contaTarefas({ etapas: [{ acoes: [nova('ENCERRAR_CHAMADA')] }] }) === 1, 'so Encerrar chamada');

// 3) soma entre blocos, e nada de contar duas vezes
diz(contaTarefas({ etapas: [{ acoes: [nova('IMAGEM')], opcoes: [] }, { acoes: [nova('AUDIO')] }] }) === 2,
    'uma tarefa em cada bloco');
diz(contaTarefas({ etapas: [] }) === 0, 'perfil sem etapa');
diz(contaTarefas({}) === 0, 'perfil sem etapas');

// 4) invariante: tudo que o contador soma tem de ter nome na linha do bloco --
//    foi assim que 7 tipos apareceram como "Tarefa anterior indisponível".
const ini = html.indexOf("a.tipo==='TEXTO'?tr(a.tarefaTexto");
const cauda = "tr('Tarefa anterior indisponível')";
diz(ini >= 0, 'cadeia de rótulos do bloco não encontrada');
if (ini >= 0) {
  const cadeia = html.slice(ini, html.indexOf(cauda, ini) + cauda.length);
  // `a` precisa ser PARAMETRO: eval enxerga o escopo de onde esta escrito, nao o do
  // chamador -- foi assim que o teste do outro painel funciona.
  const nomeDe = (a) => eval('(' + cadeia + ')');
  // o rotulo de reserva SEM as aspas do tr(...): fatiar por indice e' o que deixou
  // esta checagem muda na primeira versao (comparava com "'Tarefa anterior...'").
  const reserva = 'Tarefa anterior indisponível';
  diz(cauda === "tr('" + reserva + "')", 'reserva mudou: ' + cauda);
  const mudos = [...TIPOS_TAREFA_RESUMO].filter(k => nomeDe({ tipo: k }) === reserva);
  diz(!mudos.length, 'contadas no resumo mas sem nome: ' + mudos.join(', '));
}
console.log(falhas.length ? 'FALHAS:\n' + falhas.join('\n') : 'ok');
process.exit(falhas.length ? 1 : 0);
"""


class ResumoContadorDeTarefasTest(unittest.TestCase):
    """10/12, print 11:09: o perfil tinha "Encerrar chamada" + "Texto" e a lista
    dizia "Chamada recebida → 1 tarefa".

    `contaTarefas` nao percorre as acoes contra uma regra unica: ele consulta
    TIPOS_TAREFA_RESUMO, uma lista a parte, mantida junto com perfilTexto(). Toda
    tarefa nova precisa entrar ali, e ENCERRAR_CHAMADA foi criada sem isso.
    """

    @classmethod
    def setUpClass(cls):
        if shutil.which('node') is None:
            raise unittest.SkipTest('node indisponivel neste ambiente')
        cls.dir = tempfile.TemporaryDirectory()
        base = Path(cls.dir.name)
        cls.textos = {}
        for nome in ('tarefas-editor.html', 'tarefas-avulsas.html'):
            texto = (RAIZ / 'app/src/main/assets' / nome).read_text(encoding='utf-8')
            cls.textos[nome] = texto
            extras = [linha_html(texto, c) for c in CONTADOR_HTML]
            (base / ('cont-%s.js' % nome)).write_text(harness(texto, CHECKS_CONTADOR, extras),
                                                     encoding='utf-8')

    @classmethod
    def tearDownClass(cls):
        if hasattr(cls, 'dir'):
            cls.dir.cleanup()

    def executa(self, arquivo):
        base = Path(self.dir.name)
        r = subprocess.run(['node', str(base / ('cont-%s.js' % arquivo)),
                            str(RAIZ / 'app/src/main/assets' / arquivo)],
                           capture_output=True, text=True, timeout=120)
        self.assertEqual(0, r.returncode, 'o contador recusou o teste:' + r.stdout + r.stderr)
        self.assertTrue(r.stdout.startswith('ok'), r.stdout)

    def test_o_contador_conhece_cada_tarefa_do_menu(self):
        for nome in self.textos:
            with self.subTest(arquivo=nome):
                self.executa(nome)

    def test_encerrar_chamada_esta_na_lista_fonte(self):
        # mensagem de erro direta: o teste de node diz o numero, aqui fica o motivo
        for nome, texto in self.textos.items():
            with self.subTest(arquivo=nome):
                linha = linha_html(texto, 'const TIPOS_TAREFA_RESUMO=new Set([')
                self.assertIn("'ENCERRAR_CHAMADA'", linha,
                              '%s: tipo ausente do contador do resumo' % nome)

    def test_o_contador_e_o_menu_nao_divergem(self):
        """O conjunto do resumo tem de cobrir os tipos que o menu realmente salva.

        Nao da' para comparar contra os nomes do menu: CITACAO e oferecida mas
        adicionarTarefa a grava como TEXTO (so' muda o painel). Por isso a lista
        vem do rascunho real, rodado no node pelo teste acima.
        """
        for nome, texto in self.textos.items():
            with self.subTest(arquivo=nome):
                linha = linha_html(texto, 'const TIPOS_TAREFA_RESUMO=new Set([')
                conhecidos = set(re.findall(r"'([A-Z_0-9]+)'", linha))
                self.assertGreaterEqual(len(conhecidos), 30, '%s: conjunto pequeno' % nome)
                # tipos gravados sem entrada no conjunto so' podem ser os de midia,
                # que a clausula do contaTarefas cobre a parte
                clausula = linha_html(texto, 'const contaTarefas=')
                por_midia = set(re.findall(r"'([A-Z_0-9]+)'", clausula)) & set(re.findall(
                    r"opcao\('(?:[^']*)','[^']*','([A-Z_0-9]+)'", texto))
                for tipo in sorted(por_midia):
                    self.assertIn("'" + tipo + "'", clausula,
                                  '%s: %s dependido de clausula inexistente' % (nome, tipo))


class ChamadaDeGrupoIgnoradaTest(unittest.TestCase):
    """Pedido do usuario (10/12, depois da 1.1.62): "Encerrar chamada" so deve agir em
    chamada individual; numa chamada de grupo a tarefa tem de ser ignorada.

    Nao e' detalhe estetico: a oferta de um grupo pertence ao grupo (pending_calls.go
    guarda `target = groupJID`) e o /call/reject derruba pelo CallID, entao um POST ali
    encerraria a conferencia de todo o grupo -- quem ligou nao era o alvo.
    """

    GER = (TAREFAS / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
    RECEB = (RAIZ / 'app/src/main/assets/receiver-eventos.html').read_text(encoding='utf-8')
    CODIGO = 'CHAMADA_DE_GRUPO_IGNORADA'
    CONDICAO = 'ENCERRAR_CHAMADA && e.origem==MotorFluxo.Origem.GRUPO'

    def _ramo(self):
        """Corpo do `if` que salta a tarefa, do `{` ate o `}` da mesma linha."""
        i = self.GER.index(self.CONDICAO)
        abre = self.GER.index('{', i)
        return self.GER[abre + 1:self.GER.index('}', abre)]

    def test_a_tarefa_e_saltada_antes_de_qualquer_post(self):
        i = self.GER.index(self.CONDICAO)
        # antes do ramo que envia e antes de qualquer reserva de envio
        self.assertLess(i, self.GER.index('enviada.tipo==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA)'))
        self.assertLess(i, self.GER.index('dbh.reservarEnvio(db,e.conta,destino)'))
        corpo = self._ramo()
        self.assertIn('continue', corpo)
        self.assertIn('ignorouChamadaDeGrupo=true', corpo)
        for proibido in ('transporte.enviar(', 'reservarEnvio', 'error(', 'require('):
            self.assertNotIn(proibido, corpo, 'ramo de ignorar nao pode conter: ' + proibido)

    def test_as_outras_tarefas_do_perfil_continuam(self):
        # Um `return` no lugar do `continue` derrubaria o evento inteiro: a tarefa de
        # texto que o usuario colocou depois do "Encerrar chamada" deixaria de sair.
        self.assertNotIn('return', self._ramo(), 'saltar a tarefa nao pode abortar o evento')

    def test_o_diagnostico_distingue_ignorado_de_enviado(self):
        ini = self.GER.index('mostraMenu=next.mostrarMenu')
        fim = self.GER.index('informar(if(next.acoes.isEmpty()')
        trecho = self.GER[ini:fim]
        salto = self.GER[self.GER.index('ignorouChamadaDeGrupo=true'):self.GER.index('algumEnvio=true')]
        # As duas flags precisam existir: sem algumEnvio, "encerrar + texto" num grupo
        # seria reportado como ignorado quando o texto foi realmente enviado.
        self.assertIn('var ignorouChamadaDeGrupo=false', trecho)
        self.assertIn('var algumEnvio=false', trecho)
        linha = self.GER[fim:self.GER.index(chr(10), fim)]
        self.assertIn('ignorouChamadaDeGrupo && !algumEnvio', linha)
        self.assertIn('"%s"' % self.CODIGO, linha)
        # a flag de "houve envio" tem de ser ligada DENTRO do laco, depois do salto
        self.assertIn('algumEnvio=true', self.GER[:fim])
        self.assertLess(self.GER.index('ignorouChamadaDeGrupo=true'), self.GER.index('algumEnvio=true'),
                        'algumEnvio=true antes do salto contaria a tarefa ignorada como enviada')

    def test_todo_codigo_de_diagnostico_tem_rotulo_na_tela(self):
        linha = self.GER[self.GER.index('informar(if(next.acoes.isEmpty()'):]
        linha = linha[:linha.index(chr(10))]
        codigos = set(re.findall(r'"([A-Z][A-Z_]{6,})"', linha))
        codigos |= set(re.findall(r'informar\("([A-Z][A-Z_]{6,})"\)', self.GER))
        self.assertTrue(codigos, 'nenhum codigo de diagnostico na linha final')
        self.assertIn(self.CODIGO, codigos)
        for codigo in sorted(codigos):
            with self.subTest(codigo=codigo):
                self.assertIn(codigo + ":'", self.RECEB, '%s sem rotulo em receiver-eventos' % codigo)
        rotulo = self.RECEB.split(self.CODIGO + ":'")[1].split("'")[0]
        self.assertIn('grupo', rotulo.lower())



class CatalogoTest(unittest.TestCase):
    NOVAS = [
        'Abrir as configurações da API?',
        'Esta tela altera o comportamento do serviço que atende o WhatsApp. Uma configuração incorreta pode interromper envios, recebimentos e conexões, e a API é reiniciada ao salvar. Deseja continuar?',
        'Recusar todas as chamadas recebidas',
        'Derruba a chamada assim que toca, para qualquer número, sem atendê-la. Não usar junto com o atendimento automático.',
        'Esta tarefa não envia mensagem de texto.',
        'MUDAR PARA A CONVERSA QUE ACIONOU O PERFIL',
        'Em chamada de grupo a tarefa é ignorada: a oferta pertence ao grupo e derrubá-la encerraria a conferência de todos.',
        'A tarefa não foi aceita. Revise os campos dela; se continuar, remova a tarefa e adicione de novo.',
    ]

    def test_as_frases_estam_em_todos_os_idiomas(self):
        dados = {}
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            caminho = RAIZ / 'app/src/main/assets/idiomas' / ('%s.json' % idioma)
            dados[idioma] = json.loads(caminho.read_text(encoding='utf-8'))
        for frase in self.NOVAS:
            for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
                with self.subTest(frase=frase[:40], idioma=idioma):
                    self.assertIn(frase, dados[idioma])
                    self.assertTrue(dados[idioma][frase].strip())
            self.assertNotEqual(dados['en'][frase], frase, 'inglês sem tradução: ' + frase)
            self.assertNotEqual(dados['ru'][frase], frase, 'russo sem tradução: ' + frase)


if __name__ == '__main__':
    unittest.main()
