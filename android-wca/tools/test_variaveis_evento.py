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
from extrair_js import funcao as funcao_js, lista as lista_js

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


def estado_variaveis(html):
    """As declaracoes de estado da aba MINHAS VARIÁVEIS, lidas DO ARQUIVO. A tabela vem pela
    mesma `lista` do extrair_js que ja traz VARIAVEIS_*: varrer linha a linha nao serve, a
    declaracao pula de linha e o script nascia cortado no meio."""
    saida = [lista_js(html, 'VARIAVEIS_ESPECIAIS')]
    for nome in ('VAR_PROPRIAS', 'VAR_NOME_MAX'):
        m = re.search(r'^\s*const %s *=.*;$' % nome, html, re.M)
        if not m:
            raise AssertionError('o estado %s nao e mais uma constante de uma linha' % nome)
        saida.append(m.group(0).strip())
    return '\n'.join(saida)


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
        # 1.1.95: a passada leva tambem a fonte das variaveis criadas; sem ela o motor troca o
        # aviso e ignora quem a pessoa criou na janela.
        self.assertIn('}, fonte, proprias)', ger)
        self.assertIn('val proprias = VariaveisDoAparelho.fonte(c, fonte)', ger,
                      'a fonte das criadas nao e' ' montada antes do laco de tarefas')

    def test_o_cartao_do_flash_tambem_recebe_o_texto_trocado(self):
        ger = (BASE / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        i = ger.index('FlashEventos.mostrarDoEvento(')
        linha = ger[i:ger.index('\n', i)]
        self.assertIn('enviada.conteudo', linha, 'o Flash continuaria mostrando {name} cru: ' + linha[:90])


@unittest.skipUnless(TEM_NODE, 'node indisponivel neste ambiente')
class InsercaoTest(unittest.TestCase):
    # 1.1.95: a janela ganhou a aba MINHAS VARIÁVEIS. O estado, as constantes e as funcoes
    # dessa aba vao para o arpao lidos DO ARQUIVO (prelude/estado), nao reescritos aqui: foi
    # assim que a 1.1.93 deixou passar um marcador que ninguem lia.
    PAINEL = ('inserirVariavel', 'registrarFocoTexto', 'dentroDe', 'alvoDoPainel',
              'grupoDaVariavel', 'rotuloDaVariavel', 'abrirJanelaVariaveis', 'caixaVariaveis',
              'inserirNoCampo', 'ponteVariaveis', 'nomeDeVariavel', 'reservadoDeEvento',
              'motivoDaVariavel', 'varPropriasLer', 'varPropriasGravar',
              # 16/12: a janela passou a olhar o perfil antes de montar grupo.
              'gatilhosDoPerfil', 'perfilTemAviso', 'perfilSoAviso')

    def prelude(self):
        return '\n'.join([
            "const tr = (x) => String(x);",
            "function novoNo(tag,pai){const n={tag,get tagName(){return String(this.tag).toUpperCase()},"
            "parentNode:pai||null,children:[],dataset:{},hidden:false,type:'',value:'','_text':'',"
            "get textContent(){return this._text},set textContent(v){this._text=String(v)},"
            "set className(v){this._classe=v},get className(){return this._classe||''},"
            "append(...xs){for(const x of xs){if(x&&typeof x==='object'){x.parentNode=n;n.children.push(x)}}},"
            "insertBefore(filho,antes){if(!antes)return n.append(filho);const i=n.children.indexOf(antes);"
            "if(i<0)return n.append(filho);filho.parentNode=n;n.children.splice(i,0,filho);return filho},"
            "remove(){if(!n.parentNode)return;const p=n.parentNode,i=p.children.indexOf(n);"
            "if(i>=0)p.children.splice(i,1);n.parentNode=null},"
            "get isConnected(){let x=n;while(x){if(x.tag==='body')return true;x=x.parentNode}return false},"
            "setAttribute(k,v){this['_a'+k]=String(v)},getAttribute(k){return this['_a'+k]},"
            "focus(){this._foco=(this._foco||0)+1},"
            "querySelector(){const anda=(x)=>{for(const c of x.children){if(c.tag==='textarea'||c.tag==='input')return c;"
            "const d=anda(c);if(d)return d}return null};return anda(n)},querySelectorAll(){return[]}};return n}",
            "global.document=(function(){const corpo=novoNo('body',null);return {createElement:(tag)=>novoNo(tag,null),"
            "body:corpo,querySelector:(se)=>se==='.var-overlay'?(corpo.children.find(x=>x.className==='var-overlay')||null):null,"
            "querySelectorAll:()=>[],addEventListener:()=>{},removeEventListener:()=>{}};})();",
            "global.setTimeout=()=>0;global.window=global.window||{abaAvulsa:false};",
            # 1.1.95: o corpo da janela passou a ter um painel por aba; quem mede a lista do
            # aviso desce ate' o painel antes de contar secao. Os tres ajudantes abaixo fazem a
            # descida no DOM falso, entao nenhum caso precisa repetir o caminho na mão.
            "function painelVar(dlg,id){const corpo=dlg.children.filter(x=>x.className==='var-corpo')[0];"
            "return corpo.children.filter(p=>p.dataset&&p.dataset.varPainel===id)[0]}",
            "function secoesVar(dlg){return painelVar(dlg,'evento').children.filter(x=>x.className==='var-grupos')[0].children}",
            "function abasVar(dlg){const g=dlg.children.filter(x=>x.className==='var-abas')[0];return g.children}",
            "function icone(){return el('span')}",
            "function button(texto,fn,classe){const b=el('button',texto,classe);if(fn)b.onclick=fn;return b}",
            "function encaixarJanelas(){}",
            "function animarEntrada(){}",
            "function fecharJanela(no){if(no&&no.parentNode){const i=no.parentNode.children.indexOf(no);"
            "if(i>=0)no.parentNode.children.splice(i,1);no.parentNode=null}}",
            "global.window = {abaAvulsa:false};",
            "function el(tag,texto,classe){const n=novoNo(tag,null);if(texto!==undefined)n.textContent=texto;"
            "if(classe)n.className=classe;return n}",
            "function campo(tag){const n=novoNo(tag||'textarea',null);n.selectionStart=0;n.selectionEnd=0;"
            "n.chamadas=0;n.oninput=function(){this.chamadas++};return n}",
        ])

    def script(self, *funcoes):
        html = EDITOR.read_text(encoding='utf-8')
        nomes = list(dict.fromkeys(list(funcoes) + list(self.PAINEL)))
        return (self.prelude() + self.tabela(html) + '\n' + estado_variaveis(html)
                + '\nlet ultimoCampoTexto=null;\n'
                + '\n'.join(funcao_js(html, f) for f in nomes))

    @staticmethod
    def tabela(html):
        """A tabela real de prefixos, do arquivo. Agrupar e' decisao do produto: os
        testes usam a mesma tabela que roda no celular, nao uma copia."""
        i = html.index('const VARIAVEIS_GRUPOS_DE_APELIDO=[')
        j = html.index('const VARIAVEIS_AFIXOS=[')
        return html[i:html.index(']];', j) + 3] + '\n'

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

    def test_a_aba_avulsa_oferece_so_o_texto_da_pessoa(self):
        # 1.1.95: antes o botao nao existia na aba ENVIOS. Agora ele existe -- e cria e insere
        # variaveis proprias -- mas a janela nao oferece nenhuma variavel do evento, porque na
        # aba nao ha aviso acionando. (A pagina de verdade e' medida em tools/test_variaveis_proprias_dom.cjs.)
        js = self.script().replace('abaAvulsa:false', 'abaAvulsa:true') + """
const VARIAVEIS_DO_EVENTO=[['name','Nome']];
const VARIAVEIS_CRUZADAS=['sender_name'];
const box=el('div');
caixaVariaveis(box,campo());
const linha=box.children.filter(x=>x.className==='var-linha')[0];
if(!linha) throw new Error('sumiu o botao de variaveis da aba ENVIOS');
const abrir=linha.children.filter(x=>x.className==='var-botao')[0];
if(!abrir) throw new Error('a linha da aba ENVIOS nao tem botao: '+linha.children.map(x=>x.className));
abrir.onclick();
const dlg=document.body.children.filter(x=>x.className==='var-overlay')[0].children[0];
if(abasVar(dlg).length!==1) throw new Error('a aba ENVIOS ofereceu variavel do evento: '+abasVar(dlg).length);
if(!painelVar(dlg,'evento').hidden) throw new Error('o painel do evento entrou na aba ENVIOS');
if(painelVar(dlg,'minhas').hidden) throw new Error('a aba ENVIOS nao abriu na lista propria');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-600:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout)

    def test_o_botao_fica_logo_acima_da_caixa(self):
        """10/12, 14:07: "deveria ter um local mais proximo da caixa de texto, poderia ser
        no canto superior direito da caixa"."""
        js = self.script() + """
const VARIAVEIS_DO_EVENTO=[['name','Nome','quem']];
const VARIAVEIS_GRUPOS=[['quem','Quem enviou']];
const VARIAVEIS_CRUZADAS=['sender_name'];
const box=el('div');
const rotulo=el('label','Mensagem');const msg=campo('textarea');box.append(rotulo,msg);
caixaVariaveis(box);
const ix=box.children.indexOf(msg);
if(ix<1) throw new Error('a caixa nao esta no cartao');
const linha=box.children[ix-1];
if(linha.className!=='var-linha') throw new Error('a linha que cola na caixa nao e o botao: '+
  box.children.map(x=>x.tag+'.'+x.className).join(' '));
if(linha.children.length!==2) throw new Error('a linha nao e dica + botao: '+
  linha.children.map(x=>x.tag+'.'+x.className).join(' '));
const botao=linha.children.filter(x=>x.className==='var-botao')[0];
const dica=linha.children.filter(x=>x.className==='var-dica')[0];
if(!botao) throw new Error('sumiu o botao da linha');
if(!dica) throw new Error('sumiu a dica que da ar ao botao (10/12, 15:46)');
if(dica.textContent!=='Toque para inserir no texto') throw new Error('dica: '+dica.textContent);
if(botao.textContent!=='VARIÁVEIS { }') throw new Error('rotulo: '+botao.textContent);
if(botao.getAttribute('aria-haspopup')!=='dialog') throw new Error('o botao nao declara a janela');
caixaVariaveis(box);
if(box.children.filter(x=>x.className==='var-linha').length!==1) throw new Error('botao duplicado no cartao');
if(box.children[box.children.indexOf(msg)-1].className!=='var-linha') throw new Error('o segundo render moveu o botao');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-700:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-500:])

    def test_a_janela_traz_tudo_agrupado_e_a_busca_filtra(self):
        js = self.script() + """
const VARIAVEIS_DO_EVENTO=[['name','Nome de quem enviou','quem'],['time','Hora do evento','tempo']];
const VARIAVEIS_GRUPOS=[['quem','Quem enviou'],['mensagem','A mensagem'],['tempo','Data e hora'],['conversa','Conversa e grupo'],['midia','Midia recebida'],['interacao','Enquete, botoes e lista'],['chamada','Chamada'],['perfil','Perfil e dispositivo'],['outras','Outras']];
const VARIAVEIS_CRUZADAS=['sender_name','call_sender_number','poll_question_text'];
const box=el('div');const msg=campo('textarea');box.append(msg);
caixaVariaveis(box);
box.children[0].children.filter(x=>x.className==='var-botao')[0].onclick();
const fundo=document.body.children.filter(x=>x.className==='var-overlay')[0];
if(!fundo) throw new Error('o botao nao abriu janela nenhuma');
const dlg=fundo.children[0];
const dlg0=dlg;
if(dlg.className!=='var-dialog') throw new Error('classe da janela: '+dlg.className);
if(dlg.getAttribute('role')!=='dialog'||dlg.getAttribute('aria-modal')!=='true') throw new Error('janela sem a11y');
const grupos=secoesVar(dlg);
if(grupos.length!==VARIAVEIS_GRUPOS.length) throw new Error('secoes: '+grupos.length);
if(!grupos.every(g=>g.children.length===2&&g.children[0].tag==='h3'&&g.children[1].className==='var-grade'))
  throw new Error('secao sem titulo+grade');
const titulos=grupos.map(g=>g.children[0].textContent);
if(titulos[0]!=='Quem enviou') throw new Error('titulos: '+titulos);
const itens=[];grupos.forEach(g=>g.children[1].children.forEach(x=>itens.push(x)));
if(itens.length!==VARIAVEIS_DO_EVENTO.length+VARIAVEIS_CRUZADAS.length) throw new Error('itens: '+itens.length);
if(itens[0].children[0].textContent!=='Nome de quem enviou') throw new Error('nome amigavel perdido');
if(itens[0].children[1].textContent!=='{name}') throw new Error('a chave nao aparece: '+itens[0].children[1].textContent);
// cada nome tecnico cai no grupo do prefixo
const achado=n=>grupos.filter(g=>g.children[1].children.some(x=>x.children[1].textContent==='{'+n+'}'))[0];
if(achado('call_sender_number').children[0].textContent!=='Chamada') throw new Error('call_* fora de Chamada');
if(achado('poll_question_text').children[0].textContent!=='Enquete, botoes e lista') throw new Error('poll_* fora de enquete');
// a busca esconde o que nao combina e some com as secoes vazias
const busca=dlg.children.filter(x=>x.tag==='input')[0];
busca.value='call';busca.oninput();
const visiveis=itens.filter(x=>!x.hidden).map(x=>x.children[1].textContent);
if(visiveis.length!==1||visiveis[0]!=='{call_sender_number}') throw new Error('busca call: '+visiveis);
if(grupos.filter(g=>!g.hidden).length!==1) throw new Error('secoes vazias continuam visiveis: '+
  grupos.filter(g=>!g.hidden).map(g=>g.children[0].textContent));
const vazia=painelVar(dlg0,'evento').children.filter(x=>x.className==='var-vazio')[0];
if(!vazia.hidden) throw new Error('o aviso de nada-achado apareceu com resultado');
busca.value='zzzz';busca.oninput();
if(vazia.hidden) throw new Error('a busca vazia nao mostrou o aviso');
busca.value='sender name';busca.oninput();
if(!itens.filter(x=>!x.hidden).some(x=>x.children[1].textContent==='{sender_name}'))
  throw new Error('digitar o nome com espaco nao achou a tecnica');
busca.value='';busca.oninput();
if(itens.some(x=>x.hidden)) throw new Error('limpar a busca nao devolveu a lista');
// em 10/12, 16:30 o usuario procurou onde sai o nome de quem enviou e nao achou: {name}
// existia na lista, muda. Cada cartao mostra as outras maneiras de escrever a mesma coisa.
const alias=itens[0].children.filter(x=>x.className==='var-alias')[0];
if(!alias) throw new Error('o cartao de {name} nao mostrou os apelidos');
['sender_name','nome','sender','autor','contato'].forEach(a=>{
  if(alias.textContent.indexOf(a)<0) throw new Error('apelido sumido: '+a)});
if(alias.textContent.indexOf('(name)')>=0) throw new Error('o cartao se autocitou nos apelidos');
busca.value='contato';busca.oninput();
const porApelido=itens.filter(x=>!x.hidden).map(x=>x.children[1].textContent);
if(porApelido.indexOf('{name}')<0) throw new Error('buscar "contato" nao achou {name}: '+porApelido);
busca.value='nome de quem';busca.oninput();
if(!itens.filter(x=>!x.hidden).length) throw new Error('buscar pelo rotulo amigavel nao achou nada');
busca.value='';busca.oninput();
if(itens.some(x=>x.hidden)) throw new Error('limpar nao devolveu a lista depois dos apelidos');
// abrir de novo nao empilha uma segunda janela
box.children[0].children.filter(x=>x.className==='var-botao')[0].onclick();
if(document.body.children.filter(x=>x.className==='var-overlay').length!==1) throw new Error('janelas empilhadas');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-700:])

    def test_a_janela_escreve_no_campo_em_foco_do_cartao(self):
        js = self.script() + """
const VARIAVEIS_DO_EVENTO=[['name','Nome','quem'],['time','Hora','tempo']];
const VARIAVEIS_GRUPOS=[['quem','Quem'],['mensagem','Mensagem'],['tempo','Tempo'],['conversa','Conversa'],['midia','Midia'],['interacao','Interacao'],['chamada','Chamada'],['perfil','Perfil'],['outras','Outras']];
const VARIAVEIS_CRUZADAS=['sender_name'];
const box=el('div');
const msg=campo('textarea'),resp=campo('input');
msg.value='oi ';msg.selectionStart=msg.selectionEnd=3;
box.append(msg,resp);
caixaVariaveis(box);
registrarFocoTexto(msg);
box.children[0].children.filter(x=>x.className==='var-botao')[0].onclick();
const dlg=document.body.children.filter(x=>x.className==='var-overlay')[0].children[0];
const itens=[];secoesVar(dlg).forEach(g=>g.children[1].children.forEach(x=>itens.push(x)));
itens[0].onclick();                     // {name}
if(msg.value!=='oi {name}') throw new Error('nao escreveu no campo em foco: '+msg.value);
if(msg.selectionStart!==9) throw new Error('cursor em '+msg.selectionStart);
itens.filter(x=>x.children[1].textContent==='{time}')[0].onclick();
if(msg.value!=='oi {name}{time}') throw new Error('segunda variavel: '+msg.value);
const conta=dlg.children.filter(x=>String(x.className).split(' ').indexOf('var-rodape')>=0)[0].children[0];
if(conta.textContent.indexOf('2')<0) throw new Error('o contador nao acompanhou: '+conta.textContent);
// sem foco em nada, o primeiro campo do cartao recebe
const box2=el('div');const msg2=campo('textarea');box2.append(msg2);
ultimoCampoTexto=null;
caixaVariaveis(box2);
fecharJanela(document.body.children.filter(x=>x.className==='var-overlay')[0]);
box2.children[0].children.filter(x=>x.className==='var-botao')[0].onclick();
const dlg2=document.body.children.filter(x=>x.className==='var-overlay')[0].children[0];
const it2=[];secoesVar(dlg2).forEach(g=>g.children[1].children.forEach(x=>it2.push(x)));
it2[0].onclick();
if(msg2.value!=='{name}') throw new Error('sem foco: nada entrou no cartao ('+msg2.value+')');
// o X fecha, e o foco volta para o campo
const x=dlg2.children.filter(k=>k.className==='var-head')[0].children[1];
x.onclick();
if(document.body.children.some(k=>k.className==='var-overlay')) throw new Error('o X nao fechou a janela');
if(msg2._foco<1) throw new Error('o foco nao voltou para o campo');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-700:])

    def test_todos_os_rotulos_da_janela_sao_traduziveis(self):
        html = EDITOR.read_text(encoding='utf-8')
        for f in ('grupoDaVariavel', 'abrirJanelaVariaveis', 'caixaVariaveis'):
            funcao_js(html, f)
        inicio = html.index('const VARIAVEIS_DO_EVENTO=[')
        fim = html.index('const VARIAVEIS_CRUZADAS=')
        trecho = html[inicio:fim]
        pares = re.findall(r"\['([a-z_]+)',tr\('([^']+)'\),'([a-z]+)'\]", trecho)
        # 16/12: as dez variaveis do aviso entraram na janela (o grupo so aparece num
        # perfil com gatilho de notificacao, mas o rotulo tem de estar traduzido igual).
        # {notif_grupo} e a decima primeira: com ela a pessoa ve que o aviso era resumo.
        # 16/12, 18:43: {notif_nao_lidas} e a decima segunda, o contador que saía no título.
        self.assertEqual(33, len(pares), 'nomes amigaveis: %d' % len(pares))
        grupos = re.findall(r"\['([a-z]+)',tr\('([^']+)'\)\]", trecho)
        self.assertEqual(10, len(grupos), 'secoes da janela: %d' % len(grupos))
        declarados = {g[0] for g in grupos}
        for token, rotulo, grupo in pares:
            self.assertIn(grupo, declarados, '%s aponta para secao inexistente' % token)
        dados = catalogos()
        for _, rotulo, _ in pares:
            for idioma in dados:
                with self.subTest(rotulo=rotulo[:24], idioma=idioma):
                    self.assertIn(rotulo, dados[idioma])
        for _, titulo in grupos:
            for idioma in dados:
                with self.subTest(secao=titulo, idioma=idioma):
                    self.assertIn(titulo, dados[idioma])
        # nenhuma variavel tecnica fica sem secao
        vetor = html[fim:html.index(']', fim)]
        tecnico = re.findall(r"'([a-z0-9_]+)'", vetor)
        self.assertEqual(93, len(tecnico), 'a lista tecnica mudou de tamanho: %d' % len(tecnico))
        self.assertEqual(len(set(tecnico)), len(tecnico), 'nome tecnico repetido na lista')
        declarados = {g[0] for g in grupos}
        js = self.script() + '''
const VARIAVEIS_DO_EVENTO=%s;
const VARIAVEIS_GRUPOS=%s;
const VARIAVEIS_CRUZADAS=%s;
const fora=[],contagem={};
VARIAVEIS_CRUZADAS.forEach(function(n){const g=grupoDaVariavel(n);contagem[g]=(contagem[g]||0)+1;});
const declarados=%s;
declarados.forEach(function(g){if(!(g in contagem))contagem[g]=0});
Object.keys(contagem).forEach(function(g){if(declarados.indexOf(g)<0)fora.push(g)});
if(fora.length) throw new Error('sem secao declarada: '+fora.join(', '));
if((contagem.outras||0)>4) throw new Error('caiu demais em Outras: '+JSON.stringify(contagem));
console.log(JSON.stringify(contagem));''' % (json.dumps([[a, b, c] for a, b, c in pares], ensure_ascii=False),
                                             json.dumps([[g, ''] for g, _ in grupos]),
                                             json.dumps(tecnico), json.dumps(sorted(declarados)))
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-500:])
        self.assertIn('quem', r.stdout)
        self.assertIn('chamada', r.stdout)
        self.assertIn('interacao', r.stdout)
        self.assertIn('sender_name', tecnico)
        self.assertIn('poll_response_vote', tecnico)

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


class CartaoDoFlashTest(unittest.TestCase):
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
        # o vinculo e' o que amarra o campo ao rascunho: sem ele a caixa mostra o valor de
        # antes de a pessoa digitar e o erro de validacao nao cai nela.
        self.assertIn("vincular(a,'flashTitulo',campoTitulo);", bloco, 'o campo do titulo nao foi vinculado')
        self.assertIn("vincular(a,'flashTexto',campoTexto);", bloco, 'o campo do texto nao foi vinculado')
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
        java = (BASE / "VariaveisEvento.java").read_text(encoding='utf-8')
        for campo in ('flashTitulo', 'flashTexto'):
            self.assertIn('String %s = trocar(a.%s, fonte, proprias);' % (campo, campo), java,
                          '%s nao passa pelo trocacao: a variavel sairia literal no cartao' % campo)
            self.assertIn('!java.util.Objects.equals(%s, a.%s)' % (campo, campo), java,
                          '%s nao conta na "mexeu": a tarefa sairia do cache sem trocar nada' % campo)
            self.assertIn('saida.%s = %s;' % (campo, campo), java,
                          '%s nao e copiado na acao: o Android veria texto vazio' % campo)
        motor = (BASE / "MotorFluxo.java").read_text(encoding='utf-8')
        self.assertIn('public String flashTitulo = "", flashTexto = "";', motor,
                      'o campo nao existe na acao (35 chamadas ao construtor: e atribuido depois)')

    def test_o_leitor_de_fluxos_le_os_campos_do_flash(self):
        leitor = (BASE / "LeitorFluxos.kt").read_text(encoding='utf-8')
        self.assertIn('fun aplicarFlash(', leitor, 'a leitura do flash sumiu')
        self.assertIn('o.optString("flashTitulo", "").take(120)', leitor,
                      'o titulo lido nao bate com o limite da tela')
        self.assertIn('o.optString("flashTexto", "").take(2000)', leitor,
                      'o texto lido nao bate com o limite da tela')
        inicio = leitor.index('fun lerComCache(')
        corpo = leitor[inicio:inicio + 9000]
        self.assertIn('aplicarFlash(acoes[acoes.size - 1], copia)', corpo,
                      'a acao lida do perfil nao recebe o texto livre: o cartao sairia automatico')

    def test_o_perfil_leva_os_campos_para_o_cartao(self):
        gerente = (BASE / "GerenciadorFluxos.kt").read_text(encoding='utf-8')
        self.assertIn('preenchida.flashTitulo, preenchida.flashTexto', gerente,
                      'a ocorrencia mostra o cartao sem o texto do perfil')
        self.assertIn('enviada.flashTitulo,enviada.flashTexto', gerente,
                      'o caminho de mensagem mostra o cartao sem o texto do perfil')

    def test_o_cartao_mostra_o_que_a_pessoa_escreveu(self):
        flash = (BASE.parent / "flash/FlashEventos.kt").read_text(encoding='utf-8')
        for chamada, marca in (('fun montar(', 'tituloLivre'), ('fun montarDoAviso(', 'tituloLivre'),
                               ('fun mostrarDoAviso(', 'flashTitulo')):
            i = flash.index(chamada)
            self.assertIn(marca, flash[i:i + 1400], '%s nao recebe o texto livre' % chamada)
        self.assertEqual(flash.count('linhas = if (corpo.isEmpty()) linhas else listOf("" to corpo)'), 2,
                         'o texto livre nao substitui a lista de campos nos dois caminhos (evento e aviso)')
        self.assertIn('tituloLivre.trim().ifBlank {', flash,
                      'sem titulo escrito o cartao perderia o titulo automatico')
        # linha sem rotulo nao pode virar ": meu texto" em lugar nenhum
        self.assertNotIn('cartao.linhas.joinToString("\n") { "${it.first}: ${it.second}" }', flash,
                         'o texto copiado ainda prefixa o rotulo vazio')
        for arquivo in ('flash/JanelaFlash.kt', 'MainActivity.kt'):
            desenho = (BASE.parent / arquivo).read_text(encoding='utf-8')
            self.assertIn('if (rotulo.isEmpty()) valor else', desenho,
                          '%s desenha ": texto" quando o rotulo esta em branco' % arquivo)

    def test_a_hora_do_aviso_e_legivel(self):
        app = (BASE / "NotificacoesApp.kt").read_text(encoding='utf-8')
        self.assertIn('"notif_hora" to "hora"', app,
                      '{notif_hora} ainda aponta para o carimbo em milissegundos')
        for campo in ('"hora"', '"data"', '"data_hora"'):
            self.assertIn(campo, app.split('val CAMPOS')[1].split('\n')[0] + app,
                          'falta o campo %s no contrato dos campos' % campo)
        self.assertIn('java.text.SimpleDateFormat(molde', app, 'o carimbo nao e convertido em texto')
        for molde in ('"HH:mm:ss"', '"dd/MM/yyyy"', '"dd/MM/yyyy HH:mm:ss"'):
            self.assertIn(molde, app, 'falta o formato %s' % molde)
        for nome in ('"notif_data"', '"notif_data_hora"', '"notif_pacote"', '"notif_linhas"',
                     '"notif_nao_lidas"'):
            self.assertIn(nome, app, '%s nao foi exposto ao trocacao' % nome)

    def test_as_variaveis_do_aviso_aparecem_na_janela(self):
        self.assertIn('const VARIAVEIS_DO_AVISO=[', self.html, 'a tabela de variaveis do aviso sumiu')
        for nome in ('notif_app', 'notif_pacote', 'notif_titulo', 'notif_texto', 'notif_sub',
                     'notif_linhas', 'notif_categoria', 'notif_grupo', 'notif_hora', 'notif_data',
                     'notif_data_hora', 'notif_nao_lidas'):
            self.assertIn("['%s'," % nome, self.html, '%s nao esta na janela de variaveis' % nome)
        self.assertIn("['aviso',tr('O aviso que chegou')]", self.html, 'o grupo do aviso nao esta na ordem dos grupos')
        # 16/12, 16:45, print do cartao: "essas informacoes aqui nao sao necesarias na tela, so' na
        # guia". A lista deixou de ser nota do formulario -- fica na janela VARIÁVEIS e na guia.
        self.assertNotIn('{notif_pacote}', self.html, 'a lista de variaveis voltou para a tela do gatilho')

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

    def test_o_alvo_do_painel_so_e_campo_de_texto(self):
        alvo = funcao_js(self.html, 'alvoDoPainel')
        self.assertIn("'textarea,input[type=text],input:not([type]):not([type=search])'", alvo,
                      'o alvo do painel voltou a ser um seletor por exclusao: pega radio, color e numero')
        for proibido in ('[type=radio]', '[type=number]', '[type=color]', '[type=file]'):
            self.assertNotIn(proibido, alvo, 'o seletor ainda cita %s por exclusao' % proibido)
        # 10/12, 19:13: a busca da propria janela de variaveis e' um input dentro do painel;
        # sem o :not([type=search]) ela virava o alvo e {name} era escrito na busca.
        self.assertIn('[type=search]', alvo, 'a caixa de busca voltou a poder ser o alvo do painel')

    def test_caixaVariaveis_nao_desenha_linha_sem_alvo(self):
        corpo = funcao_js(self.html, 'caixaVariaveis')
        self.assertIn("if(!primeiro)return ''", corpo,
                      'sem alvo a linha era anexada no fim do cartao (botao solto)')
        self.assertIn("parent.dataset.semVariaveis", corpo, 'a marca do cartao nao e consultada')

    def test_nenhum_botao_no_cartao_marcado(self):
        from test_layout_variaveis import BRUTO  # mesma fonte de CSS/JS
        js = (InsercaoTest.prelude(self) + '\n' + funcao_js(self.html, 'caixaVariaveis') + '\n'
              + funcao_js(self.html, 'alvoDoPainel') + '\n' + funcao_js(self.html, 'dentroDe') + '\n'
              + "let ultimoCampoTexto=null;\n" + """
const caixa=el('div');caixa.dataset.semVariaveis='1';caixa.append(campo('input'));
if(caixaVariaveis(caixa)!=='') throw new Error('painel num cartao marcado como sem variaveis');
if(caixa.children.filter(x=>x.className==='var-linha').length) throw new Error('a linha entrou mesmo assim');
const mudo=el('div');mudo.append(el('p','so texto'));
if(caixaVariaveis(mudo)!=='') throw new Error('painel sem alvo de texto');
if(mudo.children.filter(x=>x.className==='var-linha').length) throw new Error('botao solto num cartao sem caixa de texto');
const comTexto=el('div');comTexto.append(campo('textarea'));
caixaVariaveis(comTexto);
if(!comTexto.children.filter(x=>x.className==='var-linha').length) throw new Error('cartao com caixa de texto ficou sem painel');
console.log('ok');""")
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-700:])


class VoltarJanelaTest(unittest.TestCase):
    """O voltar do Android fecha a janela que esta por cima, nao a tela inteira.

    Em 10/12, 16:22 a janela de variaveis nem era olhada pelo voltarEditor(): ela continuava
    aberta na cara do usuario enquanto o editar perfil ja' tinha sido descartado. E a ordem
    importa: um overlay por cima de outro tem de sair primeiro.
    """

    prelude = InsercaoTest.prelude
    script = InsercaoTest.script
    tabela = staticmethod(InsercaoTest.tabela)
    PAINEL = ('grupoDaVariavel',)

    MONTAGEM = """
function overlay(classe,z){const n=el('div',undefined,classe);n._z=String(z);n._cliques=0;
 n.classList={contains:(c)=>String(n.className).split(' ').indexOf(c)>=0};
 n.click=function(){n._cliques++};
 n.querySelector=function(se){const alvo=se.slice(1);const anda=(x)=>{for(const c of x.children){
  if(String(c.className).split(' ').indexOf(alvo)>=0)return c;const d=anda(c);if(d)return d}return null};
  return anda(n)};
 document.body.append(n);return n}
global.getComputedStyle=(no)=>({zIndex:(no&&no._z)||'0'});
// o mock honra o seletor que o arquivo passou: trocar a lista de overlays la no HTML tem
// de doer aqui, senao o teste so confere a lista que ele proprio inventou
global.document.querySelectorAll=(se)=>{const alvos=String(se).split(',').map(s=>s.trim().slice(1));
 return document.body.children.filter(x=>alvos.indexOf(x.className)>=0)};
global.document.querySelector=(se)=>document.body.children.filter(x=>x.className===se.slice(1))[0]||null;
const Chamadas={galeria:0,catalogo:0,tarefa:0};
function fecharGaleria(){Chamadas.galeria++}
function fecharCatalogo(){Chamadas.catalogo++}
function fecharSeletorTarefa(){Chamadas.tarefa++}
const aberta=(classe)=>!!document.body.children.filter(x=>x.className===classe)[0];
"""

    def script_dos_overlay(self):
        return self.script('overlayMaisAlto', 'fecharOverlayMaisAlto') + self.MONTAGEM

    def test_a_janela_de_variaveis_sai_pelo_X(self):
        js = self.script_dos_overlay() + """
const fundo=overlay('var-overlay',1400);
const cab=el('div',undefined,'var-head');const x=el('span',undefined,'var-fechar');
let tocado=0;x.onclick=()=>{tocado++;fecharJanela(fundo)};
cab.append(x);fundo.append(cab);
if(!fecharOverlayMaisAlto()) throw new Error('disse que nao fechou nada');
if(!tocado) throw new Error('fechou por fora do X: o listener do ESC e o foco ficam no ar');
if(aberta('var-overlay')) throw new Error('a janela continuou no DOM');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-700:])

    def test_o_overlay_por_cima_manda(self):
        js = self.script_dos_overlay() + """
overlay('galeria-overlay',1250);overlay('var-overlay',1400);overlay('task-picker-overlay',1500);
if(overlayMaisAlto().className!=='task-picker-overlay')
  throw new Error('escolheu '+overlayMaisAlto().className);
fecharOverlayMaisAlto();
if(Chamadas.tarefa!==1) throw new Error('o seletor de tarefa nao saiu pelo proprio fechar');
if(!aberta('var-overlay')||!aberta('galeria-overlay')) throw new Error('fechou as de baixo junto');
fecharOverlayMaisAlto();
if(!aberta('galeria-overlay')||Chamadas.galeria!==0) throw new Error('a segunda vez saiu pela galeria');
// no empate de z-index (e o caso real: .var-overlay e .image-view-overlay sao 1400) ganha
// quem foi anexado por ultimo ao body, porque e' esse que pinta por cima na tela
document.body.children.length=0;
overlay('var-overlay',1400);const espia=overlay('image-view-overlay',1400);
if(overlayMaisAlto()!==espia) throw new Error('no empate ganhou a janela que esta por baixo');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-700:])

    def test_cada_janela_usa_o_proprio_fechar(self):
        js = self.script_dos_overlay() + """
overlay('catalog-overlay',1300);
if(!fecharOverlayMaisAlto()||Chamadas.catalogo!==1) throw new Error('catalogo fechado na mao');
document.body.children.length=0;
const sel=overlay('select-overlay',1000);
fecharOverlayMaisAlto();
if(sel._cliques!==1) throw new Error('o seletor nao foi fechado pelo clique no fundo');
document.body.children.length=0;
overlay('map-overlay',1000);
if(!fecharOverlayMaisAlto()) throw new Error('janela sem fechar proprio ficou na Mao');
if(aberta('map-overlay')) throw new Error('o fechar generico nao removeu o overlay');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-700:])

    def test_sem_janela_aberta_devolve_falso(self):
        js = self.script_dos_overlay() + """
if(fecharOverlayMaisAlto()!==false) throw new Error('inventou janela fechada');
console.log('ok');"""
        r = rodar_node(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-900:])
        self.assertTrue(r.stdout.strip().endswith('ok'), r.stdout + r.stderr[-700:])

    def test_a_lista_de_janelas_bate_com_o_css(self):
        """Toda classe que o voltar conhece tem z-index, e nenhum overlay fica de fora."""
        html = EDITOR.read_text(encoding='utf-8')
        m = re.search(r"const alvos='([^']+)'", html)
        self.assertIsNotNone(m, 'a lista de overlays do voltar sumiu do arquivo')
        lista = [s.lstrip('.') for s in m.group(1).split(',')]
        self.assertIn('var-overlay', lista, 'a janela de variaveis saiu da lista do voltar')
        zindex = dict(re.findall(r"\.([a-z-]+-overlay)\{[^}]*?z-index:(\d+)", html))
        for classe in lista:
            self.assertIn(classe, zindex, '.%s nao tem z-index: a ordem do voltar vira chute' % classe)
        esquecidas = sorted(set(zindex) - set(lista))
        self.assertFalse(esquecidas, 'overlay com z-index que o voltar ignora: %s' % ', '.join(esquecidas))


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


class ReservaDaAgendaTest(unittest.TestCase):
    """10/12, 14:04: o teste do usuario mandou 'Teste{name}' numa chamada e o nome sumiu.

    O aviso de chamada traz o numero (Payload.From) mas nao traz FromName. O motor nao
    pode adivinhar quem e', entao a fonte do envio ganha uma reserva: a agenda do
    proprio aparelho, consultada pelo numero.
    """

    def setUp(self):
        self.java = (BASE / 'VariaveisEvento.java').read_text(encoding='utf-8')
        self.ger = (BASE / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        self.agenda = (BASE / 'AgendaContatos.kt').read_text(encoding='utf-8')

    def test_o_motor_tem_a_reserva_da_agenda(self):
        self.assertIn('public static Fonte comNomeDaAgenda(final Fonte base, final Agenda agenda)', self.java)
        i = self.java.index('public static Fonte comNomeDaAgenda')
        corpo = self.java[i:self.java.index('\n    /**', i + 10)]
        # null continua null: chave que o evento nao tem nao pode virar texto vazio
        self.assertIn('if (valor == null || valor.length() > 0) return valor;', corpo,
                      'a reserva esta substituindo chave ausente, nao so lacuna vazia')
        self.assertIn('boolean eNome = false;', corpo)
        self.assertIn('numeroDeQuemEnviou(base)', corpo)

    def test_a_ligacao_do_envio_usa_a_reserva(self):
        self.assertIn('val bruta = if (variaveisDoEvento == null) null else VariaveisEvento.Fonte', self.ger)
        self.assertIn('val fonte = VariaveisEvento.comNomeDaAgenda(bruta) { numero ->', self.ger,
                      'a fonte do envio voltou a ser crua: {name} some na chamada')
        self.assertIn('AgendaContatos.nome(c, numero)', self.ger,
                      'sem runCatching a agenda sem permissao derrubaria o envio')
        self.assertIn('runCatching { AgendaContatos.nome(c, numero) }.getOrDefault("")', self.ger)

    def test_a_agenda_nao_varre_a_lista_inteira(self):
        i = self.agenda.index('fun nome(c: Context, numero: String): String')
        corpo = self.agenda[i:self.agenda.index('\n    /**', i + 10)]
        # o caminho que a referencia do Android documenta para identificador de chamada
        self.assertIn('ContactsContract.PhoneLookup.CONTENT_FILTER_URI', corpo,
                      'sem a URI de filtro a consulta nao e pelo numero')
        self.assertIn('android.net.Uri.withAppendedPath(', corpo)
        self.assertIn('android.net.Uri.encode(', corpo, 'numero com + e espaco precisa de encode')
        self.assertIn('ContactsContract.PhoneLookup.DISPLAY_NAME', corpo)
        # a API nao tem Phone.DISPLAY_NAME_ALT nem ContactsContract.Phone: quem usar ai, quebra
        self.assertNotIn('DISPLAY_NAME_ALT', corpo, 'constante inexistente no SDK')
        self.assertNotIn('CommonDataKinds.Phone.CONTENT_URI', corpo,
                         'a tabela de telefones nao devolve nome; foi o erro da 1.1.69')
        self.assertIn('if (saida.isNotEmpty()) break', corpo, 'varias variantes: paramos na primeira')
        self.assertIn('60_000L', corpo, 'sem cache o custo cai em cada evento recebido')
        self.assertNotIn('contatos(c)', corpo,
                         'varrer a agenda inteira a cada evento e o atraso que o usuario pediu para tirar')
        self.assertIn('variacoesNumero(bruto)', corpo, 'sem as variantes o nono digito perde o contato')

    @unittest.skipUnless(TEM_JDK, 'sem JDK')
    def test_a_reserva_nao_pergunta_nome_em_grupo(self):
        # coberto no arsenal Java (caso 13); aqui so garante que o caso existe.
        self.assertIn('chamada de grupo nao pergunta contato',
                      JAVA_TESTE.read_text(encoding='utf-8'))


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
        self.assertIn('.var-dialog{', css, 'a janela de variaveis sumiu do CSS')
        # sem estas tres linhas a janela vira faixa quando o teclado abre (08/12)
        self.assertIn('.salvos-overlay,.var-overlay{--wca-vv:100vh}', css)
        self.assertIn('.save-dialog,.var-dialog{height:auto;max-height:calc(var(--wca-vv) - 1.6rem)}', css)
        self.assertIn(".task-picker-overlay,.remove-overlay,.salvos-overlay,.var-overlay'", css)
        self.assertIn('.var-linha{display:flex;align-items:center;justify-content:space-between', css,
                      'o botao saiu da linha acima da caixa')
        # 10/12, 15:46: sem ar em cima e embaixo a linha cola na caixa de texto
        self.assertIn('margin:1.2rem 0 .9rem', css, 'a linha voltou a colar na caixa')
        self.assertIn('.var-dica{', css, 'a dica do botao sumiu do CSS')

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
        # 16/12: o cartao do Flash ganhou campo de texto livre, entao ha dois cartoes com
        # painel -- cada um com um so botao. Mais que isso e duplicacao dentro do cartao.
        self.assertEqual(2, html.count('caixaVariaveis(box)'), 'mais de um painel por cartao duplica o botao')
        self.assertEqual(0, html.count('caixaVariaveis(box,vincular'),
                        'cabo por rotulo volta a perder campo de rotulo dinamico')


if __name__ == '__main__':
    unittest.main()
