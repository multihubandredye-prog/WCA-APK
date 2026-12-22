# -*- coding: utf-8 -*-
"""Gera tarefas-avulsas.html a partir de tarefas-editor.html.

A aba ENVIOS é o editor de perfis com uma camada em volta. Em vez de manter dois
arquivos (o que já corrompeu o HTML uma vez), este script monta o segundo:

  1. cabeçalho e CSS do editor + tools/assets/avulso.css
  2. seletor de contatos/grupos com as duas pontes (AvulsoBridge e FluxosBridge)
  3. patches da aba no código do editor (ver PATCHES)
  4. tools/assets/avulso-extra.js no fim do script

Edite SEMPRE tarefas-editor.html (ou os arquivos em tools/assets) e rode:

    python3 tools/gerar_avulsas.py

Nunca edite tarefas-avulsas.html à mão. O script confere que todo patch ainda
casa; se o editor mudou, ele para em vez de gerar um arquivo pela metade.
"""
from pathlib import Path
import sys

RAIZ = Path(__file__).resolve().parents[1]
ASSETS = RAIZ / "app/src/main/assets"
EXTRAS = Path(__file__).resolve().parent / "assets"
EDITOR = ASSETS / "tarefas-editor.html"
AVULSO = ASSETS / "tarefas-avulsas.html"

# (nome, trecho no editor, substituição). Cada trecho precisa existir exatamente
# uma vez: assim um editor alterado nunca gera aba quebrada em silêncio.
PATCHES = [
    (
        # O 'if(false)' existe so para manter o trecho original valido aqui: o ramo de
        # verdade continua no editor e precisa enxergar os tipos novos da agenda.
        "cabecalho da tarefa: tipo em destaque e resumo no lugar do destino",
        "resumo.append(el('strong',tr('Função de resposta ')+(n+1)),el('span',a.tipo==='TEXTO'?",
        "resumo.append(el('strong',tr('Função de envio ')+(n+1)),el('b',ROTULO_TIPO[a.tipo]?tr(ROTULO_TIPO[a.tipo]):tr('Função'),'task-type'),el('span',resumoTarefa(a),'muted'));"
        "if(false)resumo.append(el('strong',tr('Função de resposta ')+(n+1)),el('span',a.tipo==='TEXTO'?",
    ),
    (
        # O aviso "Tarefa antiga" do editor de perfis aparecia no fim da cadeia de
        # tipos que a aba desenha. Os tipos da agenda (029/030/031) entram nessa
        # cadeia antes do else final, para o aviso nunca aparecer numa tarefa valida.
        "sem aviso de tarefa antiga na aba avulsa",
        "}else if(a.tipo==='APAGAR_STATUS'||a.tipo==='APAGAR_STATUS_ID'){",
        # O editor ja desenha os tres tipos (029/030/031) no ramo de baixo. Aqui o patch
        # so cria o ramo que faltava na cadeia: repetir a interface criava DOIS blocos
        # de "Numero" e duas caixas "Salvar em Download" na mesma tarefa.
        "}else if(a.tipo==='OBTER_AVATAR'||a.tipo==='ADICIONAR_AVATAR_AGENDA'||a.tipo==='REMOVER_AVATAR_AGENDA'){"
        # A tarefa de agenda precisa dizer na tela que falta permissao, com botao para pedir.
        # Criar grupo / tornar administradores entram na mesma cadeia antes do else
        # final; sem isso a aba mostrava "Tarefa antiga indisponivel" nos dois tipos.
        "if(a.tipo!=='OBTER_AVATAR')avisoAgenda(box)}"
        "else if(a.tipo==='GERENCIAR_ADMIN'||TIPOS_GRUPO.indexOf(a.tipo)>=0){grupoDaTarefa(box,a)}"
        # Grupo existente (foto/nome/anuncio/sair) NAO entra na cadeia: o painel vive
        # no editor, no fim do mesmo else, e a cadeia e um else-if unico -- um ramo
        # vazio aqui cortaria o resto e mostraria "Tarefa antiga indisponivel".
        "else if(a.tipo==='APAGAR_STATUS'||a.tipo==='APAGAR_STATUS_ID'){",
    ),
    (
        # O validador do editor cobra o valor exato da agenda, mas na aba o tipo e
        # montado pela propria tela: a checagem de conteudo do editor barrava o envio
        # com "Preencha todas as tarefas" antes da regra do tipo. Fica valendo so a
        # regra de dentro do ramo do tipo ('' ou SO_SEM_FOTO, aplicada no envio).
        "agenda: validar sem a checagem de conteudo generica",
        "if(!String(a.conteudo||'').trim()&&a.tipo!=='FLASH'&&a.tipo!=='LOCALIZACAO'&&a.tipo!=='APAGAR'&&a.tipo!=='APAGAR_STATUS'&&a.tipo!=='APAGAR_STATUS_ID'&&a.tipo!=='GERENCIAR_ADMIN'&&a.tipo!=='CRIAR_GRUPO'&&a.tipo!=='GRUPO_IMAGEM'&&a.tipo!=='GRUPO_NOME'&&a.tipo!=='GRUPO_ANUNCIO'&&a.tipo!=='GRUPO_SAIR'&&a.tipo!=='GRUPO_RESTRICAO'&&a.tipo!=='GRUPO_TOPICO'&&a.tipo!=='ADICIONAR_AVATAR_AGENDA'&&a.tipo!=='REMOVER_AVATAR_AGENDA'&&a.tipo!=='MARCAR_LIDA'&&a.tipo!=='CHAMADA'&&a.tipo!=='ENCERRAR_CHAMADA')",
        "if(!String(a.conteudo||'').trim()&&a.tipo!=='FLASH'&&a.tipo!=='LOCALIZACAO'&&a.tipo!=='APAGAR'&&a.tipo!=='APAGAR_STATUS'&&a.tipo!=='APAGAR_STATUS_ID'&&a.tipo!=='GERENCIAR_ADMIN'&&a.tipo!=='CRIAR_GRUPO'&&a.tipo!=='GRUPO_IMAGEM'&&a.tipo!=='GRUPO_NOME'&&a.tipo!=='GRUPO_ANUNCIO'&&a.tipo!=='GRUPO_SAIR'&&a.tipo!=='GRUPO_RESTRICAO'&&a.tipo!=='GRUPO_TOPICO'&&a.tipo!=='ADICIONAR_AVATAR_AGENDA'&&a.tipo!=='REMOVER_AVATAR_AGENDA'&&a.tipo!=='MARCAR_LIDA'&&a.tipo!=='CHAMADA'&&a.tipo!=='ENCERRAR_CHAMADA')",
    ),
    (
        # A tarefa nova ja vem marcada em painelTarefaNova, mas o painel so ficava
        # aberto no proximo desenho: aqui ela nasce aberta e entra em tarefasAbertas.
        "nova tarefa: painel novo nasce aberto na aba avulsa",
        "if(painelTarefaNova===a)painel.dataset.tarefaNova='1';",
        # Sem o "if(!painel.open)painel.dataset.tarefaNova=''": ele apagava a marca logo
        # depois de marcar, e fecharSeletorTarefa() nunca achava o painel para animar.
        "if(painelTarefaNova===a){painel.dataset.tarefaNova='1';painel.open=true;tarefasAbertas.add(a)}",
    ),
    (
        "estado: tarefasAbertas precisa continuar recriavel",
        "let tarefasAbertas=new WeakSet();const blocosAbertos=new WeakSet(),gatilhosExpandidos=new WeakSet();",
        "let tarefasAbertas=new WeakSet(),blocosAbertos=new WeakSet(),gatilhosExpandidos=new WeakSet();",
    ),
    (
        # O <summary> nativo tambem alterna o <details>. Como o handler ja abre/fecha,
        # o toque mudava duas vezes e a tarefa "nao abria" (ou abria e fechava na hora).
        "toque no cabecalho abre de verdade e recolhe as outras",
        "resumo.addEventListener('click',ev=>{ev.preventDefault();if(funcaoEmTela(a.tipo)){abrirTelaFuncao(a);return}if(painel.open){fecharPainel(painel);return}painel.open=true;tarefasAbertas.add(a);animarPainel(painel,true)});",
        "resumo.addEventListener('click',ev=>{ev.preventDefault();"
        "if(funcaoEmTela(a.tipo)){abrirTelaFuncao(a);return}"
        "const jaAberto=painel.open;"
        "if(jaAberto){fecharPainel(painel);tarefasAbertas.delete(a);return}"
        "tarefasAbertas=new WeakSet();tarefasAbertas.add(a);"
        "[...document.querySelectorAll('.task-panel')].forEach(outro=>{if(outro!==painel&&outro.open)outro.open=false});"
        "painel.open=true;animarPainel(painel,true)});",
    ),
    (
        "abrir uma tarefa recolhe as outras",
        "painel.addEventListener('toggle',()=>{if(painel.open)tarefasAbertas.add(a);else tarefasAbertas.delete(a)});",
        # O <details> dispara 'toggle' de forma assincrona: quando o painel ja foi
        # removido da tela (novo desenho), 'document' pode nao existir mais e o
        # manipulador estourava. Aqui ele so mexe no estado e num documento vivo.
        "painel.addEventListener('toggle',()=>{"
        "if(painel.open){"
        "tarefasAbertas=new WeakSet();tarefasAbertas.add(a);"
        "const raiz=painel.parentNode;"
        "if(raiz)raiz.querySelectorAll('.task-panel').forEach(outro=>{if(outro!==painel&&outro.open)outro.open=false});"
        "}else tarefasAbertas.delete(a)});",
    ),
    (
        "midia: ponte da aba",
        "if(window.FluxosBridge)window.FluxosBridge.escolherMidia(cfg.tipo)",
        "const p=ponteAvulsa();if(p&&p.escolherMidia)p.escolherMidia(cfg.tipo);else aviso(tr('Seletor de arquivos indisponível.'),'erro')",
    ),
    (
        "miniatura: ponte da aba",
        "else if(window.FluxosBridge&&window.FluxosBridge.miniatura)window.FluxosBridge.miniatura(item.token);",
        "else {const p=ponteAvulsa();if(p&&p.miniatura)p.miniatura(item.token)}",
    ),
    (
        "gaveta do rodape escondida na aba",
        "camposErro=new WeakMap();organizarEditor();",
        "camposErro=new WeakMap();if(window.abaAvulsa){const rod=$('editor-footer');if(rod)rod.hidden=true;}else organizarEditor();",
    ),
    (
        "render da aba: um bloco, sem perfil nem gatilho",
        "const f=atual;const base=el('div',undefined,'card');root.append(base);",
        "const f=atual;if(window.abaAvulsa){"
        "if(!f.inicio)f.inicio=f.etapas[0].id;desenharEtapa(f.etapas[0],0,root,0);"
        "if(typeof completarAvulso==='function')completarAvulso(root);return}"
        "const base=el('div',undefined,'card');root.append(base);",
    ),
    (
        "a aba nao tem atendimento com blocos",
        # ancora curta e estavel: o resto da assinatura pode mudar sem quebrar o gerador
        "function desenharEtapa(e,i,pai,nivel,vinculo){if(nivel>100)return;",
        "function desenharEtapa(e,i,pai,nivel,vinculo){if(nivel>100)return;"
        "const atendendo=window.abaAvulsa?false:usandoAtendimento;",
    ),
    (
        "a aba nao da nome a um card de menu",
        "if(usandoAtendimento){const campoNome=",
        "if(atendendo){const campoNome=",
    ),
    (
        "cabecalho do bloco usa a variavel local",
        "if(usandoAtendimento&&!e.interno){const alternar=",
        "if(atendendo&&!e.interno){const alternar=",
    ),
    (
        "botoes de menu/regra somem na aba",
        " if(usandoAtendimento&&e.modoRamo!=='TAREFAS'){",
        " if(atendendo&&e.modoRamo!=='TAREFAS'){",
    ),
    (
        # 10/12, 23:05: o card de dentro e' criado pelo vinculo da opcao do pai. Na aba avulsa nao
        # ha atendimento, entao a mesma linha tem de ler `atendendo` -- senao o const global cai em
        # TDZ e a aba inteira morre antes de desenhar qualquer card.
        "o vinculo do card de dentro le a variavel local",
        "if(usandoAtendimento&&vinculo){",
        "if(atendendo&&vinculo){",
    ),
    (
        "destino da localizacao na aba",
        "else vincular(a,'destino',select(box,tr('Enviar localização para')",
        "else if(window.abaAvulsa){box.append(el('p',tr('A localização vai para os destinatários da lista \"Quem vai receber\", no topo da tela.'),'muted'))}"
        "else vincular(a,'destino',select(box,tr('Enviar localização para')",
    ),
    (
        "destino das tarefas na aba",
        "}else vincular(a,'destino',select(box,tr(a.tipo==='IMAGEM'?'Enviar imagem para'",
        "}else if(window.abaAvulsa){box.append(el('p',tr('Os destinatários são os da lista \"Quem vai receber\", no topo da tela.'),'muted'))}"
        "else vincular(a,'destino',select(box,tr(a.tipo==='IMAGEM'?'Enviar imagem para'",
    ),
    # 1.1.93: nao ha mais + flutuante na tela de regras (a porta do perfil leva a uma tela
    # onde criar e' a ultima linha da lista), entao este patch saiu da lista.
    (
        "sem carregar perfis na aba",
        "render();if(window.FluxosBridge){if(window.FluxosBridge.carregarTudo)window.FluxosBridge.carregarTudo();else window.FluxosBridge.carregar();if(window.FluxosBridge.contarAtendimentos)window.FluxosBridge.contarAtendimentos()}",
        "render();if(!window.abaAvulsa&&window.FluxosBridge){if(window.FluxosBridge.carregarTudo)window.FluxosBridge.carregarTudo();else window.FluxosBridge.carregar();if(window.FluxosBridge.contarAtendimentos)window.FluxosBridge.contarAtendimentos()}",
    ),
]


def aplicar(html: str) -> str:
    for nome, de, para in PATCHES:
        n = html.count(de)
        if n != 1:
            sys.exit(f"[gerar_avulsas] patch '{nome}' casou {n}x no editor (esperado 1).\n"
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
    i = html.find("function buscarCatalogo(")
    j = html.find("function mostrarBloqueados(", i)
    if i < 0 or j < 0:
        sys.exit("[gerar_avulsas] não achei o bloco do seletor no editor")
    html = html[:i] + seletor + "\n" + html[j:]

    # 4) patches da aba
    html = aplicar(html)

    # 5) camada da aba no fim do script
    fim = "</script></body></html>"
    corte = html.rfind(fim)
    if corte < 0:
        sys.exit("[gerar_avulsas] editor sem fecho </script></body></html>")
    return html[:corte] + extra + "\n" + html[corte:]


def main() -> None:
    novo = gerar()
    # Guardas de conteudo: a aba e o editor com uma camada em volta. Se a lista de
    # tipos de grupo do editor nao chegou na aba, o painel de grupo some em silencio.
    if "const TIPOS_GRUPO=['GRUPO_IMAGEM','GRUPO_NOME','GRUPO_ANUNCIO','GRUPO_SAIR','GRUPO_RESTRICAO','GRUPO_TOPICO'];" not in novo:
        raise SystemExit("[gerar_avulsas] a lista TIPOS_GRUPO do editor nao chegou na aba")
    # Todo tipo do seletor precisa sobreviver ao clique. A aba troca o ramo de
    # destino pelo aviso "Tarefa antiga", entao a lista do editor tem de chegar la.
    # A cadeia de paineis da aba e um else-if unico: se um tipo de grupo ficar de
    # fora dela, a tarefa abre com "Tarefa antiga indisponivel" (1.0.30).
    if "TIPOS_GRUPO.indexOf(a.tipo)>=0){grupoDaTarefa(box,a)}" not in novo:
        raise SystemExit("[gerar_avulsas] a cadeia da aba precisa aceitar todos os TIPOS_GRUPO")
    if "const TIPOS_DE_TAREFA=" not in novo or "...TIPOS_GRUPO]" not in novo:
        raise SystemExit("[gerar_avulsas] a lista TIPOS_DE_TAREFA do editor nao chegou na aba")
    if novo.count("const TIPOS_GRUPO=") != 1:
        raise SystemExit("[gerar_avulsas] lista TIPOS_GRUPO duplicada na aba")
    # A raiz acompanha a largura e tem teto (clamp), para nao crescer sem limite
    # em tela larga. O valor antigo (1.5vw puro) deixou de ser aceito.
    if "html{font-size:clamp(5.2px,1.5vw,6.6px)}" not in novo or "font-size:2vw" in novo:
        raise SystemExit("[gerar_avulsas] a aba precisa usar a raiz com teto (clamp) do app")
    AVULSO.write_text(novo, encoding="utf-8")
    print(f"[gerar_avulsas] {AVULSO.relative_to(RAIZ)} — {AVULSO.stat().st_size} bytes")


if __name__ == "__main__":
    main()
