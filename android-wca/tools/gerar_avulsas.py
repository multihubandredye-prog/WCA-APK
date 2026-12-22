# -*- coding: utf-8 -*-
"""Gera tarefas-avulsas.html a partir de tarefas-editor.html.

A aba ENVIOS é o editor de perfis com uma layer em volta. Em vez de manter dois
arquivos (o que já corrompeu o HTML uma vez), este script monta o segundo:

  1. cabeçalho e CSS do editor + tools/assets/avulso.css
  2. seletor de contatos/grupos com as duas pontes (AvulsoBridge e FluxosBridge)
  3. patches da aba no código do editor (ver PATCHES)
  4. tools/assets/avulso-extra.js no fim do script

Edite SEMPRE tarefas-editor.html (ou os arquivos em tools/assets) e rode:

    python3 tools/gerar_avulsas.py

Nunca edite tarefas-avulsas.html à mão. O script confere que todo patch ainda
casa; se o editor mudou, ele para em vez de gerar um file pela metade.
"""
from pathlib import Path
import sys

RAIZ = Path(__file__).resolve().parents[1]
ASSETS = RAIZ / "app/src/main/assets"
EXTRAS = Path(__file__).resolve().parent / "assets"
EDITOR = ASSETS / "tarefas-editor.html"
AVULSO = ASSETS / "tarefas-avulsas.html"

# (nameText, trecho no editor, substituição). Cada trecho precisa existir exatamente
# uma vez: assim um editor alterado nunca gera aba quebrada em silêncio.
PATCHES = [
    (
        # O 'if(false)' existe so para manter o trecho original valid aqui: o ramo de
        # verdade continua no editor e precisa enxergar os types novos da agenda.
        "cabecalho da tarefa: tipo em destaque e resumo no lugar do destino",
        "summary.append(el('strong',tr('Função de resposta ')+(n+1)),el('span',a.type==='TEXTO'?",
        "summary.append(el('strong',tr('Função de envio ')+(n+1)),el('b',TYPE_LABELS[a.type]?tr(TYPE_LABELS[a.type]):tr('Função'),'task-type'),el('span',taskSummary(a),'muted'));"
        "if(false)summary.append(el('strong',tr('Função de resposta ')+(n+1)),el('span',a.type==='TEXTO'?",
    ),
    (
        # O warning "Tarefa antiga" do editor de perfis aparecia no fim da chain de
        # types que a aba desenha. Os types da agenda (029/030/031) entram nessa
        # chain antes do else final, para o warning nunca aparecer numa task valida.
        "sem aviso de tarefa antiga na aba avulsa",
        "}else if(a.type==='APAGAR_STATUS'||a.type==='APAGAR_STATUS_ID'){",
        # O editor ja desenha os tres types (029/030/031) no ramo de bottom. Aqui o patch
        # so cria o ramo que faltava na cadeia: repetir a interface criava DOIS blocos
        # de "Numero" e duas caixas "Salvar em Download" na mesma task.
        "}else if(a.type==='OBTER_AVATAR'||a.type==='ADICIONAR_AVATAR_AGENDA'||a.type==='REMOVER_AVATAR_AGENDA'){"
        # A task de agenda precisa dizer na tela que falta permissao, com button para pedir.
        # Criar grupo / tornar administradores entram na mesma chain antes do else
        # final; sem isso a aba mostrava "Tarefa antiga indisponivel" nos dois types.
        "if(a.type!=='OBTER_AVATAR')warningAgenda(box)}"
        "else if(a.type==='GERENCIAR_ADMIN'||GROUP_TYPES.indexOf(a.type)>=0){taskGroup(box,a)}"
        # Grupo existente (photo/nameText/anuncio/sair) NAO entra na cadeia: o panel vive
        # no editor, no fim do mesmo else, e a chain e um else-if unico -- um ramo
        # empty aqui cortaria o resto e mostraria "Tarefa antiga indisponivel".
        "else if(a.type==='APAGAR_STATUS'||a.type==='APAGAR_STATUS_ID'){",
    ),
    (
        # O validador do editor cobra o valor exato da agenda, mas na aba o type e
        # montado pela propria tela: a checagem de content do editor barrava o send
        # com "Preencha todas as tarefas" antes da regra do type. Fica valendo so a
        # regra de dentro do ramo do type ('' ou SO_SEM_FOTO, aplicada no send).
        "agenda: validar sem a checagem de conteudo generica",
        "if(!String(a.content||'').trim()&&a.type!=='FLASH'&&a.type!=='LOCALIZACAO'&&a.type!=='APAGAR'&&a.type!=='APAGAR_STATUS'&&a.type!=='APAGAR_STATUS_ID'&&a.type!=='GERENCIAR_ADMIN'&&a.type!=='CRIAR_GRUPO'&&a.type!=='GRUPO_IMAGEM'&&a.type!=='GRUPO_NOME'&&a.type!=='GRUPO_ANUNCIO'&&a.type!=='GRUPO_SAIR'&&a.type!=='GRUPO_RESTRICAO'&&a.type!=='GRUPO_TOPICO'&&a.type!=='ADICIONAR_AVATAR_AGENDA'&&a.type!=='REMOVER_AVATAR_AGENDA'&&a.type!=='MARCAR_LIDA'&&a.type!=='CHAMADA'&&a.type!=='ENCERRAR_CHAMADA')",
        "if(!String(a.content||'').trim()&&a.type!=='FLASH'&&a.type!=='LOCALIZACAO'&&a.type!=='APAGAR'&&a.type!=='APAGAR_STATUS'&&a.type!=='APAGAR_STATUS_ID'&&a.type!=='GERENCIAR_ADMIN'&&a.type!=='CRIAR_GRUPO'&&a.type!=='GRUPO_IMAGEM'&&a.type!=='GRUPO_NOME'&&a.type!=='GRUPO_ANUNCIO'&&a.type!=='GRUPO_SAIR'&&a.type!=='GRUPO_RESTRICAO'&&a.type!=='GRUPO_TOPICO'&&a.type!=='ADICIONAR_AVATAR_AGENDA'&&a.type!=='REMOVER_AVATAR_AGENDA'&&a.type!=='MARCAR_LIDA'&&a.type!=='CHAMADA'&&a.type!=='ENCERRAR_CHAMADA')",
    ),
    (
        # A task new ja vem marcada em newTaskPanel, mas o panel so ficava
        # aberto no proximo desenho: aqui ela nasce aberta e entra em openTasks.
        "nova tarefa: painel novo nasce aberto na aba avulsa",
        "if(newTaskPanel===a)panel.dataset.taskNew='1';",
        # Sem o "if(!panel.open)panel.dataset.taskNew=''": ele apagava a marca logo
        # after de mark, e closeSelectorTask() nunca achava o panel para animar.
        "if(newTaskPanel===a){panel.dataset.taskNew='1';panel.open=true;openTasks.add(a)}",
    ),
    (
        "estado: tarefasAbertas precisa continuar recriavel",
        "let openTasks=new WeakSet();const openBlocks=new WeakSet(),gatilhosExpandidos=new WeakSet();",
        "let openTasks=new WeakSet(),openBlocks=new WeakSet(),gatilhosExpandidos=new WeakSet();",
    ),
    (
        # O <summary> nativo tambem alterna o <details>. Como o handler ja abre/fecha,
        # o toque mudava duas vezes e a task "nao abria" (ou abria e fechava na hour).
        "toque no cabecalho abre de verdade e recolhe as outras",
        "summary.addEventListener('click',ev=>{ev.preventDefault();if(functionScreen(a.type)){openFunctionScreen(a);return}if(panel.open){closePanel(panel);return}panel.open=true;openTasks.add(a);animatePanel(panel,true)});",
        "summary.addEventListener('click',ev=>{ev.preventDefault();"
        "if(functionScreen(a.type)){openFunctionScreen(a);return}"
        "const jaAberto=panel.open;"
        "if(jaAberto){closePanel(panel);openTasks.delete(a);return}"
        "openTasks=new WeakSet();openTasks.add(a);"
        "[...document.querySelectorAll('.task-panel')].forEach(other=>{if(other!==panel&&other.open)other.open=false});"
        "panel.open=true;animatePanel(panel,true)});",
    ),
    (
        "abrir uma tarefa recolhe as outras",
        "panel.addEventListener('toggle',()=>{if(panel.open)openTasks.add(a);else openTasks.delete(a)});",
        # O <details> dispara 'toggle' de forma assincrona: quando o panel ja foi
        # removido da tela (new desenho), 'document' pode nao existir mais e o
        # manipulador estourava. Aqui ele so mexe no state e num doc vivo.
        "panel.addEventListener('toggle',()=>{"
        "if(panel.open){"
        "openTasks=new WeakSet();openTasks.add(a);"
        "const root=panel.parentNode;"
        "if(root)root.querySelectorAll('.task-panel').forEach(other=>{if(other!==panel&&other.open)other.open=false});"
        "}else openTasks.delete(a)});",
    ),
    (
        "midia: ponte da aba",
        "if(window.FluxosBridge)window.FluxosBridge.chooseMedia(cfg.type)",
        "const p=bridgeStandalone();if(p&&p.chooseMedia)p.chooseMedia(cfg.type);else warning(tr('Seletor de arquivos indisponível.'),'erro')",
    ),
    (
        "miniatura: ponte da aba",
        "else if(window.FluxosBridge&&window.FluxosBridge.miniatura)window.FluxosBridge.miniatura(item.token);",
        "else {const p=bridgeStandalone();if(p&&p.miniatura)p.miniatura(item.token)}",
    ),
    (
        "gaveta do rodape escondida na aba",
        "errorField=new WeakMap();organizarEditor();",
        "errorField=new WeakMap();if(window.standaloneTab){const rod=$('editor-footer');if(rod)rod.hidden=true;}else organizarEditor();",
    ),
    (
        "render da aba: um bloco, sem perfil nem gatilho",
        "const f=currentFlow;const base=el('div',undefined,'card');root.append(base);",
        "const f=currentFlow;if(window.standaloneTab){"
        "if(!f.inicio)f.inicio=f.etapas[0].id;renderStep(f.etapas[0],0,root,0);"
        "if(typeof completarStandalone==='function')completarStandalone(root);return}"
        "const base=el('div',undefined,'card');root.append(base);",
    ),
    (
        "a aba nao tem atendimento com blocos",
        # ancora curta e estavel: o resto da signature pode mudar sem quebrar o gerador
        "function renderStep(e,i,pai,nivel,vinculo){if(nivel>100)return;",
        "function renderStep(e,i,pai,nivel,vinculo){if(nivel>100)return;"
        "const atendendo=window.standaloneTab?false:usingService;",
    ),
    (
        "a aba nao da nome a um card de menu",
        "if(usingService){const nameField=",
        "if(atendendo){const nameField=",
    ),
    (
        "cabecalho do bloco usa a variavel local",
        "if(usingService&&!e.interno){const toggle=",
        "if(atendendo&&!e.interno){const toggle=",
    ),
    (
        "botoes de menu/regra somem na aba",
        " if(usingService&&e.modoRamo!=='TAREFAS'){",
        " if(atendendo&&e.modoRamo!=='TAREFAS'){",
    ),
    (
        # 10/12, 23:05: o card de dentro e' criado pelo vinculo da option do pai. Na aba avulsa nao
        # ha servico, entao a mesma linha tem de ler `atendendo` -- senao o const global cai em
        # TDZ e a aba inteira morre antes de render qualquer card.
        "o vinculo do card de dentro le a variavel local",
        "if(usingService&&vinculo){",
        "if(atendendo&&vinculo){",
    ),
    (
        "destino da localizacao na aba",
        "else bind(a,'target',select(box,tr('Enviar localização para')",
        "else if(window.standaloneTab){box.append(el('p',tr('A localização vai para os destinatários da lista \"Quem vai receber\", no topo da tela.'),'muted'))}"
        "else vincular(a,'destino',select(box,tr('Enviar localização para')",
    ),
    (
        "destino das tarefas na aba",
        "}else bind(a,'target',select(box,tr(a.type==='IMAGEM'?'Enviar imagem para'",
        "}else if(window.standaloneTab){box.append(el('p',tr('Os destinatários são os da lista \"Quem vai receber\", no topo da tela.'),'muted'))}"
        "else bind(a,'target',select(box,tr(a.type==='IMAGEM'?'Enviar imagem para'",
    ),
    # 1.1.93: nao ha mais + flutuante na tela de regras (a port do perfil leva a uma tela
    # where create e' a ultima row da list), entao este patch saiu da list.
    (
        "sem carregar perfis na aba",
        "render();if(window.FluxosBridge){if(window.FluxosBridge.loadAll)window.FluxosBridge.loadAll();else window.FluxosBridge.load();if(window.FluxosBridge.countSessions)window.FluxosBridge.countSessions()}",
        "render();if(!window.standaloneTab&&window.FluxosBridge){if(window.FluxosBridge.loadAll)window.FluxosBridge.loadAll();else window.FluxosBridge.load();if(window.FluxosBridge.countSessions)window.FluxosBridge.countSessions()}",
    ),
]


def apply(html: str) -> str:
    for nameText, de, para in PATCHES:
        n = html.count(de)
        if n != 1:
            sys.exit(f"[gerar_avulsas] patch '{nameText}' casou {n}x no editor (esperado 1).\n"
                     f"  procure: {de[:90]}")
        html = html.replace(de, para, 1)
    return html


def gerar() -> str:
    editor = EDITOR.read_text(encoding="utf-8")
    css = (EXTRAS / "avulso.css").read_text(encoding="utf-8").rstrip("\n")
    seletor = (EXTRAS / "avulso-seletor.js").read_text(encoding="utf-8").rstrip("\n")
    extra = (EXTRAS / "avulso-extra.js").read_text(encoding="utf-8").rstrip("\n")

    # 1) título e cabeçalho
    html = editor.replace("<title>Editor de perfis</title>", "<title>Tarefas avulsas</title>", 1)

    # 2) CSS próprio da aba, antes do último </style>
    corte = html.rfind("</style>")
    if corte < 0:
        sys.exit("[gerar_avulsas] editor sem </style>")
    html = html[:corte] + "\n" + css + "\n" + html[corte:]

    # 3) seletor com as duas pontes
    i = html.find("function searchCatalog(")
    j = html.find("function showBloqueados(", i)
    if i < 0 or j < 0:
        sys.exit("[gerar_avulsas] não achei o bloco do seletor no editor")
    html = html[:i] + seletor + "\n" + html[j:]

    # 4) patches da aba
    html = apply(html)

    # 5) layer da aba no fim do script
    fim = "</script></body></html>"
    corte = html.rfind(fim)
    if corte < 0:
        sys.exit("[gerar_avulsas] editor sem fecho </script></body></html>")
    return html[:corte] + extra + "\n" + html[corte:]


def main() -> None:
    novo = gerar()
    # Guardas de conteudo: a aba e o editor com uma layer em volta. Se a list de
    # types de group do editor nao chegou na aba, o panel de group some em silencio.
    if "const GROUP_TYPES=['GRUPO_IMAGEM','GRUPO_NOME','GRUPO_ANUNCIO','GRUPO_SAIR','GRUPO_RESTRICAO','GRUPO_TOPICO'];" not in novo:
        raise SystemExit("[gerar_avulsas] a lista TIPOS_GRUPO do editor nao chegou na aba")
    # Todo tipo do seletor precisa sobreviver ao clique. A aba troca o ramo de
    # destino pelo aviso ""Tarefa antiga"", entao a lista do editor tem de chegar la.
    # A cadeia de paineis da aba e um else-if unico: se um tipo de grupo ficar de
    # fora dela, a tarefa abre com "Tarefa antiga indisponivel" (1.0.30).
    if "GROUP_TYPES.indexOf(a.type)>=0){taskGroup(box,a)}" not in novo:
        raise SystemExit("[gerar_avulsas] a cadeia da aba precisa aceitar todos os TIPOS_GRUPO")
    if "const TASK_TYPES=" not in novo or "...GROUP_TYPES]" not in novo:
        raise SystemExit("[gerar_avulsas] a lista TIPOS_DE_TAREFA do editor nao chegou na aba")
    if novo.count("const GROUP_TYPES=") != 1:
        raise SystemExit("[gerar_avulsas] lista TIPOS_GRUPO duplicada na aba")
    # A raiz acompanha a largura e tem teto (clamp), para nao crescer sem limite
    # em tela larga. O valor antigo (1.5vw puro) deixou de ser aceito.
    if "html{font-size:clamp(5.2px,1.5vw,6.6px)}" not in novo or "font-size:2vw" in novo:
        raise SystemExit("[gerar_avulsas] a aba precisa use a root com teto (clamp) do app")
    AVULSO.write_text(novo, encoding="utf-8")
    print(f"[gerar_avulsas] {AVULSO.relative_to(RAIZ)} — {AVULSO.stat().st_size} bytes")


if __name__ == "__main__":
    main()
