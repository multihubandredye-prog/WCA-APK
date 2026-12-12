# -*- coding: utf-8 -*-
"""Guarda contra si mesma: as mutacoes fieis do editor de cards tem de quebrar as guardas.

    python3 tools/mutacao_cards_menu.py

Cada mutacao desfaz, numa copia, UMA decisao das rodadas de 10/12, 11/12 (lista de cards curtos
+ tela da regra) e 11/12, 08:34 (o card e clicavel e abre outra tela): o titulo que
cita o nome, o card de dentro fechavel, a numeracao unica, o campo de nome gravado no
perfil, o vocabulario de menu, a linha do caminho fora do cabecalho e o fim do titulo
duplicado. Se alguma mutacao sobreviver, a guarda nao mede nada e o script sai 1.

Roda o test_cards_menu_dom.cjs de verdade (jsdom), nao uma copia da logica.
"""
from __future__ import annotations

import pathlib
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = RAIZ / 'app/src/main/assets/tarefas-editor.html'
GUARDA = RAIZ / 'tools/test_cards_menu_dom.cjs'

MUTACOES = [
    # 11/12, 13:16: o voltar do aparelho passou a subir a rota (caso 18) e apagar um card
    # parou de derrubar a rota toda (caso 19).
    ('o voltar do aparelho volta a fechar o editor inteiro',
     'if(rotaRegras.length){rotaRegras.pop();render();return true}',
     'if(false){rotaRegras.pop();render();return true}'),
    ('o titulo do card para de citar o nome',
     "function rotuloCard(f,e){return palavraDoCard(f,e)+numeroDoCard(f,e)+(nomeDoCard(e)?' · '+nomeDoCard(e):'')}",
     "function rotuloCard(f,e){return palavraDoCard(f,e)+numeroDoCard(f,e)}"),
    # 12/12: o par Regra/Opcao/Submenu e a conta no pai sao a mudanca desta versao -- cada um dos
    # dois tem de continuar sendo pego pelas guardas de tela.
    ('a numeracao volta a continuar a lista plana de etapas (filho da Regra 5 vira Regra 15)',
     "function numeroDoCard(f,e){const p=paiDoCard(f,e);if(!p)return Math.max(1,blocosVisiveis(f).findIndex(x=>x===e)+1);const filhos=(p.opcoes||[]).filter(o=>f.etapas.some(x=>x.id===o.destino&&x.interno));return Math.max(1,filhos.findIndex(o=>o.destino===e.id)+1)}",
     "function numeroDoCard(f,e){const n=f.etapas.findIndex(x=>x===e);return n<0?1:n+1}"),
    ('todos os niveis voltam a se chamar Regra (somem Opcao e Submenu)',
     "function palavraDoCard(f,e){const n=nivelDoCard(f,e);return n<=1?tr('Regra '):n===2?tr('Opção '):tr('Submenu ')}",
     "function palavraDoCard(f,e){return tr('Regra ')}"),
    ('o badge de nivel da tela volta a contar de baixo para cima (filho diz Nível 1)',
     "function nivelInterno(f,alvo){return nivelDoCard(f,alvo)}",
     "function nivelInterno(f,alvo){let n=1,atual=alvo,guarda=0;while(atual&&atual.interno&&guarda++<100){const p=f.etapas.find(x=>x.opcoes&&x.opcoes.some(o=>o.destino===atual.id));if(!p||!p.interno)break;atual=p;n++}return n}"),
    ('o card de dentro deixa de ter cabecalho fechavel (desenha tudo aberto)',
     "}else if(e.interno){const abrir=button(",
     "}else if(false&&e.interno){const abrir=button("),
    ('a numeracao volta a contar so os cards de raiz (filho repete o pai)',
     "function numeroDoCard(f,e){const p=paiDoCard(f,e);if(!p)return Math.max(1,blocosVisiveis(f).findIndex(x=>x===e)+1);const filhos=(p.opcoes||[]).filter(o=>f.etapas.some(x=>x.id===o.destino&&x.interno));return Math.max(1,filhos.findIndex(o=>o.destino===e.id)+1)}",
     "function numeroDoCard(f,e){return 1}"),
    ('o campo de nome da tela deixa de escrever no modelo (o card nao guarda o nome)',
     "v=>{e.nome=String(v||'').slice(0,40);if(titulo)titulo.textContent=rotuloCard(f,e);",
     "v=>{if(titulo)titulo.textContent=rotuloCard(f,e);"),
    ('volta a nomenclatura de bloco na porta das regras',
     "visiveis.length?tr('EDITAR REGRAS'):tr('ADICIONAR REGRAS')",
     "visiveis.length?tr('Adicionar bloco'):tr('Adicionar blocos')"),
    ('volta a nomenclatura de bloco no botao de remover card',
     "lixeira(tr('REMOVER MENU')",
     "lixeira(tr('REMOVER BLOCO')"),
    ('a linha do caminho volta a ser colada dentro do cabecalho do card',
     "bloco.append(cabecalho);if(trilha)bloco.append(trilha);bloco.append(c);",
     "if(trilha)cabecalho.append(trilha);bloco.append(cabecalho,c);"),
    ('a ordem de envio deixa de avisar que o card manda dois menus',
     "grupos>1?tr('Menu de opções')+' · '+grupos+' '+tr('menus do card'):tr('Menu de opções')",
     "tr('Menu de opções')"),
    ('a tela da regra deixa de saber o Receber da opcao do pai (campo sumido, linha errada)',
     "for(const p of f.etapas){const os=p.opcoes||[];for(let n=0;n<os.length;n++)if(os[n].destino===etapa.id)return{opcao:os[n],pai:p,indice:n}}return null}",
     "return null}"),
    ('a linha curta deixa de abrir a tela ao toque (o card vira enfeite)',
     "row.onclick=entrar;",
     "row.onclick=null;"),
    ('a tela da regra desaparece e tudo volta a ser desenhado na pagina principal',
     " else if(naLista){const alvo=regraDaRota();",
     " else if(false){const alvo=regraDaRota();"),
    ('as setas e a lixeira da linha passam a abrir a tela em vez de reordenar/remover',
     "acoes.addEventListener('click',ev=>ev.stopPropagation());",
     "acoes.addEventListener('click',ev=>{});"),
    # 1.1.93: nao ha mais + solto na tela -- criar regra e' a ultima linha da lista.
    ('a linha de criar regras sai da lista e volta a ficar solta na pagina',
     "criar.dataset.criarRegras='1';corpo.append(criar);",
     "criar.dataset.criarRegras='1';root.append(criar);"),
    ('a tela para de dizer em que nivel estou (o Nivel do AutoResponder)',
     "sub.append(el('b',tr('Nível ')+nivelInterno(f,e)),el('span','· '+trilhaCaminho(f,e)));",
     "sub.append(el('span','· '+trilhaCaminho(f,e)));"),
    ('a trilha ao vivo para de escrever o nivel depois de digitar',
     "x.replaceChildren(el('b',tr('Nível ')+nivelInterno(atual,e)),el('span','· '+trilhaCaminho(atual,e)))",
     "x.replaceChildren(el('span','· '+trilhaCaminho(atual,e)))"),
    ('a tela de uma regra volta a ser desenhada recuada, como se fosse de nivel 3',
     "desenharEtapa(alvo,visiveis.indexOf(alvo),root,0,vinculoDeRegra(f,alvo))",
     "desenharEtapa(alvo,visiveis.indexOf(alvo),root,3,vinculoDeRegra(f,alvo))"),
    ('o + volta para o cabecalho da secao, acima dos cards (o padrao antigo)',
     " painel.append(mais);",
     " cab.append(mais);"),
    ('o + sai da pilha de cards e volta a ser barra do corpo do card',
     " painel.append(mais);",
     " c.append(mais);"),
    ('a porta unica das regras desaparece do perfil',
     "porta.dataset.portaRegras='1';",
     ""),
    ('o cabecalho do card de dentro deixa de fechar (o ^ some da tela)',
     "}else if(e.interno){const abrir=button(",
     "}else if(e.interno){const abrir=button('x',()=>{},"),
    ('o card de dentro volta a nao ter cabecalho fechavel',
     "}else if(e.interno){const abrir=button(",
     "}else if(false&&e.interno){const abrir=button("),
    ('o botao de tarefa volta a depender do modo do card (a escada infinita de 11/12, 09:24)',
     "c.append(vincular(e,'adicionar',button(tr('+ ADICIONAR TAREFA DE ENVIO')",
     "if(e.modoRamo==='TAREFAS')c.append(vincular(e,'adicionar',button(tr('+ ADICIONAR TAREFA DE ENVIO')"),
    ('card de dentro vazio volta a fechar a gravacao (a escada de 11/12, 13:04)',
     "if(!e.acoes.length&&!e.opcoes.length)cartoesSilenciosos.push(rotuloCard(f,e));",
     "if(!e.acoes.length&&!e.opcoes.length)erroCampo(tr('O card de dentro precisa de resposta.'),e,'adicionar',e);"),
    ('o aviso depois de salvar volta a chamar de "sem resposta" o card que so nao tem tarefa',
     "tr('Perfil salvo. Ainda sem tarefa:')",
     "tr('Perfil salvo. Ainda sem resposta:')"),
    ('o badge de card sem resposta volta para a lista',
     "const seta=el('span',undefined,'rule-seta');seta.append(icone('chevron-baixo'));acoes.append(seta);",
     "acoes.append(el('span',tr('sem resposta'),'rule-aviso'));const seta=el('span',undefined,'rule-seta');seta.append(icone('chevron-baixo'));acoes.append(seta);"),
    # 12/12, 16:44 e 1.1.93 -- tela separada: cada decisao da camada tem de continuar sendo medida.
    ('a camada deixa de levar a pagina do card (volta a ser so a arvore)',
     'nos.forEach(n=>pagina.append(n));',
     ''),
    ('a tela das regras passa a COPIAR o painel (vira formulario morto)',
     "fonte.hidden=false;fonte.classList.add('na-tela');corpo.append(fonte);",
     "fonte.hidden=false;fonte.classList.add('na-tela');corpo.append(fonte.cloneNode(true));"),
    ('o editor atras de uma tela modal continua alcancavel',
     "if(app)app.setAttribute('aria-hidden','true');}",
     "}"),
    ('o voltar do aparelho ignora a tela das regras aberta (pula degraus)',
     # 12/12, 10:27: o voltar passou a consultar as janelas antes da tela -- a ancora acompanha.
     'function voltarEditor(){if(overlayMaisAlto())return fecharOverlayMaisAlto();if(telaMenuAberta()){if(focoMenu)subirNoMenu();else fecharTelaMenu();return true}',
     'function voltarEditor(){if(overlayMaisAlto())return fecharOverlayMaisAlto();if(telaMenuAberta()&&false){if(focoMenu)subirNoMenu();else fecharTelaMenu();return true}'),
    ('o FECHAR deixa a camada pendurada sobre o editor',
     'const degrau=rotaMenuAntes;telaMenu=false;focoMenu=null;rotaMenuAntes=0;',
     'const degrau=rotaMenuAntes;rotaMenuAntes=0;'),
    ('o painel deixa de dizer de qual card e (a tela sequestra o card errado)',
     "painel.dataset.painelDe=e.id;",
     ""),
    ('a tela sequestra a ficha de um card que nao e o focado',
     'if(!topo||topo.dataset.regraTopo!==focoMenu){telaMenu=false;focoMenu=null;return}',
     'if(!topo){telaMenu=false;focoMenu=null;return}'),
    ('dentro da tela da regra volta a ficar o que veio antes dela na pagina (perfil, avisos)',
     "if(cabTela)for(let x=cabTela.previousElementSibling;x;x=x.previousElementSibling)x.hidden=true;",
     ""),
    ('a faixa de contas volta a aparecer acima da tela da regra',
     "if(topoContas)topoContas.hidden=!!(naLista&&rotaRegras.length);",
     "if(topoContas)topoContas.hidden=false;"),
    ('o cabecalho da tela volta a escrever o voltar duas vezes',
     "const voltar=button('',()=>voltarRegra(),'btn-voltar');",
     "const voltar=button(tr('VOLTAR PARA AS REGRAS'),()=>voltarRegra(),'btn-voltar');"),
    ('a trilha para de descrever o que o card tem (volta a olhar o modo)',
     "el('span','· '+tr(!e.opcoes.length?'Tarefas deste caminho':e.acoes.length?'Respostas e tarefas deste caminho':'Respostas deste caminho'))",
     "el('span','· '+tr(e.modoRamo==='REGRA'?'Respostas deste caminho':'Tarefas deste caminho'))"),
    # 11/12, 18:05 (print): 'nao to' vendo o botao para ir para a tela de menu' -- a porta morava
    # so dentro da tela do card. Ela agora esta' no card da lista, no cabecalho quando ha uma
    # regra so', e continua sendo o painel de verdade (o mesmo, mudado de lugar).
    ('a porta das regras perde o nome do que ela faz',
     "porta.setAttribute('aria-label',tr('Abrir as regras em uma tela separada'));cab.append(porta)",
     'cab.append(porta)'),
    ('a porta do card so' + chr(39) + ' acende a luz: nao entra no card, entao nao ha painel',
     'focoMenu=id;if(rotaRegras[rotaRegras.length-1]===id)render();else abrirRegra(id)',
     'focoMenu=id;render()'),
    ('a porta abre dentro do primeiro card sem ninguem pedir',
     'function abrirTelaMenu(){if(telaMenu)return;telaMenu=true;focoMenu=null;',
     'function abrirTelaMenu(){if(telaMenu)return;telaMenu=true;focoMenu=(atual&&atual.etapas[0])?atual.etapas[0].id:null;'),
    # 11/12, 18:04 (print): 'quando eu tento marcar a opcao de incluir mensagens enviadas por mim
    # nao ta' aparecendo a tela de confirmacao'. A caixa e' do documento: se voltar a ser o
    # confirm() do Android, ou se o botao deixar de marcar, os casos 27 a 29 tem de cair.
    ('a confirmacao das mensagens proprias volta a ser pedida ao Android',
     "cp.onchange=()=>{if(cp.checked){cp.checked=false;confirmarJanela(tr('Confirmação'),tr('Mensagens enviadas por você também poderão acionar este perfil. Verifique o gatilho e os destinatários antes de continuar.'),tr('CONTINUAR'),()=>{cp.checked=true;f.incluirProprias=true})}else f.incluirProprias=false}",
     "cp.onchange=()=>{if(cp.checked&&!window.confirm(tr('Mensagens enviadas por você também poderão acionar este perfil. Verifique o gatilho e os destinatários antes de continuar.'))){cp.checked=false;return}f.incluirProprias=cp.checked}"),
    ('o CONTINUAR da caixa fecha a janela mas nao marca nada',
     '()=>{cp.checked=true;f.incluirProprias=true}', '()=>{cp.checked=true}'),
    ('CANCELAR deixa o radio marcado na tela',
     'if(cp.checked){cp.checked=false;confirmarJanela(', 'if(cp.checked){confirmarJanela('),
    ('desligar o atendimento passa a desligar sem perguntar',
     'if(!cat.checked&&usandoAtendimento&&(f.etapas.length>1||f.etapas.some(x=>x.opcoes.length>0))){cat.checked=true;confirmarJanela(',
     'if(false){cat.checked=true;confirmarJanela('),
]


def guardar() -> int:
    r = subprocess.run(['node', str(GUARDA)], capture_output=True, text=True, cwd=str(RAIZ.parent),
                       timeout=400)
    linhas = [l for l in r.stdout.splitlines() if l.startswith('OK    ')]
    return len(linhas) if r.returncode == 0 else -1


def main() -> int:
    original = EDITOR.read_text(encoding='utf-8')
    antes = guardar()
    if antes < 9:
        print('FALHA: a guarda nao esta' + ' verde antes de mexer (%d casos OK)' % max(antes, 0))
        return 1
    print('guarda limpa: %d casos OK' % antes)

    escapas = []
    for nome, de, para in MUTACOES:
        assert original.count(de) == 1, 'ancora %r nao bate 1x no editor (%dx)' % (de[:40], original.count(de))
        shutil.copy2(EDITOR, '/tmp/editor.bak.html')
        try:
            EDITOR.write_text(original.replace(de, para, 1), encoding='utf-8')
            casos = guardar()
        finally:
            shutil.copy2('/tmp/editor.bak.html', EDITOR)
        if casos < 0:
            print('  pego   %s' % nome)
        else:
            print('  VIVEU  %s (%d casos passaram)' % (nome, casos))
            escapas.append(nome)

    assert EDITOR.read_text(encoding='utf-8') == original, 'o editor nao foi restaurado'
    depois = guardar()
    print('guarda restaurada: %d casos OK' % depois)
    if escapas or depois != antes:
        print('MUTACAO — %d escaparam' % len(escapas))
        for e in escapas:
            print('  ', e)
        return 1
    print('MUTACAO — %d/%d pegas' % (len(MUTACOES), len(MUTACOES)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
