# -*- coding: utf-8 -*-
"""O clique em "MUDAR PARA A CONVERSA QUE ACIONOU O PERFIL" tem de sobreviver ao render.

10/12, print 11:24: o botao aparecia e nao fazia nada. Rodando o corpo EXATO do
handler contra as funcoes reais do editor, o destino voltava a 'USUARIOS': o proprio
`render()` que o clique dispara re-chamava herdarDestinosDoTopo(), que via a lista
vazia, re-enchia com o topo do perfil e escrevia o destino por cima da escolha do
usuario.

Os casos abaixo sao o contrato das duas rodadas: 19:19 (tarefa nova herda a lista do
topo) e 11:24 (a escolha explicita do usuario vence a heranca).
"""
import json
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import test_encerrar_chamada_salva as base
from extrair_js import funcao

RAIZ = base.RAIZ
ARQS = ('tarefas-editor.html', 'tarefas-avulsas.html')
ROTULO = 'MUDAR PARA A CONVERSA QUE ACIONOU O PERFIL'
GUARDA = "if(!semConversaDeOrigem(f)&&t.destino!=='CONVERSA_DO_EVENTO')box.append"

# O stub do prelude serve ao adicionarTarefa; aqui herdarDestinosDoTopo e' justamente
# a funcao sob teste, entao cede o lugar ao corpo real do HTML.
SEM_STUB = 'const herdarDestinosDoTopo = () => {};'

# Funcoes de destino de que o painel depende (alem das que adicionarTarefa ja puxa).
DEPENDENCIAS = ('destinosDoTopo', 'usaDestinosDoTopo', 'herdarDestinosDoTopo',
                'separarDestinatarios', 'normalizarJid', 'citaAutomatica', 'fonteCitar')

VERIFICA = r"""
const TOPO = ['558197573129@s.whatsapp.net'];
const perfilGatilho = { modoOrigem: 'SELECIONADAS', origensPermitidas: TOPO.slice(),
                        tipoGatilho: 'QUALQUER' };
const perfilHorario = { modoOrigem: 'SELECIONADAS', origensPermitidas: TOPO.slice(),
                        tipoGatilho: 'HORARIO', horarioAtivo: true };
// o handler EXATO que a tela instala no botao
const clica = new Function('t', 'render', %s);
const reRenderiza = (f, a) => { herdarDestinosDoTopo(f, a); };

// 1) o perfil que o usuario tem salvo HOJE (1.1.62/1.1.63): a tarefa de texto ficou
//    gravada como USUARIOS + a lista do topo. Reconstroi esse estado, nao o rascunho
//    novo -- depois da correcao, tarefa nova em perfil de gatilho nem herda mais.
const salvo = nova('TEXTO');
salvo.tarefaTexto.destino = 'USUARIOS';
salvo.tarefaTexto.categoria = '';
salvo.tarefaTexto.destinatarios = TOPO.slice();
reRenderiza(perfilGatilho, salvo);
diz(salvo.tarefaTexto.destino === 'USUARIOS', 'estado gravado foi mexido: ' + salvo.tarefaTexto.destino);
clica(salvo.tarefaTexto, () => reRenderiza(perfilGatilho, salvo));
diz(salvo.tarefaTexto.destino === 'CONVERSA_DO_EVENTO',
    'clique desfeito: voltou a ' + salvo.tarefaTexto.destino);
diz(salvo.tarefaTexto.destinatarios.length === 0,
    'a lista herdada continuou la: ' + JSON.stringify(salvo.tarefaTexto.destinatarios));

// 2) re-renderizar o painel inteiro (fechar e abrir) nao pode reverter
reRenderiza(perfilGatilho, salvo);
clica(salvo.tarefaTexto, () => {});
reRenderiza(perfilGatilho, salvo);
diz(salvo.tarefaTexto.destino === 'CONVERSA_DO_EVENTO', 'um novo render reverter a escolha');

// 3) tarefa nova em perfil de HORARIO: herdar continua valendo (print 19:19).
//    So' faz sentido na tela de perfis -- a aba avulsa nao tem perfil de horario.
//    SemOrigem vem do `atual` global, entao e' ele que tem de virar horario.
if (%s) {
  // O rascunho de perfil de horario nasce destino 'USUARIOS' com lista vazia (o
  // teste abaixo confere essa linha no HTML); aqui vale o contrato da heranca.
  const horario = nova('TEXTO');
  horario.tarefaTexto.destino = 'USUARIOS';
  horario.tarefaTexto.destinatarios = [];
  herdarDestinosDoTopo(perfilHorario, horario);
  diz(horario.tarefaTexto.destino === 'USUARIOS',
      'horario perdeu a heranca: ' + horario.tarefaTexto.destino);
  diz(JSON.stringify(horario.tarefaTexto.destinatarios) === JSON.stringify(TOPO),
      'horario sem a lista do topo: ' + JSON.stringify(horario.tarefaTexto.destinatarios));
  // e o botao continua oferecido para quem quiser trocar depois
  clica(horario.tarefaTexto, () => reRenderiza(perfilHorario, horario));
  diz(horario.tarefaTexto.destino === 'CONVERSA_DO_EVENTO', 'horario nao deixou trocar');
}

// 4) sem topo escolhido, nada e inventado
const semTopo = nova('TEXTO');
herdarDestinosDoTopo({ modoOrigem: 'TODAS', origensPermitidas: [], tipoGatilho: 'QUALQUER' }, semTopo);
diz(semTopo.tarefaTexto.destinatarios.length === 0, 'herdou destinatarios sem topo no perfil');

// 5) a escolha vale tambem para os outros paineis que oferecem o botao
const local = nova('LOCALIZACAO');
local.tarefaTexto.destino = 'GRUPOS';
local.tarefaTexto.destinatarios = TOPO.slice();
clica(local.tarefaTexto, () => reRenderiza(perfilGatilho, local));
diz(local.tarefaTexto.destino === 'CONVERSA_DO_EVENTO', 'localizacao: clique desfeito');

console.log(falhas.length ? 'FALHAS:\n' + falhas.join('\n') : 'ok');
process.exit(falhas.length ? 1 : 0);
"""


def corpo_do_clique(html):
    """O miolo do `()=>{...}` do botao, exatamente como esta no HTML testado."""
    ini = html.index("button(tr('%s'),()=>{" % ROTULO)
    start = html.index('()=>{', ini) + 5
    return html[start:html.index('}', start)]


def dependencias(html):
    """Recorta do HTML os trechos que o painel usa e adicionarTarefa nao puxa sozinho."""
    trechos = [base.linha_html(html, c) for c in base.CONTADOR_HTML]
    for nome in DEPENDENCIAS:
        if ('function %s(' % nome) in html:
            trechos.append(funcao(html, nome))
        else:
            trechos.append(base.linha_html(html, 'const %s=' % nome))
    return trechos


class CliqueMudaDestinoTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if shutil.which('node') is None:
            raise unittest.SkipTest('node indisponivel neste ambiente')
        cls.dir = tempfile.TemporaryDirectory()
        pasta = Path(cls.dir.name)
        cls.html = {}
        original = base.PRELUDE
        try:
            base.PRELUDE = original.replace(SEM_STUB, '')
            for nome in ARQS:
                html = (RAIZ / 'app/src/main/assets' / nome).read_text(encoding='utf-8')
                cls.html[nome] = html
                js = base.harness(html, VERIFICA % (json.dumps(corpo_do_clique(html)),
                                          'true' if nome == 'tarefas-editor.html' else 'false'),
                                  dependencias(html))
                (pasta / ('clique-%s.js' % nome)).write_text(js, encoding='utf-8')
        finally:
            base.PRELUDE = original

    @classmethod
    def tearDownClass(cls):
        if hasattr(cls, 'dir'):
            cls.dir.cleanup()

    def roda(self, arquivo):
        caminho = Path(self.dir.name) / ('clique-%s.js' % arquivo)
        r = subprocess.run(['node', str(caminho), str(RAIZ / 'app/src/main/assets' / arquivo)],
                           capture_output=True, text=True, timeout=120)
        self.assertEqual(0, r.returncode, '%s: %s%s' % (arquivo, r.stdout, r.stderr[-700:]))
        self.assertTrue(r.stdout.startswith('ok'), '%s: %s' % (arquivo, r.stdout))

    def test_o_clique_sobrevive_ao_render(self):
        for nome in ARQS:
            with self.subTest(arquivo=nome):
                self.roda(nome)

    def test_o_handler_rodado_e_o_mesmo_da_tela(self):
        """Sem isto o teste poderia rodar um handler inventado e continuar verde."""
        for nome, html in self.html.items():
            with self.subTest(arquivo=nome):
                corpo = corpo_do_clique(html)
                self.assertIn("t.destino='CONVERSA_DO_EVENTO'", corpo)
                self.assertIn('t.destinatarios=[]', corpo)
                self.assertIn('render()', corpo)
                # tres paineis oferecem o botao: texto/midia com lista herdada, lista
                # escolhida a mao e localizacao
                self.assertEqual(3, html.count("button(tr('%s')" % ROTULO),
                                     '%s: mudou o numero de botoes' % nome)
                self.assertEqual(3, html.count(GUARDA), '%s: botao sem guarda' % nome)

    def test_a_guarda_de_herdar_vem_antes_de_escrever_o_destino(self):
        for nome, html in self.html.items():
            with self.subTest(arquivo=nome):
                corpo = funcao(html, 'herdarDestinosDoTopo')
                guarda = "if(t.destino==='CONVERSA_DO_EVENTO')return;"
                self.assertIn(guarda, corpo)
                # ordem e o defeito: depois de escrever, a guarda nao vale nada
                self.assertLess(corpo.index(guarda), corpo.index('t.destino=partes.'),
                                '%s: guarda chegou tarde demais' % nome)

    def test_tarefa_de_gatilho_nasce_com_a_conversa_do_evento(self):
        """E por isso que a heranca so' pode valer para quem nao escolheu destino."""
        for nome, html in self.html.items():
            with self.subTest(arquivo=nome):
                self.assertIn("destino:semOrigem?'USUARIOS':'CONVERSA_DO_EVENTO'", html)


if __name__ == '__main__':
    unittest.main()
