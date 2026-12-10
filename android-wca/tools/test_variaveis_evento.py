# -*- coding: utf-8 -*-
"""Variáveis do evento no texto das tarefas + a escolha "conversa que acionou" que sobrevive.

Duas partes, duas ferramentas:

- o motor de troca (VariaveisEvento.java) e compilado e EXECUTADO com o JDK, como os
  outros testes Java do projeto: nenhuma assercao e feita relendo texto-fonte;
- as funcoes do editor (inserirVariavel, caixaVariaveis, separarTarefas) sao extraidas
  do proprio HTML e rodadas no node, porque os dois defeitos desta historia nasceram de
  testar o modelo sem rodar o handler (1.1.65) e de amarrar o botao pelo rotulo do
  campo, que no campo principal da tarefa de texto e' dinamico (10/12, 13:43).
"""
import json
import pathlib
import re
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
CATALOGOS = RAIZ / 'android-wca/app/src/main/assets/idiomas'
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


def catalogos():
    out = {}
    for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
        out[idioma] = json.loads((CATALOGOS / ('%s.json' % idioma)).read_text(encoding='utf-8'))
    return out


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

    def test_o_caminho_de_envio_usa_o_motor(self):
        ger = (BASE / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        # o evento cru so' existe como [registro] dentro de processar() -- usar outro nome
        # foi o que quebrou a compilacao no CI (Unresolved reference: recebido).
        self.assertIn('registro?.optJSONObject("variaveis")', ger)
        self.assertIn('if (variaveisDoEvento == null) null else VariaveisEvento.Fonte', ger,
                      'sem evento a fonte precisa ser nula, nao vazia')
        self.assertIn('val enviada=VariaveisEvento.preencher(when {', ger,
                      'a tarefa enviada nao passa mais pelo motor de variaveis')
        self.assertIn('}, fonte)', ger)

    def test_o_cartao_do_flash_tambem_recebe_o_texto_trocado(self):
        ger = (BASE / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        i = ger.index('FlashEventos.mostrarDoEvento(')
        linha = ger[i:ger.index('\n', i)]
        self.assertIn('enviada.conteudo', linha, 'o Flash continuaria mostrando {name} cru: ' + linha[:90])


@unittest.skipUnless(TEM_NODE, 'node indisponivel neste ambiente')
class InsercaoTest(unittest.TestCase):
    PAINEL = ('inserirVariavel', 'registrarFocoTexto', 'dentroDe', 'alvoDoPainel', 'caixaVariaveis')

    def prelude(self):
        return '\n'.join([
            "const tr = (x) => String(x);",
            "function novoNo(tag,pai){const n={tag,get tagName(){return String(this.tag).toUpperCase()},"
            "parentNode:pai||null,children:[],dataset:{},hidden:false,type:'',value:'','_text':'',"
            "get textContent(){return this._text},set textContent(v){this._text=String(v)},"
            "set className(v){this._classe=v},get className(){return this._classe||''},"
            "append(...xs){for(const x of xs){if(x&&typeof x==='object'){x.parentNode=n;n.children.push(x)}}},"
            "setAttribute(k,v){this['_a'+k]=String(v)},getAttribute(k){return this['_a'+k]},"
            "focus(){this._foco=(this._foco||0)+1},"
            "querySelector(){const anda=(x)=>{for(const c of x.children){if(c.tag==='textarea'||c.tag==='input')return c;"
            "const d=anda(c);if(d)return d}return null};return anda(n)},querySelectorAll(){return[]}};return n}",
            "global.document={createElement:(tag)=>novoNo(tag,null),addEventListener:()=>{}};",
            "global.window = {abaAvulsa:false};",
            "function el(tag,texto,classe){const n=novoNo(tag,null);if(texto!==undefined)n.textContent=texto;"
            "if(classe)n.className=classe;return n}",
            "function campo(tag){const n=novoNo(tag||'textarea',null);n.selectionStart=0;n.selectionEnd=0;"
            "n.chamadas=0;n.oninput=function(){this.chamadas++};return n}",
        ])

    def script(self, *funcoes):
        html = EDITOR.read_text(encoding='utf-8')
        nomes = list(dict.fromkeys(list(funcoes) + list(self.PAINEL)))
        return (self.prelude() + '\nlet ultimoCampoTexto=null;\n'
                + '\n'.join(funcao_js(html, f) for f in nomes))

    def test_a_chave_entra_na_posicao_do_cursor(self):
        js = self.script() + """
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
        js = self.script().replace('abaAvulsa:false', 'abaAvulsa:true') + """
const VARIAVEIS_DO_EVENTO=[['name','Nome']];
const VARIAVEIS_CRUZADAS=['sender_name'];
const box=el('div');
caixaVariaveis(box,campo());
if(box.children.some(x=>x.className==='var-linha')) throw new Error('painel de variaveis na aba avulsa');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-600:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout)

    def test_um_painel_por_cartao_mira_o_campo_em_foco(self):
        js = self.script() + """
const VARIAVEIS_DO_EVENTO=[['name','Nome'],['number','Número'],['time','Hora']];
const VARIAVEIS_CRUZADAS=['sender_name','poll_response_vote'];
const box=el('div');
const msg=campo('textarea'),resp=campo('input');
box.append(msg,resp);
caixaVariaveis(box);
registrarFocoTexto(resp);                 // o usuario esta digitando na RESPOSTA
const linha=box.children.filter(x=>x.className==='var-linha');
if(linha.length!==1) throw new Error('painel por cartao: '+linha.length);
const painel=linha[0].children[1];
if(!painel.hidden) throw new Error('o painel deveria comecar fechado');
painel.children.filter(x=>x.className==='var-chip')[0].onclick();
if(resp.value!=='{name}') throw new Error('ignorou o campo em foco (resp='+resp.value+')');
if(msg.value!=='') throw new Error('escreveu no campo errado: '+msg.value);
if(msg.chamadas!==0||resp.chamadas!==1) throw new Error('o modelo nao foi avisado no campo certo');
if(resp._foco!==1) throw new Error('o campo nao recebeu o foco de volta');
// sem foco em nada, cai no primeiro campo de texto do cartao
const box2=el('div');const msg2=campo('textarea');box2.append(msg2);
ultimoCampoTexto=null;
caixaVariaveis(box2);
box2.children.filter(x=>x.className==='var-linha')[0].children[1]
   .children.filter(x=>x.className==='var-chip')[2].onclick();
if(msg2.value!=='{time}') throw new Error('sem foco: nada entrou no cartao ('+msg2.value+')');
// foco de OUTRO cartao nao e usado
const box3=el('div');const msg3=campo('textarea');box3.append(msg3);
ultimoCampoTexto=msg;                      // msg pertence a box, nao a box3
caixaVariaveis(box3);
box3.children.filter(x=>x.className==='var-linha')[0].children[1]
   .children.filter(x=>x.className==='var-chip')[0].onclick();
if(msg.value!=='') throw new Error('a variavel vazou para o cartao de outro campo');
if(resp.value!=='{name}') throw new Error('perdeu o campo em foco de outro cartao: '+resp.value);
if(msg3.value!=='{name}') throw new Error('nao usou o primeiro campo do proprio cartao');
// a lista tecnica entra no campo em foco do cartao
registrarFocoTexto(msg3);
const s=box3.children.filter(x=>x.className==='var-linha')[0].children[1]
   .children.filter(x=>x.tag==='select')[0];
s.value='poll_response_vote';s.onchange();
if(msg3.value!=='{name}{poll_response_vote}') throw new Error('lista tecnica: '+msg3.value);
if(s.value!=='') throw new Error('a lista nao foi reiniciada');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-600:])

    def test_o_painel_e_montado_uma_sozinha_por_cartao(self):
        js = self.script() + """
const VARIAVEIS_DO_EVENTO=[['name','Nome'],['time','Hora']];
const VARIAVEIS_CRUZADAS=['sender_name'];
const box=el('div');const c=campo();box.append(c);
caixaVariaveis(box,c);
caixaVariaveis(box,c);   // segundo render do mesmo cartao
if(box.children.filter(x=>x.className==='var-linha').length!==1) throw new Error('painel duplicado');
const painel=box.children.filter(x=>x.className==='var-linha')[0].children[1];
const chips=painel.children.filter(x=>x.className==='var-chip');
if(chips.length!==VARIAVEIS_DO_EVENTO.length) throw new Error('chips: '+chips.length);
if(chips[0].textContent!=='Nome') throw new Error('chip sem rotulo: '+chips[0].textContent);
if(chips[0].title!=='{name}') throw new Error('chip sem a chave no title: '+chips[0].title);
const selects=painel.children.filter(x=>x.tag==='select');
if(selects.length!==1) throw new Error('falta a lista das variaveis tecnicas');
if(selects[0].children.length!==VARIAVEIS_CRUZADAS.length+1) throw new Error('opcoes: '+selects[0].children.length);
if(selects[0].children[1].textContent!=='{sender_name}') throw new Error('opcao crua: '+selects[0].children[1].textContent);
// o botao abre e fecha o painel
const abrir=box.children.filter(x=>x.className==='var-linha')[0].children[0];
abrir.onclick();
if(painel.hidden) throw new Error('o botao nao abriu o painel');
abrir.onclick();
if(!painel.hidden) throw new Error('o botao nao fechou o painel');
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
        pares = re.findall(r"\['([a-z_]+)',tr\('([^']+)'\)\]", trecho)
        self.assertEqual(21, len(pares), 'chips com variavel: %d' % len(pares))
        dados = catalogos()
        for token, rotulo in pares:
            for idioma in dados:
                with self.subTest(token=token, idioma=idioma):
                    self.assertIn(rotulo, dados[idioma], '%s sem traducao' % rotulo[:30])
        tecnicas = re.findall(r"'([a-z0-9_]+)'", html[fim:fim + 4000])
        self.assertIn('sender_name', tecnicas)
        self.assertIn('poll_response_vote', tecnicas)
        self.assertGreater(len(tecnicas), 60, 'a lista tecnica encolheu')

    def test_a_frase_do_painel_esta_em_todos_os_idiomas(self):
        dados = catalogos()
        frase = ('A variável entra no campo onde você está digitando. O valor chega de quem '
                 'acionou o perfil; numa tarefa avulsa ou de horário, o texto é enviado como está.')
        self.assertIn("tr('%s')" % frase, EDITOR.read_text(encoding='utf-8'))
        for idioma, d in dados.items():
            with self.subTest(idioma=idioma):
                self.assertIn(frase, d)
                self.assertTrue(d[frase].strip())
        self.assertNotEqual(dados['en'][frase], frase)


class ConversaDoEventoPersisteTest(unittest.TestCase):
    """1.1.65 consertou o clique; o SALVAR desfazia a escolha (print 13:06)."""

    def base(self):
        return """
const tr=(x)=>String(x);
const window={abaAvulsa:false};
"""

    def separe(self):
        html = EDITOR.read_text(encoding='utf-8')
        return self.base() + '\n'.join(funcao_js(html, f) for f in
                                       ('normalizarJid', 'separarDestinatarios', 'destinosDoTopo', 'separarTarefas'))

    def test_o_salvar_nao_desfaz_a_conversa_do_evento(self):
        js = self.separe() + """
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
        js = self.separe() + """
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
        js = self.separe() + """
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
    """10/12, 13:43: "as caixas continuam do mesmo tamanho".

    A regra que dava 40px de alvo de toque a todo controle
    (button,input,select,textarea{min-height:2.777778rem}) vinha DEPOIS de
    textarea{min-height:29.16667rem}, tinha a MESMA especificidade e portanto VENCIA.
    Procurar a string no arquivo nao vê isso -- o que vale e' a cascata, entao aqui a
    cascata e' resolvida de verdade (especificidade do ultimo composto + ordem).
    """

    def regras(self, alvo, com_classe=False):
        """min-height que valem para um <alvo>, na ordem em que a cascata decide.

        com_classe=False olha so' regras que pegam QUALQUER elemento daquele tipo (so'
        nomes de tag) -- e' o textarea de uma tarefa. com_classe=True aceita as
        qualificadas por contexto (.image-preview-card textarea), que so' valeram se o
        antepassado existir.
        """
        css = '\n'.join(re.findall(r'<style[^>]*>(.*?)</style>', EDITOR.read_text(encoding='utf-8'), re.S))
        css = re.sub(r'/\*.*?\*/', '', css, flags=re.S)
        out = []
        for ordem, (seletor, corpo) in enumerate(re.findall(r'([^{}]+)\{([^{}]*)\}', css)):
            d = re.search(r'(?<![-\w])min-height\s*:\s*([^;}]+)', corpo)
            if not d:
                continue
            for composto in seletor.split(','):
                partes = composto.strip().split()
                if not partes or partes[-1] != alvo:
                    continue
                if any(c in composto for c in '#.[]:*+>~') and not com_classe:
                    continue
                if com_classe and not any(c in composto for c in '#.[]:'):
                    continue
                esp = (composto.count('#'), composto.count('.') + composto.count('[') +
                       composto.count(':') - composto.count('::') + sum(x.count('.') for x in partes))
                out.append((esp, ordem, d.group(1).strip(), composto.strip()))
        return out

    def vencedora(self, alvo, com_classe=False):
        c = self.regras(alvo, com_classe)
        self.assertTrue(c, 'nenhuma regra de min-height para <%s>' % alvo)
        return max(c, key=lambda x: (x[0], x[1]))

    def test_a_cascata_deixa_a_caixa_tres_vezes_mais_alta(self):
        valor = self.vencedora('textarea')
        self.assertEqual('29.16667rem', valor[2],
                         'amassou a caixa de texto de novo: ' + ' <- '.join(x[3] for x in self.regras('textarea')))
        # o alvo de toque dos outros controles continua de pe
        self.assertEqual('2.777778rem', self.vencedora('input')[2])
        self.assertEqual('2.777778rem', self.vencedora('button')[2])
        # e a legenda dentro do cartao de midia nao incha: ali ganha a regra qualificada
        self.assertEqual('5rem', self.vencedora('textarea', True)[2])

    def test_a_caixa_de_texto_tres_vezes_mais_alta(self):
        css = EDITOR.read_text(encoding='utf-8')
        self.assertIn('textarea{min-height:29.16667rem;resize:vertical}', css,
                      'a caixa de texto voltou ao tamanho pequeno')
        self.assertIn('.var-painel{', css)

    def test_o_campo_Mensagem_do_cartao_de_texto_fica_sob_o_painel(self):
        """10/12, 13:43: o botao nao aparecia.

        O campo principal da tarefa de texto tem rotulo DINAMICO --
        tr(a.tipo==='STATUS_TEXTO'?...:'Mensagem') -- entao amarrar o painel pelo rotulo
        nunca pegaria nele. O painel passou a ser do CARTAO, o que cobre mensagem,
        legenda, pergunta e respostas da enquete de uma vez.
        """
        html = EDITOR.read_text(encoding='utf-8')
        campo = ("tr(a.tipo==='STATUS_TEXTO'?\"Texto do status\":a.tipo==='RESPONDER_STATUS'?"
                 "\"Resposta ao status\":'Mensagem')")
        self.assertIn(campo, html, 'o campo de mensagem mudou de novo; o painel precisa cobri-lo')
        i = html.index(campo)
        j = html.index('caixaVariaveis(box);')
        self.assertLess(i, j, 'o painel do cartao precisa vir depois dos campos do cartao')
        self.assertLess(j, html.index("if(n>0){const sobeTarefa=button(tr('SUBIR')"),
                        'o painel entrou depois dos botoes do cartao')
        self.assertEqual(1, html.count('caixaVariaveis(box)'), 'mais de um painel por cartao duplica o botao')
        self.assertEqual(0, html.count('caixaVariaveis(box,vincular'),
                        'cabo por rotulo volta a perder campo de rotulo dinamico')


if __name__ == '__main__':
    unittest.main()
