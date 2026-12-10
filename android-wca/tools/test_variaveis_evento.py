# -*- coding: utf-8 -*-
"""Variáveis do evento no texto das tarefas + a escolha "conversa que acionou" que sobrevive.

Duas partes, duas ferramentas:

- o motor de troca (VariaveisEvento.java) e compilado e EXECUTADO com o JDK, como os
  outros testes Java do projeto: nenhuma assercao e feita relendo texto-fonte;
- as funcoes do editor (inserirVariavel, caixaVariaveis, separarTarefas) sao extraidas
  do proprio HTML e rodadas no node, porque o defeito de 1.1.65 nasceu justamente de
  testar o modelo sem rodar o handler.
"""
import json
import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from extrair_js import funcao as funcao_js

RAIZ = pathlib.Path(__file__).resolve().parents[2]
BASE = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas'
EDITOR = RAIZ / 'android-wca/app/src/main/assets/tarefas-editor.html'
JAVA_TESTE = RAIZ / 'android-wca/tools/tarefas-tests/TesteVariaveisEvento.java'
TEM_JDK = bool(shutil.which('javac') and shutil.which('java'))
TEM_NODE = shutil.which('node') is not None


def rodar_node(script):
    with tempfile.NamedTemporaryFile('w', suffix='.js', delete=False, encoding='utf-8') as f:
        f.write(script)
        caminho = f.name
    try:
        return subprocess.run(['node', caminho], capture_output=True, text=True, timeout=120)
    finally:
        pathlib.Path(caminho).unlink()


class MotorJavaTest(unittest.TestCase):
    """O que o aplicativo faz na hora de enviar, rodado de verdade."""

    @unittest.skipUnless(TEM_JDK, 'sem JDK para compilar o motor')
    def test_motor_troca_as_variaveis_do_evento(self):
        with tempfile.TemporaryDirectory() as out:
            fontes = [str(BASE / n) for n in ('MotorFluxo.java', 'TarefaTexto.java', 'FiltroOrigens.java',
                                              'VariaveisEvento.java')] + [str(JAVA_TESTE)]
            c = subprocess.run(['javac', '-encoding', 'UTF-8', '-d', out] + fontes,
                               capture_output=True, text=True, timeout=600)
            self.assertEqual(0, c.returncode, 'nao compilou:\n' + c.stderr[-1500:])
            r = subprocess.run(['java', '-cp', out, 'TesteVariaveisEvento'],
                               capture_output=True, text=True, timeout=300)
            self.assertEqual(0, r.returncode, r.stdout + r.stderr[-1500:])
            self.assertIn('TODOS OS CASOS PASSARAM', r.stdout)

    def test_o_cartao_do_flash_tambem_recebe_o_texto_trocado(self):
        ger = (BASE / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        i = ger.index('FlashEventos.mostrarDoEvento(')
        linha = ger[i:ger.index(chr(10), i)]
        self.assertIn('enviada.conteudo', linha, 'o Flash continuaria mostrando {name} cru: ' + linha[:90])

    def test_o_caminho_de_envio_usa_o_motor(self):
        ger = (BASE / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        self.assertIn('VariaveisEvento.Fonte { chave ->', ger,
                      'a fonte de valores nao esta montada no caminho do evento')
        # o evento cru so' existe como [registro] dentro de processar -- foi o que a
        # compilacao do CI pegou (Unresolved reference: recebido).
        self.assertIn('registro?.optJSONObject("variaveis")', ger)
        self.assertIn('if (variaveisDoEvento == null) null else VariaveisEvento.Fonte', ger,
                      'sem evento a fonte precisa ser nula, nao vazia')
        self.assertIn('val enviada=VariaveisEvento.preencher(when {', ger,
                      'a tarefa enviada nao passa mais pelo motor de variaveis')
        self.assertIn('}, fonte)', ger)


@unittest.skipUnless(TEM_NODE, 'node indisponivel neste ambiente')
class InsercaoTest(unittest.TestCase):
    def prelude(self):
        return '\n'.join([
            "const tr = (x) => String(x);",
            "global.window = {abaAvulsa:false};",
            "function el(tag,texto,classe){const n={tag,children:[],dataset:{},hidden:false,_text:'',get textContent(){return this._text},"
            "set textContent(v){this._text=String(v)},set className(v){this._classe=v},get className(){return this._classe||''},"
            "append(...xs){for(const x of xs)this.children.push(x)},focus(){this._foco=true},"
            "setAttribute(k,v){this['_a'+k]=String(v)},getAttribute(k){return this['_a'+k]},"
            "querySelectorAll(){return[]}};if(texto!==undefined)n.textContent=texto;if(classe)n.className=classe;"
            "global.__noves=n;return n}",
            "function campo(){return {value:'',selectionStart:0,selectionEnd:0,chamadas:0,foco:0,oninput(){this.chamadas++},"
            "focus(){this.foco++}}}",
        ])

    def script(self, *funcoes):
        html = EDITOR.read_text(encoding='utf-8')
        return self.prelude() + '\n' + '\n'.join(funcao_js(html, f) for f in funcoes)

    def test_a_chave_entra_na_posicao_do_cursor(self):
        js = self.script('inserirVariavel') + """
const c=campo();c.value='ola ';c.selectionStart=c.selectionEnd=4;
inserirVariavel(c,'{name}');
if(c.value!=='ola {name}') throw new Error('texto errado: '+c.value);
if(c.selectionStart!==10) throw new Error('cursor em '+c.selectionStart);
if(c.chamadas!==1) throw new Error('o campo nao avisou o modelo (chamadas='+c.chamadas+')');
// no meio do texto
const d=campo();d.value='a  b';d.selectionStart=d.selectionEnd=2;
inserirVariavel(d,'{time}');
if(d.value!=='a {time} b') throw new Error('insercao no meio: '+d.value);
// substituindo uma selecao
const e=campo();e.value='oi Fulano';e.selectionStart=3;e.selectionEnd=9;
inserirVariavel(e,'{name}');
if(e.value!=='oi {name}') throw new Error('selecao nao foi trocada: '+e.value);
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-600:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-400:])

    def test_a_aba_avulsa_nao_promete_variavel(self):
        # Sem evento nao ha o que devolver: o painel nao entra na aba avulsa.
        js = self.script('inserirVariavel', 'caixaVariaveis').replace(
            'global.window = {abaAvulsa:false};', 'global.window = {abaAvulsa:true};') + """
const box=el('div');
caixaVariaveis(box,campo());
if(box.children.some(x=>x.className==='var-linha')) throw new Error('painel de variaveis na aba avulsa');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-600:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout)

    def test_o_painel_monta_uma_vez_só(self):
        js = self.script('inserirVariavel', 'caixaVariaveis') + """
const VARIAVEIS_DO_EVENTO=[['name','Nome'],['number','Número'],['time','Hora'],['caption','Legenda']];
const VARIAVEIS_CRUZADAS=['sender_name','poll_response_vote','recebido_em'];
const box=el('div'),c=campo();
caixaVariaveis(box,c);
const linha=box.children.filter(x=>x.className==='var-linha');
if(linha.length!==1) throw new Error('painel duplicated: '+linha.length);
const painel=linha[0].children[1];
if(!painel.hidden) throw new Error('o painel deveria comecar fechado');
const chips=painel.children.filter(x=>x.className==='var-chip');
if(chips.length!==VARIAVEIS_DO_EVENTO.length) throw new Error('chips: '+chips.length);
if(chips[0].title!=='{name}') throw new Error('chip sem a chave no title: '+chips[0].title);
const selects=painel.children.filter(x=>x.tag==='select');
if(selects.length!==1) throw new Error('falta a lista das variaveis tecnicas');
const opcoes=selects[0].children;
if(opcoes.length!==VARIAVEIS_CRUZADAS.length+1) throw new Error('opcoes: '+opcoes.length);
if(opcoes[1].textContent!=='{sender_name}') throw new Error('opcao crua: '+opcoes[1].textContent);
// clicar num chip escreve no campo
chips[2].onclick();
if(c.value!=='{time}') throw new Error('chip nao inseriu: '+c.value);
if(c.foco!==1) throw new Error('o campo nao recebeu foco depois do clique');
// escolher na lista tecnica
const s=selects[0];s.value='poll_response_vote';s.onchange();
if(c.value!=='{time}{poll_response_vote}') throw new Error('lista nao inseriu: '+c.value);
if(s.value!=='') throw new Error('a lista nao foi reiniciada');
// o segundo chamado nao duplica
caixaVariaveis(box,c);
if(box.children.filter(x=>x.className==='var-linha').length!==1) throw new Error('painel duplicado no segundo render');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-800:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-600:])

    def test_todos_os_rotulos_dos_chips_sao_traduziveis(self):
        html = EDITOR.read_text(encoding='utf-8')
        funcao_js(html, 'caixaVariaveis')
        inicio = html.index('const VARIAVEIS_DO_EVENTO=[')
        fim = html.index('const VARIAVEIS_CRUZADAS=')
        trecho = html[inicio:fim]
        import re
        pares = re.findall(r"\['([a-z_]+)',tr\('([^']+)'\)\]", trecho)
        self.assertEqual(21, len(pares), 'chips com variavel: %d' % len(pares))
        catalogs = {}
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            catalogs[idioma] = json.loads((RAIZ / 'android-wca/app/src/main/assets/idiomas' /
                                           ('%s.json' % idioma)).read_text(encoding='utf-8'))
        for token, rotulo in pares:
            for idioma in catalogs:
                with self.subTest(token=token, idioma=idioma):
                    self.assertIn(rotulo, catalogs[idioma], '%s sem traducao' % rotulo[:30])
        tecnicas = re.findall(r"'([a-z0-9_]+)'", html[fim:fim + 4000])
        self.assertIn('sender_name', tecnicas)
        self.assertIn('poll_response_vote', tecnicas)
        self.assertGreater(len(tecnicas), 60, 'a lista tecnica encolheu')


class ConversaDoEventoPersisteTest(unittest.TestCase):
    """1.1.65 consertou o clique; o SALVAR desfazia a escolha (print 13:06)."""

    def base(self):
        return """
const tr=(x)=>String(x);
const window={abaAvulsa:false};
"""

    def test_o_salvar_nao_desfaz_a_conversa_do_evento(self):
        html = EDITOR.read_text(encoding='utf-8')
        js = self.base() + '\n'.join(funcao_js(html, f) for f in
                                     ('normalizarJid', 'separarDestinatarios', 'destinosDoTopo', 'separarTarefas')) + """
const f={modoOrigem:'SELECIONADAS',origensPermitidas:['558197573129@s.whatsapp.net'],
 etapas:[{id:'e',acoes:[
  {tipo:'TEXTO',conteudo:'oi',tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],categoria:'',citarMensagem:false}},
  {tipo:'TEXTO',conteudo:'sem escolha',tarefaTexto:{destino:'USUARIOS',destinatarios:[],categoria:'',citarMensagem:false}}
 ]}]};
separarTarefas(f);
const a=f.etapas[0].acoes;
if(a[0].tarefaTexto.destino!=='CONVERSA_DO_EVENTO') throw new Error('o salvar desfez a escolha: '+a[0].tarefaTexto.destino);
if(a[0].tarefaTexto.destinatarios.length) throw new Error('reencheu a lista: '+JSON.stringify(a[0].tarefaTexto.destinatarios));
if(a[1].tarefaTexto.destinatarios.length!==1) throw new Error('a heranca do topo parou de funcionar');
if(a[0].tarefaTexto.destino!=='CONVERSA_DO_EVENTO') throw new Error('a separacao dividiu a conversa do evento');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-800:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-600:])

    def test_a_conversa_do_evento_nao_e_dividida_pelo_topo_misto(self):
        html = EDITOR.read_text(encoding='utf-8')
        js = self.base() + '\n'.join(funcao_js(html, f) for f in
                                     ('normalizarJid', 'separarDestinatarios', 'destinosDoTopo', 'separarTarefas')) + """
const f={modoOrigem:'SELECIONADAS',origensPermitidas:['558197573129@s.whatsapp.net','120363012345678901@g.us'],
 etapas:[{id:'e',acoes:[{tipo:'TEXTO',conteudo:'oi',tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],categoria:'',citarMensagem:false}}]}]};
separarTarefas(f);
const a=f.etapas[0].acoes;
if(a.length!==1) throw new Error('a conversa do evento virou '+a.length+' tarefas');
if(a[0].tarefaTexto.destino!=='CONVERSA_DO_EVENTO') throw new Error('mudou para '+a[0].tarefaTexto.destino);
if(a[0].tarefaTexto.destinatarios.length) throw new Error('puxou o topo para dentro');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-600:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout)

    def test_a_tarefa_de_citacao_continua_no_topo(self):
        html = EDITOR.read_text(encoding='utf-8')
        js = self.base() + '\n'.join(funcao_js(html, f) for f in
                                     ('normalizarJid', 'separarDestinatarios', 'destinosDoTopo', 'separarTarefas')) + """
const f={modoOrigem:'SELECIONADAS',origensPermitidas:['558197573129@s.whatsapp.net'],
 etapas:[{id:'e',acoes:[{tipo:'TEXTO',conteudo:'oi',tarefaTexto:{destino:'USUARIOS',destinatarios:[],categoria:'',citarMensagem:true}}]}]};
separarTarefas(f);
const t=f.etapas[0].acoes[0].tarefaTexto;
if(t.destinatarios.length) throw new Error('citacao nao deveria herdar o topo aqui: '+JSON.stringify(t.destinatarios));
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-600:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout)


class CaixaDeTextoTest(unittest.TestCase):
    def test_a_caixa_de_texto_tres_vezes_mais_alta(self):
        css = EDITOR.read_text(encoding='utf-8')
        self.assertIn('textarea{min-height:29.16667rem;resize:vertical}', css,
                      'a caixa de texto voltou ao tamanho pequeno')
        self.assertIn('.var-painel{', css)

    def test_o_painel_entra_em_cada_campo_de_texto(self):
        html = EDITOR.read_text(encoding='utf-8')
        for rotulo in ('Texto da mensagem (até 1024 caracteres)',
                       'Texto da mensagem da lista (até 1024 caracteres)', 'Pergunta da enquete'):
            ancora = "caixaVariaveis(box,vincular(a,'conteudo',input(box,tr('" + rotulo + "')"
            with self.subTest(campo=rotulo[:34]):
                self.assertEqual(1, html.count(ancora), 'campo de texto sem painel de variaveis')
        i = html.index('caixaVariaveis(det,legenda)')
        self.assertLess(html.index("tr('Legenda')+' '+(ix+1)"), i, 'a legenda perdeu o painel')
        j = html.index('caixaVariaveis(box,campoLinkDesc)')
        self.assertLess(html.index("tr('Descrição do preview (opcional)')"), j, 'o link perdeu o painel')


if __name__ == '__main__':
    unittest.main()
