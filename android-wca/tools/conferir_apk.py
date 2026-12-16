# -*- coding: utf-8 -*-
"""Conferencia do APK publicado: o que esta' no repositorio tem de estar no arquivo.

    python3 android-wca/tools/conferir_apk.py 1.1.77

Baixa o release WCA-<versao>.apk, confere o SHA-256 contra o SHA256SUMS.txt do proprio
release, abre o zip e verifica conteudo de verdade: assets empacotados, texto dentro do
classes.dex e o versionName gravado no AndroidManifest binario. Nao confia em log de CI.

O SHA divergente encerra na hora (baixar o arquivo errado nao vale checagem nenhuma); as
demais contas sao acumuladas e listadas no fim, com o total de conferencias feitas.
"""
from __future__ import annotations

import hashlib
import io
import json
import pathlib
import re
import sys
import urllib.request
import zipfile

ORG = 'multihubandredye-prog'
REPO = 'WCA-APK'
API = 'https://api.github.com/repos/%s/%s' % (ORG, REPO)
RAIZ = pathlib.Path(__file__).resolve().parents[1]
# 16/12, 20:31: com o teste vencido o botao INICIAR API estava barrado, mas a tela dizia
# "ainda nao iniciada pelo aplicativo". As quatro linhas abaixo sao o motivo em cada caso.
RAZOES_LICENCA = (
    'Período de teste expirado. Ative o Premium para continuar.',
    'Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'Não foi possível verificar a licença local.',
)
COMBINADAS = tuple('API OFFLINE — ' + r for r in RAZOES_LICENCA)
AVISOS_DO_SERVICO = (
    'API online; renove a licença para enviar.',
    'API indisponível; nova tentativa em breve.',
    'API indisponível; verificando novamente.',
)
GUIA_BLOQUEIO = (
    'Reinstalar o aplicativo não reativa o período de teste',
    'a API continua subindo normal',
)
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')


CHAVE_ENGENAGEM = ('Cada linha da lista de perfis tem o ícone de engrenagem: são as propriedades '
               'daquele perfil, não do aplicativo. Fechar o cartão grava o que foi marcado.')
# a frase da guia que apresenta {notif_unread} (16/12, 18:43). Literal de proposito:
# o cheque roda contra o apk, nao contra a arvore.
D_CHAVE_CONTAGEM = (
    "{notif_unread}: o número de mensagens que o aplicativo deixou "
    "marcado dentro do título, entre parênteses — o 135 de “Divulgação "
    "02 (135 mensagens)”. Fica vazio quando o aviso não traz contagem "
    "nenhuma."
)

CHAVE_GRUPO = ('{notif_group}: true quando o aviso é a linha de resumo que o Android junta do chat, '
               'false quando é um aviso individual.')
# A frase da guia que explica como o resumo passou a ser reconhecido (16/12, 18:08).
# Literal de proposito: o cheque roda contra o apk, nao contra a arvore.
D_CHAVE_RESUMO = (
    "Nem todo aparelho que marca um aviso como grupo está mostrando um "
    "resumo: em ROM que agrupa por conversa, toda mensagem de chat chega "
    "marcada. Por isso o WCA só ignora o aviso marcado quando o texto "
    "dele é uma contagem — número e palavra de mensagem, nada mais. Um "
    "aviso que deixou de acionar com a chave ligada volta quando você "
    "desliga."
)

CHAVE_FILTROS = ('Se o WCA recebeu e não fez nada, o motivo está nos filtros do perfil: aplicativo, '
                 'onde procurar, texto, dias e horários, Só notificações novas e Ignorar o resumo do '
                 'grupo. Os avisos que chegam continuam registrados no aparelho (os últimos cinco, com '
                 'o resultado de cada um), mas o cartão do gatilho não lista mais essa trilha.')


def token() -> str:
    p = pathlib.Path('/home/user/uploads/Token.txt')
    return p.read_text().strip() if p.is_file() else ''


def abrir(url: str, tok: str = '', bruto: bool = False) -> bytes:
    r = urllib.request.Request(url)
    if tok:
        r.add_header('Authorization', 'Bearer ' + tok)
    r.add_header('Accept', 'application/octet-stream' if bruto else 'application/vnd.github+json')
    return urllib.request.urlopen(r, timeout=600).read()


def release(v: str, tok: str) -> dict:
    return json.loads(abrir('%s/releases/tags/%s' % (API, v), tok).decode())


def asset(v: str, tok: str, sufixo: str) -> bytes:
    assets = release(v, tok).get('assets', [])
    for a in assets:
        if a['name'].endswith(sufixo):
            return abrir(a['url'], tok, bruto=True)
    raise SystemExit('release %s sem asset *%s (%s)' % (v, sufixo, [a['name'] for a in assets]))


def dex_blob(z: zipfile.ZipFile) -> bytes:
    """Todos os *.dex concatenados: as strings do Kotlin ficam legiveis no dex."""
    buf = io.BytesIO()
    for nome in z.namelist():
        if nome.endswith('.dex'):
            buf.write(z.read(nome))
    return buf.getvalue()


def tem(blob: bytes, texto: str) -> bool:
    """UTF-8 (dex) e UTF-16 (AndroidManifest binario)."""
    return (texto.encode('utf-8') in blob) or (texto.encode('utf-16-le') in blob)


def principal(v: str) -> int:
    tok = token()
    dados = asset(v, tok, '.apk')
    sha = hashlib.sha256(dados).hexdigest()
    soma = asset(v, tok, 'SHA256SUMS.txt').decode()
    esperado = next((l.split()[0] for l in soma.splitlines()
                     if len(l.split()) == 2 and l.split()[1].endswith('.apk')), None)
    if esperado != sha:
        print('SHA-256 DIVERGENTE: SHA256SUMS diz %s, o arquivo baixado e %s' % (esperado, sha))
        return 1
    print('apk: %d bytes | sha256 %s (confere com o SHA256SUMS.txt)' % (len(dados), sha))

    z = zipfile.ZipFile(io.BytesIO(dados))
    nomes = set(z.namelist())
    dex = dex_blob(z)
    pagina = z.read('assets/receiver-eventos.html').decode('utf-8')
    recebimento = pagina   # 'pagina' e' reusada pelos lacos das duas abas abaixo
    receiver_html = pagina   # nome fixo: 'pagina' muda de mao adiante
    catalogo = {i: json.loads(z.read('assets/idiomas/%s.json' % i).decode('utf-8')) for i in IDIOMAS}
    linhas = (RAIZ.parent / 'resources/changelog.txt').read_text(encoding='utf-8').splitlines()
    nota_topo = next(l[2:].strip() for l in linhas if l.startswith('\u27aa '))

    feitas, falhas = [], []

    def confere(rotulo: str, ok: bool):
        feitas.append(rotulo)
        if not ok:
            falhas.append(rotulo)

    confere('o dex do apk esta\' no zip', 'classes.dex' in nomes)
    confere('versionName %s gravado no AndroidManifest' % v,
            'AndroidManifest.xml' in nomes and tem(z.read('AndroidManifest.xml'), v))
    confere('a pagina dos RECEBIMENTOS esta empacotada', 'assets/receiver-eventos.html' in nomes)
    for i in IDIOMAS:
        confere('catalogo %s empacotado' % i, 'assets/idiomas/%s.json' % i in nomes)
    confere('a pagina nao mostra mais o lote como se fosse total',
            "rows.length+' / '+total" not in pagina)
    confere('a pagina diz "Mostrando 200 de 2261 avisos"',
            "tr('Mostrando {a} de {b}')" in pagina)
    confere('a linha do contador continua fixa no topo', 'position:sticky' in pagina)
    confere('dentro do aplicativo a frase do lote sobe para o cabecalho',
            'const noApp=!!window.ReceiverBridge' in pagina)
    for i in IDIOMAS:
        chaves = catalogo[i]
        confere('%s com a descricao do contador' % i,
                any(k.startswith('Avisos guardados no hist') for k in chaves))
        confere('%s com o rotulo da contagem parcial' % i, 'Mostrando {a} de {b}' in chaves)
    confere('a nota do topo do changelog esta no catalogo pt do apk', nota_topo in catalogo['pt'])

    # --- cards do menu de atendimento (10/12, 20:30) ---
    editor = avulsas = ''
    for nome in ('assets/tarefas-editor.html', 'assets/tarefas-avulsas.html'):
        confere('%s empacotado' % nome, nome in nomes)
        if nome.endswith('tarefas-editor.html'):
            editor = z.read(nome).decode('utf-8')
        else:
            avulsas = z.read(nome).decode('utf-8')
    ajuda = z.read('assets/ajuda-wca.html').decode('utf-8') if 'assets/ajuda-wca.html' in nomes else ''
    confere('a guia de ajuda esta empacotada', bool(ajuda) and '</html>' in ajuda)
    confere('o card de menu tem campo de nome no editor', "tr('Nome do card')" in editor)
    confere('o titulo do card cita o nome (rotuloCard)', "function rotuloCard(f,e)" in editor)
    confere('o card de dentro e fechavel no editor', "}else if(e.interno){const abrir=button(" in editor)
    confere('a porta unica das regras esta no perfil', "porta.dataset.portaRegras='1'" in editor
            and "'rules-gate'" in editor and 'function abrirTelaMenu()' in editor
            and "tr('ADICIONAR REGRAS')" in editor and "tr('EDITAR REGRAS')" in editor)
    confere('o botao flutuante de criar regra nao volta nunca', "fab.dataset.fabRegra" not in editor
            and '.btn-fab-regra{position:fixed' not in editor)
    confere('criar regra e a ultima linha da lista, sempre plural',
            "criar.dataset.criarRegras='1'" in editor and "tr('+ ADICIONAR REGRAS')" in editor
            and "tr('Adicionar regra')" not in editor)
    confere('nenhuma outra porta sobra no editor', "tr('TELA DO MENU')" not in editor
            and 'class="regra-tela"' not in editor and "regra.dataset.regraTela" not in editor)
    confere('o botao de abrir a tela do card nao volta nunca', 'tm-open' not in editor
            and "tr('ABRIR A TELA DESTA REGRA')" not in editor and 'sairParaFicha' not in editor)
    confere('a tela das regras leva a pagina inteira do card', 'pagina.dataset.telaRegra=focoMenu;' in editor
            and "topo.dataset.regraTopo=e.id;" in editor and ".tm-regra.na-tela" in editor)
    confere('o + de dentro entra no card criado dentro da tela',
            'if(telaMenu&&nova.destino)descerNoMenu(nova.destino)' in editor)
    confere('a dica do card nao promete mais uma tela a mais',
            'abrir a tela dele' not in editor and 'Para abrir a tela dele, toque no card.' not in editor
            and 'Cada opção vira um card dentro deste. Toque no card para abrir as caixas dele' in editor)
    confere('o voltar da camada e nomeado pelo degrau', "tr('Voltar para o card de cima')" in editor
            and "tr('VOLTAR')" in editor and "tr('VOLTAR PARA AS REGRAS')" in editor)
    confere('o + de criar card de dentro mora dentro do card, com nome de escopo',
            "tr('+ ADICIONAR OPÇÃO')" in editor and "tr('+ ADICIONAR SUBMENU')" in editor
            and "mais.dataset.addRegra='1'" in editor and "painel.append(mais);" in editor
            and "cab.append(mais)" not in editor)
    confere('o item de submenu e card com Receber/Enviar no editor',
            "tr('Receber')" in editor and "tr('Enviar')" in editor and '.submenu-card{' in editor)
    confere('a nomenclatura de grupo de respostas saiu do editor',
            "tr('Grupo de responses ')" not in editor and "tr('Grupo de respostas ')" not in editor)
    confere('a avulsa continua sem cards de atendimento',
            'window.abaAvulsa?false:usandoAtendimento' in avulsas)
    for texto in ("tr('Bloco ", "'+ BLOCO'", 'REMOVER BLOCO', 'Bloco inicial'):
        confere('editor sem o rotulo antigo %r' % texto, texto not in editor)
        confere('avulsa sem o rotulo antigo %r' % texto, texto not in avulsas)
    for i in IDIOMAS:
        chaves = catalogo[i]
        confere('%s com o rotulo Nome do card' % i, 'Nome do card' in chaves)
        confere('%s com + GRUPO DE RESPOSTAS' % i, '+ GRUPO DE RESPOSTAS' in chaves)
        confere('%s com a nota da 1.1.78' % i, nota_topo in chaves)
    # --- 1.1.91 (prints de 12/12, 16:24-16:49) ---
    confere('o editor tem a tela cheia das regras', ".tela-menu{position:fixed;inset:0" in editor
            and 'function abrirTelaMenu()' in editor and 'function fecharTelaMenu()' in editor)
    confere('a avulsa tem a tela cheia junto', '.tela-menu{position:fixed;inset:0' in avulsas
            and 'function abrirTelaMenu()' in avulsas and 'function fecharTelaMenu()' in avulsas
            and "tr('TELA DO MENU')" not in avulsas and "fab.dataset.fabRegra" not in avulsas)
    confere('o painel da secao diz de qual card e', "painel.dataset.painelDe=e.id;" in editor
            and 'painel.dataset.painelDe=e.id;' in avulsas)
    confere('as notas amarelas sairam das duas telas',
            'guia-aviso' not in editor and 'guia-aviso' not in avulsas)
    confere('o selo de card sem resposta nao volta para a lista',
            ",'rule-aviso'" not in editor and ",'rule-aviso'" not in avulsas)
    confere('o aviso depois de salvar cita o que falta (tarefa, nao resposta)',
            "tr('Perfil salvo. Ainda sem função:')" in editor
            and "tr('Perfil salvo. Ainda sem resposta:')" not in editor)
    confere('os toggles do perfil tem tamanho proprio', '.option{font-size:1.8rem' in editor
            and '.option{font-size:1.8rem' in avulsas)
    for texto in ('ADICIONAR REGRAS', 'EDITAR REGRAS', '+ ADICIONAR REGRAS',
                  'Abrir as regras em uma tela separada', 'Voltar para o card de cima',
                  'Toque em uma regra para ver as opções de dentro.', 'Tela do menu',
                  'Perfil salvo. Ainda sem função:'):
        for i in IDIOMAS:
            confere('%s com a chave %s' % (i, texto[:22]), texto in catalogo[i])
    confere('dex com o aviso fresco do corte', tem(dex, 'avisoDoCiclo'))
    # --- 1.1.92 (prints de 11/12, 18:04 e 18:05) ---
    # A porta da tela cheia tem de estar no card da lista (nao só dentro da tela do card) e as
    # confirmacoes do perfil tem de ser uma camada do documento: no aparelho do usuario a janela
    # HTML do 1.1.91 nao abriu nenhuma vez, entao nada aqui pode depender de caixa nativa.
    for nome, pagina in (('editor', editor), ('avulso', avulsas)):
        confere('%s abre a caixa na propria pagina' % nome,
                'function confirmarJanela(titulo,texto,rotulo,acao,perigo)' in pagina
                and "box.append(el('h2',titulo),el('p',texto),botoes)" in pagina)
        confere('%s nao tem porta nenhuma dentro dos cards' % nome,
                "tr('TELA DO MENU')" not in pagina and 'class="regra-tela"' not in pagina
                and 'regraTela' not in pagina and 'btn-fab-regra' not in pagina)
        confere('%s nao pede mais confirmacao ao Android no perfil' % nome,
                'cp.onchange=()=>{if(cp.checked){cp.checked=false;confirmarJanela(' in pagina
                and 'function excluir(f){if(gravando)return;' in pagina)
    confere('a avulsa carrega a tela das regras mas nunca a desenha',
            'function abrirTelaMenu()' in avulsas and "porta.dataset.portaRegras='1'" in avulsas
            and 'const naLista=usandoAtendimento&&!window.abaAvulsa;' in avulsas
            and 'const naLista=usandoAtendimento&&!window.abaAvulsa;' in editor)

    for texto in ('CONFIRMAR',):
        for i in IDIOMAS:
            confere('%s com a chave %s' % (i, texto[:22]), texto in catalogo[i])
    confere('dex com o titulo da caixa de confirmacao', tem(dex, 'Confirmação'))
    # 12/12: o "5000 / 5000" parado. Os tres nomes abaixo so' existem no dex se o ciclo
    # fechar de verdade -- na escrita (recomecarComOUltimo) e na leitura (fecharCicloSeCheio).
    for texto in ('RECEBIMENTOS WCA', 'Avisos guardados no hist', 'capacidade',
                  'trimmed-bytes', 'trimmed-rows', 'historico.json',
                  'reset-5000', 'recomecarComOUltimo', 'fecharCicloSeCheio',
                  'o histórico chegou a 5.000 avisos e recomeçou'):
        confere('dex com a string %r' % texto[:34], tem(dex, texto))

    # --- 1.1.95: a pessoa cria a propria variavel (aba MINHAS VARIÁVEIS, guardada no aparelho) ---
    # Duas pontas do mesmo fio: a janela nos dois HTML e o que o Kotlin guarda e troca. Checar
    # so' o HTML deixou passar, em outras versoes, uma janela que gravava no nada.
    for nome, pagina in (('editor', editor), ('avulso', avulsas)):
        confere('%s tem a aba MINHAS VARIÁVEIS da janela' % nome,
                'dataset.varAba=id' in pagina and 'dataset.varPainel=' in pagina
                and "tr('MINHAS VARIÁVEIS')" in pagina and 'ponteVariaveis()' in pagina)
        confere('%s cria, edita e remove variavel pela mesma janela' % nome,
                "dataset.varCampo='nome'" in pagina and 'dataset.varCriar=' in pagina
                and 'dataset.varRemover=' in pagina and 'dataset.varEditar=' in pagina
                and 'varPropriasGravar(' in pagina)
        confere('%s nao oferece variavel de aviso na aba ENVIOS' % nome,
                'if(!naAvulsa)abas.append(abaEvento);' in pagina
                # o botao da aba do evento existe, mas trocar para ele na aba ENVIOS nao faz nada
                and "&&naAvulsa)return" in pagina.replace(' ', ''))
    confere('dex com a chave das variaveis no aparelho', tem(dex, 'variaveis_proprias'))
    confere('dex com o arquivo de preferencias certo', tem(dex, 'configuracoes_aplicativo'))
    confere('dex com a ponte javascript das variaveis',
            tem(dex, 'variaveisProprias') and tem(dex, 'gravarVariaveisProprias'))
    for texto in ('O limite de 50 variáveis próprias foi atingido.',
                  'Não foi possível guardar as variáveis.'):
        confere('dex com a recusa %r' % texto[:30], tem(dex, texto))
    for texto in ('Minhas variáveis', 'MINHAS VARIÁVEIS', 'VARIÁVEIS DO EVENTO',
                  'Variável guardada no aparelho.', 'text_message_show'):
        for i in IDIOMAS:
            confere('%s com a chave %s' % (i, texto[:22]), texto in catalogo[i])

    # --- 1.1.96 (print das 23:56): a janela das criadas em duas colunas, nao em parede ---
    # O pedido foi de tamanho: 50 nomes nao podem virar 3.909 pixels de rolagem. As checagens vao
    # no arquivo empacotado -- foi la dentro que um comentario de CSS mal fechado deixou regras
    # mortas por tres versoes, entao a varredura de comentario tambem roda aqui.
    for nome, pagina in (('editor', editor), ('avulso', avulsas)):
        confere('%s lista as criadas em grade larga o suficiente para duas colunas' % nome,
                '.var-minhas{display:grid;grid-template-columns:repeat(auto-fill,minmax(26rem,1fr))' in pagina
                and '.var-coluna' not in pagina)
        confere('%s esconde EDITAR e REMOVER ate o cartao abrir' % nome,
                '.var-acoes{display:none;' in pagina
                and ".var-row[data-var-aberta='1'] .var-acoes{display:flex}" in pagina
                and 'function alternarGestao(' in pagina and 'function fecharGestao(' in pagina)
        confere('%s corta o texto e devolve o inteiro' % nome,
                '.var-uso{margin:0;color:#a8bdc1;font-size:1.28rem;line-height:1.35;white-space:nowrap;'
                'overflow:hidden;text-overflow:ellipsis}' in pagina and "usoTxt.title=String(p.valor" in pagina)
        confere('%s cria variavel numa linha so' % nome,
                '.var-nova{display:grid;grid-template-columns:repeat(auto-fit,minmax(24rem,1fr))' in pagina
                and 'recadoValor.hidden=true;' in pagina)
        confere('%s segue a aba no pe da janela sem engolir o contador' % nome,
                'const RODAPE_MINHAS=' in pagina and 'function ajustarRodape()' in pagina
                and 'rodape.append(conta)}' in pagina and 'ajustarRodape();filtrar()' in pagina.replace(' ', ''))
        blocos = re.findall(r'<style[^>]*>(.*?)</style>', pagina, re.S)
        limpo = True
        for bloco in blocos:
            aberto, i = False, 0
            while i < len(bloco):
                par = bloco[i:i + 2]
                if par == '/*':
                    limpo = limpo and not aberto
                    aberto = True
                    i += 2
                    continue
                if par == '*/':
                    limpo = limpo and aberto
                    aberto = False
                    i += 2
                    continue
                if par == '//' and not aberto:
                    limpo = False
                i += 1
            limpo = limpo and not aberto
        confere('%s nao tem comentario de CSS aberto, solto ou barra dupla' % nome,
                limpo and blocos and any('.submenu-card{' in b for b in blocos))
    for i in IDIOMAS:
        confere('%s com o rotulo do botao de gerenciar o cartao' % i, 'Gerenciar variável' in catalogo[i])

    # --- gatilho "Notificacao de aplicativo" (15/12) ---
    manifesto = z.read('AndroidManifest.xml')
    confere('o servico que recebe as notificacoes esta no apk',
            tem(manifesto, '.tarefas.ServicoNotificacoes'))
    confere('o servico so' + ' aceita o bind do sistema',
            tem(manifesto, 'android.permission.BIND_NOTIFICATION_LISTENER_SERVICE'))
    confere('a acao do intent-filter do ouvinte esta no apk',
            tem(manifesto, 'android.service.notification.NotificationListenerService'))
    confere('QUERY_ALL_PACKAGES esta no apk (a lista de apps do seletor)',
            tem(manifesto, 'android.permission.QUERY_ALL_PACKAGES'))
    for nome in ('NotificacoesApp', 'ServicoNotificacoes', 'receberNotificacao',
                 'processarNotificacao', 'notificacaoCasa', 'notificacaoNovos'):
        confere('o dex tem %s' % nome, tem(dex, nome))
    confere('o editor oferece o cartao de notificacao', "g.tipo==='NOTIFICACAO'" in editor
            and "'Notificação de aplicativo'" in editor)
    confere('a lista de aplicativos vem da ponte do editor',
            'appsInstalados' in editor and tem(dex, 'appsInstalados'))
    # 16/12: o aplicativo se escolhe num seletor com icone, e o acesso as notificacoes
    # entrou na lista de permissoes da primeira abertura.
    confere('o seletor de aplicativo esta no editor e na aba ENVIOS',
            'abrirSeletorApps' in editor and '.app-overlay{' in editor
            and 'abrirSeletorApps' in avulsas and 'ABRIR AJUSTES' not in editor)
    confere('a ponte devolve o icone de cada aplicativo', tem(dex, 'iconeAplicativo') and 'iconeAplicativo' in editor)
    confere('a lista marca o que abre alguma coisa', tem(dex, 'lancavel'))
    confere('o acesso as notificacoes e pedido na tela inicial',
            tem(dex, 'PERMITIR ACESSO ÀS NOTIFICAÇÕES') and tem(dex, 'usadaEmAlgumPerfil'))
    # 16/12, segunda cobrança no aparelho: o Flash de um perfil de notificação não rodava
    # (a agenda de ocorrências só conhecia envios) e nada dizia se o aviso tinha chegado.
    confere('a tarefa de tela roda na ocorrência do aviso',
            tem(dex, 'mostrarDoAviso') and tem(dex, 'montarDoAviso'))
    confere('o ouvinte conta os avisos que chegaram', tem(dex, 'wca_avisos_recentes')
            and tem(dex, 'registrarAviso') and tem(dex, 'avisosRecentes'))
    confere('o app pede a reconexao do ouvinte depois do update',
            tem(dex, 'requestRebind') and tem(dex, 'onListenerDisconnected'))
    confere('as variaveis do aviso estao nas duas paginas',
            '{notif_title}' in editor and '{notif_title}' in avulsas)
    # 16/12, terceira cobranca no aparelho (o print da "Caixa de Diálogo" do Tasker): o Flash
    # do perfil passou a ter titulo e texto proprios, e as variaveis do aviso entraram na janela.
    confere('o flash do perfil carrega o texto livre',
            tem(dex, 'flashTitulo') and tem(dex, 'flashTexto')
            and "a.flashTitulo" in editor and "a.flashTitulo" in avulsas)
    confere('a janela de variaveis conhece o aviso',
            'VARIAVEIS_DO_AVISO' in editor and 'VARIAVEIS_DO_AVISO' in avulsas
            and "g.tipo==='NOTIFICACAO'" in editor)
    confere('{notif_time} virou hora de relogio', tem(dex, 'notif_datetime') and 'notif_datetime' in editor)
    # 16/12, 18:43: o contador de nao lidas saiu do titulo e virou variavel
    confere('{notif_unread} sai do titulo e tem campo proprio',
            tem(dex, 'separarContagemDoTitulo') and tem(dex, 'notif_unread')
            and 'notif_unread' in editor and 'notif_unread' in avulsas
            and D_CHAVE_CONTAGEM in ajuda and D_CHAVE_CONTAGEM in catalogo['pt'])
    # 16/12, 19:24, print da janela: "as variaveis estao em portugues, voce deveria ter deixado
    # todas em ingles". O nome ensinado e' ingles, mas o apelido em portugues tem de continuar
    # dentro do APK -- cartao escrito antes nao pode virar texto literal na tela do celular.
    confere('o apelido do aviso em portugues continua no APK',
            all(tem(dex, n) for n in ('notif_titulo', 'notif_texto', 'notif_pacote', 'notif_grupo',
                                      'notif_nao_lidas', 'notif_data_hora'))
            and 'notif_titulo' not in editor and 'notif_titulo' not in avulsas
            and 'notif_data_hora' not in ajuda)
    confere('a janela ensina somente o nome ingles',
            all(("['%s'," % n) in editor for n in
                ('notif_package', 'notif_title', 'notif_text', 'notif_lines', 'notif_category',
                 'notif_group', 'notif_unread', 'notif_time', 'notif_date', 'notif_datetime',
                 'notif_app', 'notif_sub')))
    # 16/12, 20:55: com o teste vencido o processo nao subia, a caixa de cadastro sumia e o pedido
    # de Premium (identificado pelo numero principal) ficava sem caminho. O bloqueio passou a ser do
    # uso, por rota -- entao as linhas "API OFFLINE — <licenca>" nao podem mais existir no catalogo,
    # e o gate por rota tem de estar dentro do APK.
    # 16/12, 00:31: com a licenca vencida o evento ainda entrava no historico, virava aviso na
    # barra, acendia o Flash e o perfil de horario rodava. As portas agora sao quatro, e o codigo
    # de recusa tem de estar no APK e na tela.
    confere('as portas do whatsapp fecham sem licenca',
            tem(dex, 'licencaTrava') and tem(dex, 'LICENCA_VENCIDA') and
            all(tem(dex, n) for n in ('ServidorReceiver', 'GerenciadorFluxos')) and
            all('Licença vencida; renove o Premium para o WCA agir.' in catalogo[i] for i in IDIOMAS)
            and 'LICENCA_VENCIDA' in receiver_html and 'a API continua subindo normal' in ajuda)
    confere('a licenca barra o uso e nao o aplicativo',
            all(razao in catalogo[i] for i in IDIOMAS for razao in RAZOES_LICENCA)
            and not any(linha in catalogo['pt'] for linha in COMBINADAS)
            and all(aviso in catalogo[i] for i in IDIOMAS for aviso in AVISOS_DO_SERVICO)
            and tem(dex, 'exigirLicenca') and tem(dex, 'rotaDePreparo') and tem(dex, 'ultimoMotivo')
            and all(frase in ajuda for frase in GUIA_BLOQUEIO))
    confere('o flash de segundos em branco salva', "a.tipo!=='FLASH'" in editor)
    # 16/12, quarta cobranca no aparelho: tempo de espera e nota por perfil, propriedades na
    # lista (nao dentro de EDITAR PERFIL) e a marcacao por toque longo que nao pegava.
    confere('o perfil guarda o tempo de espera', tem(dex, 'atrasoSegundos')
            and 'atrasoSegundos' in editor and 'atrasoSegundos' in avulsas)
    confere('a espera agenda sem segurar a fila do motor', tem(dex, 'processarAgendado')
            and tem(dex, 'ADIADO'))
    confere('o perfil guarda a nota', tem(dex, 'comentario')
            and "tr('Comentários')" in editor and "tr('Comentários')" in avulsas)
    confere('a nota e o tempo passam pelo validador',
            tem(dex, 'A nota do perfil passa de 500 caracteres.')
            and 'Math.min(3600,' in editor and ".slice(0,500)" in editor
            and "campoSegundos.max='3600'" in editor)
    confere('o tempo marcado volta na lista', 'tempoDeEsperaLegivel' in editor
            and 'tempoDeEsperaLegivel' in avulsas and "tr('min')" in editor and "tr('h')" in editor)
    confere('as propriedades moram na lista de perfis',
            "tr('Propriedades do perfil')" in editor and 'prop-icone' in editor
            and 'prop-icone' in avulsas and 'Propriedades do perfil' in catalogo['pt'])
    confere('o botao propriedades saiu de dentro do editar perfil',
            "tr('PROPRIEDADES DO PERFIL'), abrirPropriedades" not in editor)
    confere('fechar o cartao das propriedades grava a passada',
            'fecharJanela(fundo);gravar()' in editor and 'fecharJanela(fundo);gravar()' in avulsas)
    barra = editor.split('function barraSelecao(){', 1)[1].split('\nfunction ')[0]
    confere('a barra da marcacao tem as tres acoes em lote',
            "button(tr('ATIVAR')" in barra and "button(tr('DESATIVAR')" in barra
            and "button(tr('EXCLUIR'),()=>excluirSelecionados()" in barra
            and 'function excluirSelecionados' in editor and 'function marcarTodos' in editor)
    confere('a barra da marcacao nao tem botao SAIR', "tr('SAIR')" not in editor
            and 'const cabProp=' not in editor)
    confere('o toque longo marca a linha', 'setTimeout(reconhecer,420)' in editor
            and "row.addEventListener('touchstart',esperar,{passive:true})" in editor
            and "row.addEventListener('touchmove',mover,{passive:true})" in editor
            and "row.addEventListener('contextmenu',ev=>{ev.preventDefault()" in editor
            and '>12' in editor and 'setTimeout(reconhecer,420)' in avulsas)
    confere('a linha nao seleciona texto nem chama o menu do android',
            '.profile-row,.profile-row *{-webkit-user-select:none' in editor
            and '-webkit-touch-callout:none' in editor)
    confere('o voltar do Android desfaz a marcacao antes de fechar',
            tem(dex, 'tratarVoltarEmJanelas')
            and 'voltarEditor(){if(selecionados){sairSelecao();return true}' in editor
            and 'voltarEditor(){if(selecionados){sairSelecao();return true}' in avulsas)
    # 16/12: o resumo do grupo ("7 novas mensagens") acionava o perfil uma segunda vez por aviso.
    confere('o ouvinte ve o resumo do grupo', tem(dex, 'isGroup') and tem(dex, 'notif_group')
            and 'notif_group' in editor and 'notif_group' in avulsas)
    confere('o motor conhece a chave do resumo', tem(dex, 'notificacaoSemGrupo'))
    # 16/12, 18:08, no aparelho: a marca do Android sozinha calava o perfil inteiro em ROM que
    # agrupa por conversa. Quem decide o resumo passou a ser o nucleo, olhando a contagem.
    confere('o resumo do grupo e decidido pelo texto, nao so pela marca',
            tem(dex, 'pareceResumo') and tem(dex, 'VOCAB_RESUMO')
            and D_CHAVE_RESUMO in ajuda and D_CHAVE_RESUMO in catalogo['pt'])
    confere('a chave do resumo esta no cartao do gatilho',
            "tr('Ignorar o resumo do grupo')" in editor and 'notificacaoSemGrupo' in editor
            and 'Ignorar o resumo do grupo' in catalogo['pt'])
    # 16/12, 16:45: a lista saiu do cartao (registro continua no aparelho)
    confere('o cartao do gatilho nao lista mais os avisos recebidos',
            'app-trilho' not in editor and 'AVISOS RECEBIDOS PELO WCA' not in editor
            and 'app-trilho' not in avulsas and 'AVISOS RECEBIDOS PELO WCA' not in avulsas
            and 'function avisosDoOuvinte()' not in editor)
    # 16/12, 16:45: "Ignorar o resumo do grupo deveria ser marcado por padrao" -- a chave vem
    # ligada no cartao novo, no cartao aberto e nos dois leitores kotlin do rascunho guardado.
    confere('o filtro do resumo vem ligado por padrao',
            'cg.checked=g.notificacaoSemGrupo!==false;' in editor
            and 'g.notificacaoNovos=true;g.notificacaoSemGrupo=true;' in editor
            and 'g.notificacaoSemGrupo=not?g.notificacaoSemGrupo!==false:false;' in editor
            and 'cg.checked=g.notificacaoSemGrupo!==false;' in avulsas)
    # ...e a lista de variaveis mudou de lugar: a tela nao, a guia sim
    confere('as variaveis do aviso moram na guia',
            'Nas tarefas use' not in editor and 'Nas tarefas use' not in avulsas
            and '{notif_group}' in ajuda and '{notif_datetime}' in ajuda
            and all(CHAVE_GRUPO in catalogo[i] for i in IDIOMAS))
    # 16/12, print das duas telas: o icone de propriedades era uma bolinha preta e o cartão
    # de propriedades ficava atras do teclado.
    confere('o icone de propriedades e uma engrenagem desenhada',
            "engrenagem:'<circle cx=\"12\" cy=\"12\" r=\"3\"/>" in editor
            and "relogio.append(icone('engrenagem'))" in editor
            and 'fill:none;stroke:currentColor' in editor
            and "relogio.append(icone('engrenagem'))" in avulsas)
    confere('o cartao de propriedades sobe para o teclado',
            ".select-overlay.prop-overlay{align-items:flex-start;overflow:auto" in editor
            and 'body.wca-digitando .select-overlay.prop-overlay{padding-top:1rem}' in editor
            and 'body.wca-digitando .select-overlay.prop-overlay .prop-cartao{max-height:46vh}' in editor
            and '.prop-nota{min-height:9rem;resize:vertical}' in editor
            and "fundo.classList.add('prop-overlay');dialogo.classList.add('prop-cartao');" in editor
            and 'body.wca-digitando .select-overlay.prop-overlay{padding-top:1rem}' in avulsas)
    confere('a guia do apk cobre o que mudou', 'Marcar vários perfis de uma vez' in ajuda
            and 'Ajustes, Aplicativos, Acesso especial' in ajuda
            and 'Propriedades do perfil: tempo de espera e comentários' in ajuda
            and 'O resumo do grupo e a re-postagem do mesmo aviso eram as duas linhas' in ajuda
            and 'espera 45 s' in ajuda and 'não lista mais essa trilha' in ajuda
            and 'o ícone de engrenagem' in ajuda
            and ajuda.count('<details>') == ajuda.count('</details>'))
    for i in IDIOMAS:
        confere('%s com o rotulo do gatilho de notificacao' % i, 'Notificação de aplicativo' in catalogo[i])
        confere('%s com a nota do acesso as notificacoes' % i,
                'Onde procurar' in catalogo[i] and 'Só notificações novas' in catalogo[i])
        confere('%s com a espera, a nota e a engrenagem da lista' % i,
                'Tempo de espera (segundos)' in catalogo[i] and 'Comentários' in catalogo[i]
                and 'Propriedades do perfil' in catalogo[i]
                and CHAVE_ENGENAGEM in catalogo[i]
                and 'Ignorar o resumo do grupo' in catalogo[i]
                and '0 = roda na hora' in catalogo[i]
                and CHAVE_FILTROS in catalogo[i])
    # cada frase da guia e uma chave do catalogo: o portao corta a guia em todo tag
    frases = [k for k in catalogo['pt'] if 'resumo do grupo' in k or 'botão voltar do Android' in k
              or k.startswith('Marcar vários perfis') or k.startswith('Propriedades do perfil:')]
    confere('as frases novas da guia passam de 7', len(frases) >= 7)
    for i in IDIOMAS:
        confere('%s com todas as frases novas da guia' % i, all(k in catalogo[i] for k in frases))
        confere('%s com o cartao maleavel do flash' % i,
                'O aviso que chegou' in catalogo[i] and 'Título do cartão (opcional)' in catalogo[i]
                and 'Texto do cartão (opcional)' in catalogo[i])

    # 16/12, quarta cobranca no aparelho (o print das "Propriedades do Perfil" do Tasker e a
    # lista com dez perfis): tempo de espera por perfil e marcacao em massa por toque longo.
    confere('o tempo de espera do perfil chega ao android',
            tem(dex, 'atrasoSegundos') and tem(dex, 'ADIADO'))
    confere('a espera e remarcarada sem dormir a fila do motor',
            tem(dex, 'newSingleThreadScheduledExecutor') and tem(dex, 'adiar')
            and tem(dex, 'rodarOcorrencia'))
    confere('as propriedades do perfil estao nas duas paginas',
            all(t in editor and t in avulsas for t in ('janelaPropriedades', 'prop-abrir', 'prop-cab')))
    confere('o cartao do perfil tem o relogio de propriedades',
            "tr('Tempo de espera (segundos)')" in editor and "tr('Comentários')" in avulsas)
    confere('a marcacao em massa esta nas duas paginas',
            all(t in editor and t in avulsas for t in ('entrarSelecao', 'barraSelecao',
                                                       'marcarTodos', 'excluirSelecionados')))
    confere('o toque longo sai da linha do perfil',
            "row.addEventListener('pointerdown',esperar)" in editor
            and "row.addEventListener('pointerdown',esperar)" in avulsas)
    confere('o tempo marcado aparece na lista',
            "tr('espera')" in editor and 'tempoDeEsperaLegivel' in avulsas)
    confere('o historico sabe o que e a espera', "ADIADO:'Aguardando o tempo de espera do perfil.'" in recebimento)
    for i in IDIOMAS:
        confere('%s com as propriedades do perfil' % i,
                'Propriedades do perfil' in catalogo[i] and 'Tempo de espera (segundos)' in catalogo[i])
        confere('%s com a barra de marcacao' % i,
                'SELECIONADOS' in catalogo[i] and 'ATIVAR' in catalogo[i]
                and 'Excluir os perfis selecionados? As mensagens do WhatsApp não serão afetadas.' in catalogo[i])
        confere('%s com a espera na trilha do cartao' % i,
                'AGUARDANDO O TEMPO' in catalogo[i] and 'Aguardando o tempo de espera do perfil.' in catalogo[i])
    confere('os catalogos estrangeiros nao repetem o portugues',
            catalogo['en']['Propriedades do perfil'] != 'Propriedades do perfil'
            and catalogo['ru']['SELECIONADOS'] != 'SELECIONADOS')

    for f in falhas:
        print('  FALHA:', f)
    print('resultado: %d conferencias, %d falhas -- %s'
          % (len(feitas), len(falhas), 'APK CONFIRMADO' if not falhas else 'APK NAO CONFIRMADO'))
    return 1 if falhas else 0


if __name__ == '__main__':
    versao = sys.argv[1] if len(sys.argv) > 1 else ''
    if not re.match(r'^\d+\.\d+\.\d+$', versao):
        sys.exit('uso: python3 tools/conferir_apk.py <X.Y.Z>')
    sys.exit(principal(versao))
