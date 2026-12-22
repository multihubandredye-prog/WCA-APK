# -*- coding: utf-8 -*-
"""Constrói o mapa de renomeação pt->en dos identificadores do código.

Regras:
- verbo inicial -> traduz em ordem (montarPainelTarefa -> buildTaskPanel);
- [nome,nome] / [nome,adjetivo] de 2 tokens -> inverte (painelTarefa -> taskPanel);
- plurais viram singular em composicao (tarefas -> task);
- SOBRESCRITAS semânticas para os estados/nomes mais visíveis.
Gera tools/renomear/mapa_js.json (identificadores) e mapa_css.json (classes).
"""
import re, json, pathlib, collections

AQUI = pathlib.Path(__file__).resolve().parent

VERBOS = """abrir adicionar ajustar alternar apagar aplicar arrastar atualizar aumentar baixar buscar
cancelar carregar checar clicar colar confirmar conectar continuar copiar criar descer desenhar
desmarcar digitar editar eliminar enviar escolher esconder escrever esperar expandir exportar
fechar filtrar fixar gerar gerenciar guardar importar iniciar ler marcar mostrar montar normalizar
obter parar pedir pegar pesquisar procurar pular realizar receber recolher registrar remover repetir
retornar revisar rodar salvar sair selecionar separar subir tocar tratar travar usar validar
verificar vincular voltar""".split()

NOMES = """aba acesso acao alvo ancora apelido arquivo assinatura atendimento avatar aviso baixo borda
botao busca cabecalho cadeia caixa camada caminho campo carrossel catalogo celular chave clique codigo
coluna conteudo conversa copia cor corpo dado dia dialogo documento editor envio erro estado etapa
evento filtro foco foto funcao fundo gatilho gaveta grupo hora horario icone imagem item janela
largura leitura linha lista local localizacao menu mensagem midia minuto modo nome nota notificacao
numero ordem pai painel parte passo pedido pergunta perfil permissao pessoa ponto porta posicao previa
problema regra registro repeticao resposta resumo retorno revisao rodape rota rotulo saida secao
seletor selo semana servidor servico sistema status submenu tabela tarefa telefone tempo texto tipo
titulo toque topo total unidade validacao valor variavel video vinculo""".split()

ADJS = """aberta aberto abertas abertos atual ativo ativa ativos ativas cheio cheia completo completa
expandida expandido fechado fechada fixa fixo grande interno interna ultimo ultima primeiro primeira
minimo minima novo nova novos novas pendente pendentes pequeno pequena principal proximo proxima
salvo salva salvos salvas sozinho sozinha valido valida vazio vazia velho velha visivel visiveis
oculto oculta escondido""".split()

# plurais -> alvo singular
PLURAL = {
    'abas':'tab','acoes':'action','avisos':'warning','avulsos':'standalone','arquivos':'file',
    'avatares':'avatar','botoes':'button','blocos':'block','cartoes':'card','caminhos':'path',
    'campos':'field','chaves':'key','conexoes':'connection','contatos':'contact','copias':'copy',
    'cores':'color','dados':'data','dias':'day','documentos':'document','envios':'send',
    'erros':'error','estados':'state','etapas':'step','eventos':'event','filtros':'filter',
    'fotos':'photo','funcoes':'function','gatilhos':'trigger','grupos':'group','horas':'hour',
    'horarios':'time','icones':'icon','imagens':'image','itens':'item','janelas':'window',
    'larguras':'width','linhas':'row','listas':'list','locais':'local','mensagens':'message',
    'midias':'media','minutos':'minute','modos':'mode','nomes':'name','notas':'note',
    'notificacoes':'notification','numeros':'number','opcoes':'option','ordens':'order',
    'partes':'part','passos':'step','pedidos':'request','perfis':'profile','permissoes':'permission',
    'pessoas':'person','portas':'port','posicoes':'position','previews':'preview','previas':'preview',
    'problemas':'problem','regras':'rule','registros':'record','repeticoes':'repetition',
    'respostas':'reply','resumos':'summary','retornos':'return','revisoes':'revision','rotas':'route',
    'rotulos':'label','saidas':'exit','secoes':'section','seletores':'selector','selos':'badge',
    'semanas':'week','servidores':'server','servicos':'service','sistemas':'system','submenus':'submenu',
    'tabelas':'table','tarefas':'task','segundos':'second','textos':'text','tipos':'type',
    'titulos':'title','toques':'tap','topos':'top','unidades':'unit','validacoes':'validation',
    'valores':'value','variaveis':'variable','videos':'video','vinculos':'link','abertas':'open',
    'abertos':'open','ativas':'active','ativos':'active','feitas':'done','feitos':'done',
}

BASE = {
 'aberta':'open','aberto':'open','abertas':'open','abertos':'open','tela':'screen','telas':'screen',
 'consulta':'query','consultas':'query','galeria':'gallery','galerias':'gallery','mapa':'map',
 'mapas':'map','salvos':'saved','salvas':'saved','disponivel':'available','indisponivel':'unavailable',
 'personalizado':'custom','personalizada':'custom','propria':'own','proprio':'own','mesma':'same',
 'mesmos':'same','conta':'account','contas':'account','usuario':'user','usuarios':'user',
 'operador':'operator','operacao':'operation','frequencia':'frequency','comparacao':'comparison',
 'comparar':'compare','bateria':'battery','rede':'network','internet':'internet','protecao':'protection',
 'integracao':'integration','abertura':'opening','mascara':'mask','mascarado':'masked','mascarada':'masked',
 'forcar':'force','animacao':'animation','animacoes':'animation','moderador':'moderator',
 'moderadores':'moderator','editado':'edited','editada':'edited','identificador':'identifier',
 'identificada':'identified','identificado':'identified','transcrita':'transcribed','transcrito':'transcribed',
 'agendada':'scheduled','agendado':'scheduled','definir':'define','definido':'defined','definida':'defined',
 'objeto':'object','objetos':'object','simples':'simple','fraco':'weak','forte':'strong','revelado':'revealed',
 'ancorado':'anchored','ancorada':'anchored','destrancado':'unlocked','invertido':'inverted',
 'invertida':'inverted','atencao':'attention','avancado':'advanced','avancada':'advanced','reproduzir':'play',
 'tocado':'played','tocada':'played','parear':'pair','exibido':'shown','exibida':'shown','digitavel':'enterable',
 'assistido':'watched','assistida':'watched','disparado':'fired','disparada':'fired','aberta':'open',
 'contato':'contact','contatos':'contact','possui':'has','proximo':'next','aba':'tab',
 'ainda':'yet','ajuda':'help','animar':'animate','animado':'animated','auditar':'audit','agora':'now',
 'alvo':'target','alvos':'target','visivel':'visible','visiveis':'visible','concluir':'finish',
 'todos':'all','mencoes':'mention','destinatarios':'recipient','participantes':'participant',
 'aparelho':'device','area':'area','prazo':'deadline','entra':'enter','amostra':'sample',
 'ajuste':'setting','ajustes':'setting','avulsa':'standalone','avulsas':'standalone','destino':'target',
 'destinos':'target','gestao':'management','liberado':'granted','liberada':'granted','escolhido':'chosen',
 'escolhida':'chosen','compartilhar':'share','compartilhado':'shared','aparecer':'appear',
 'estourar':'overflow','desligar':'turnOff','ligar':'turnOn','girar':'rotate','virada':'flip',
 'escuro':'dark','claro':'light','testar':'test','teste':'test','deixar':'leave','congelar':'freeze',
 'escutar':'listen','escutando':'listening','seguir':'follow','atualizado':'updated','atualizada':'updated',
 'impulsionar':'boost','inspecionar':'inspect','revelar':'reveal','ancorar':'anchor','destrancar':'unlock',
 'trancar':'lock','revirar':'flipOver','sortear':'pick','sorteado':'picked','padrao':'default',
 'geral':'general','gerais':'general','peca':'piece','mini':'mini','grupo':'group','vagas':'slot',
 'segunda':'monday','terca':'tuesday','quarta':'wednesday','quinta':'thursday','sexta':'friday',
 'sabado':'saturday','domingo':'sunday','atalho':'shortcut','curto':'short','longo':'long',
 'colorido':'colorful','carregamento':'loading','sucesso':'success','falha':'failure','avancar':'advance',
 'conflito':'conflict','conflitos':'conflict','preso':'stuck','pendurado':'hung','pronto':'ready',
 'pronta':'ready','prontos':'ready','iniciar':'start','marcador':'marker','quebra':'break',
 'barraDeRolagem':'scrollBar','rolagem':'scroll','reproducao':'playback','consecutivas':'consecutive',
 'automatico':'automatic','automatica':'automatic','manual':'manual','diagonal':'diagonal',
 'rascunho':'draft','rascunhos':'draft','consecutivo':'consecutive','meio':'middle','frente':'front',
 'voltas':'turns','impulsionado':'boosted','hifen':'hyphen','dica':'hint','dicas':'hint','vazio':'empty',
 'seguro':'safe','colorida':'colorful','larguras':'width','altura':'height','alturas':'height',
 'lida':'read','aparencia':'appearance','comentario':'comment','comentarios':'comment',
 'intervalo':'interval','pagina':'page','normalizada':'normalized','normalizado':'normalized',
 'resto':'rest','faixa':'strip','seta':'arrow','troca':'swap','ocultar':'hide','exibicao':'display',
 'permanece':'remains','guardado':'stored','guardada':'stored','restaurar':'restore',
 'restaurado':'restored','restaurada':'restored','falhar':'fail','falhado':'failed',
 'falhada':'failed','conversas':'chat','selecionada':'selected','selecionado':'selected',
 'marcada':'marked','armazenamento':'storage','armazenado':'stored','ponteiro':'pointer',
 'balanco':'swing','cofre':'vault','almoco':'lunch','diagonal':'diagonal','grade':'grid',
 'folha':'sheet','cesta':'basket','prateleira':'shelf','pendulo':'pendulum','domino':'domino',
 'parede':'wall','paredes':'wall','relogio':'clock','contador':'counter','marcadores':'marker',
 'reprodutor':'player','tocador':'player','gravador':'recorder','selecao':'selection',
 'vinculos':'link','verificacoes':'verification','impressoes':'prints','brilho':'brightness',
 'onda':'wave','trava':'latch','trilho':'rail','leque':'fan','horarios':'time','tecla':'key',
 'teclado':'keyboard','reticencias':'ellipsis','balao':'bubble','baloes':'bubble','noticias':'news',
 'gavetas':'drawer','pastas':'folder','pasta':'folder','margem':'margin','espacamento':'spacing',
 'recuo':'indent','larguras':'width','opcoes':'option','borda':'border','cantos':'corner',
 'canto':'corner','branco':'white','preto':'black','cinza':'gray','amarelo':'yellow',
 'azul':'blue','vermelho':'red','laranja':'orange','roxo':'purple','rosa':'pink','marrom':'brown',
 'transparente':'transparent','quebra':'break','barraDeRolagem':'scrollBar','rolagem':'scroll',
 'automatico':'automatic','automatica':'automatic','manual':'manual','consecutivas':'consecutive',
 'consecutivo':'consecutive','impulsionado':'boosted','impulsionada':'boosted','hifen':'hyphen',
 'dica':'hint','dicas':'hint','vagas':'slot','atalho':'shortcut','preso':'stuck','pendurado':'hung',
 'conflito':'conflict','conflitos':'conflict','sucesso':'success','falha':'failure',
 'carregamento':'loading','colorido':'colorful','longo':'long','curto':'short','meio':'middle',
 'frente':'front','voltas':'turns','padrao':'default','geral':'general','gerais':'general',
 'peca':'piece','destinatario':'recipient','segunda':'monday','terca':'tuesday','quarta':'wednesday',
 'quinta':'thursday','sexta':'friday','sabado':'saturday','domingo':'sunday','cofre':'vault',
 'vazio':'empty','vazia':'empty','meu':'my','sua':'your','seu':'your','padroes':'default',
 'boas':'good','fica':'stays','ficar':'stay','mudar':'change','muda':'changes','mudou':'changed',
 'girada':'rotated','girado':'rotated','deslizar':'slide','deslizante':'sliding','voar':'fly',
 'voando':'flying','encaixar':'snap','estatico':'static','estatica':'static','dinamico':'dynamic',
 'aba':'tab','abrir':'open','acesso':'access','acao':'action','adicionar':'add','ajustar':'adjust',
 'alternar':'toggle','alvo':'target','alterar':'change','anca':'anchor','ancora':'anchor',
 'antigo':'old','apagar':'delete','apelido':'alias','aplicar':'apply','arquivo':'file',
 'arrastar':'drag','assinatura':'signature','atendendo':'serving','atendimento':'service',
 'atender':'serve','ativo':'active','ativa':'active','atual':'current','atualizar':'update',
 'atualizacao':'update','aumentar':'increase','avatar':'avatar','aviso':'warning',
 'avulso':'standalone','baixar':'download','baixo':'bottom','barra':'bar','bem':'ok',
 'bloco':'block','borda':'border','botao':'button','buscar':'search','busca':'search',
 'cabecalho':'header','cadeia':'chain','caixa':'box','cadastrar':'register','camada':'layer',
 'caminho':'path','campo':'field','cancelar':'cancel','carregar':'load','carregando':'loading',
 'carregado':'loaded','carrossel':'carousel','catalogo':'catalog','celular':'phone',
 'chave':'key','checar':'check','cheio':'full','clique':'click','clicado':'clicked',
 'codigo':'code','colar':'paste','coluna':'column','completo':'complete','completa':'complete',
 'conferir':'verify','confirmar':'confirm','conexao':'connection','conectar':'connect',
 'conteudo':'content','continuar':'continue','contrato':'contract','conversa':'chat',
 'copia':'copy','copiar':'copy','cor':'color','corpo':'body','criar':'create','criado':'created',
 'cruzado':'cross','cruzadas':'cross','dado':'data','depois':'after','descer':'moveDown',
 'desenhar':'render','desmarcar':'deselect','desligado':'off','detalhe':'detail',
 'dentro':'inner','dia':'day','dialogo':'dialog','digitar':'type','digitando':'typing',
 'digitado':'typed','documento':'document','editar':'edit','editor':'editor','eliminar':'delete',
 'enquanto':'while','enviar':'send','envio':'send','enquete':'poll','entrar':'enter',
 'entrada':'entry','erro':'error','escolha':'choice','escolher':'choose','esconder':'hide',
 'escrever':'write','esperar':'wait','estado':'state','etapa':'step','evento':'event',
 'excluir':'delete','expandir':'expand','expandida':'expanded','expandido':'expanded',
 'expiracao':'expiry','exportar':'export','fechar':'close','fechado':'closed','fechada':'closed',
 'feito':'done','feita':'done','filtro':'filter','final':'final','fixa':'fixed','fixar':'pin',
 'foco':'focus','foto':'photo','fundo':'background','funcao':'function','gatilho':'trigger',
 'gaveta':'drawer','gerar':'generate','gerenciar':'manage','gravado':'saved','gravar':'save',
 'grupo':'group','guardar':'save','hora':'hour','horario':'time','hoje':'today','icone':'icon',
 'imagem':'image','importar':'import','incluir':'include','inicio':'start','inicial':'initial',
 'iniciar':'start','interno':'internal','item':'item','janela':'window','ja':'already',
 'largura':'width','leitura':'read','ler':'read','linha':'row','lista':'list','local':'local',
 'localizacao':'location','maior':'larger','manipulador':'handler','marcar':'mark',
 'marcado':'marked','marcacao':'selection','melhor':'better','mensagem':'message','menu':'menu',
 'menor':'smaller','mes':'month','midia':'media','minimo':'min','minha':'my','minhas':'my',
 'minuto':'minute','modo':'mode','mostrar':'show','montar':'build','nivel':'level','nome':'name',
 'nota':'note','notificacao':'notification','novo':'new','nova':'new','numero':'number',
 'oculto':'hidden','onde':'where','opcao':'option','ordem':'order','outro':'other','outros':'others',
 'padrao':'default','pai':'parent','painel':'panel','parte':'part','passo':'step','pedido':'request',
 'pendente':'pending','pergunta':'question','perfil':'profile','permissao':'permission',
 'pessoa':'person','pequeno':'small','pesquisar':'search','pegar':'pick','ponto':'point',
 'porta':'port','posicao':'position','principal':'main','previa':'preview','primeiro':'first',
 'primeira':'first','problema':'problem','procurar':'search','proximo':'next','proxima':'next',
 'pular':'skip','quantidade':'count','raiz':'root','ramo':'branch','reabrir':'reopen',
 'realizar':'perform','receber':'receive','recebido':'received','recebimento':'receipt',
 'recolher':'collapse','recolhido':'collapsed','reduzir':'shrink','regra':'rule','registro':'record',
 'registrar':'register','remover':'remove','repetir':'repeat','repeticao':'repetition',
 'resposta':'reply','resumo':'summary','retornar':'return','retorno':'return','revisao':'revision',
 'rodape':'footer','rodar':'run','rota':'route','rotulo':'label','salvo':'saved','salvar':'save',
 'saida':'exit','sair':'exit','secao':'section','seletor':'selector','selo':'badge','semana':'week',
 'semear':'seed','separar':'split','servidor':'server','servico':'service','sistema':'system',
 'sobrepor':'overlay','sobrescrever':'overwrite','sozinho':'alone','status':'status',
 'subir':'moveUp','submenu':'submenu','tabela':'table','tarefa':'task','telefone':'phone',
 'tempo':'time','texto':'text','tipo':'type','titulo':'title','tocar':'tap','toque':'tap',
 'topo':'top','total':'total','tratar':'handle','travar':'lock','tudo':'all','ultimo':'last',
 'ultima':'last','unidade':'unit','usar':'use','usa':'uses','usando':'using','usado':'used',
 'usada':'used','validacao':'validation','validar':'validate','valido':'valid','valida':'valid',
 'valor':'value','variavel':'variable','varios':'various','velho':'old','verde':'green',
 'verificar':'check','verificacao':'verification','vez':'time','video':'video','vincular':'bind',
 'vinculo':'link','visivel':'visible','voltar':'back','vazio':'empty','vazia':'empty',
 'zerar':'reset','carregada':'loaded','reordenar':'reorder','acompanhar':'follow',
 'agendar':'schedule','agendamento':'schedule','agenda':'agenda','desativar':'disable',
 'ativar':'enable','lancar':'launch','nomear':'name','nomeado':'named','parear':'pair',
 'encerrar':'finish','finalizar':'finalize','cancelado':'cancelled','ignorar':'ignore',
 'aguardar':'wait','exibir':'display','montagem':'assembly','transcrever':'transcribe',
 'confirma':'confirm','existe':'exists','existente':'existing','existentes':'existing',
 'ponte':'bridge','encaixe':'dock','margem':'margin','tamanho':'size','altura':'height',
 'direita':'right','esquerda':'left','mesmo':'same','proprio':'own','propria':'own',
 'dois':'two','tres':'three','quatro':'four','cinco':'five','um':'one','duas':'two',
 'historico':'history','botao':'button','responsivo':'responsive','ajuste':'adjust',
 'tema':'theme','jogar':'play','excluir':'delete','eliminado':'deleted','fonte':'source',
 'cabeca':'head','diagonal':'diagonal','grade':'grid','folha':'sheet','cesta':'basket',
 'almoxarifado':'store','almoco':'lunch','prateleira':'shelf','balanco':'swing','pendulo':'pendulum',
 'domino':'domino','leque':'fan','porta':'port','trava':'latch','trilho':'rail','ponteiro':'pointer',
 'rascunho':'draft','rascunhos':'drafts','cofre':'vault','brilho':'shine','onda':'wave',
 'paredes':'walls','parede':'wall','relogio':'clock','contador':'counter','marcador':'marker',
 'marcadores':'markers','reprodutor':'player','tocador':'player','gravador':'recorder',
 'selecao':'selection','vinculos':'link','verificacoes':'verification','impressoes':'prints',
}

# Sobrescritas semânticas para nomes de estado/constantes mais visíveis.
# Conectores descartaveis na composicao (de/da/do/das/dos/e)
CONECTORES = {'de','da','do','das','dos','e','em','com','para','por'}

# Nucleo de recipiente: [recipiente, conteudo] inverte (painelTarefa -> taskPanel)
CONTAINER = set('''painel tela lista caixa menu dialogo barra bloco area janela tabela topo rodape
aba botao tipo seletor titulo grupo linha campo imagem celula fundo borda gaveta submenu marca
faixa cartao celula coluna barra janela painel cabecalho rodape saida entrada cabeca'''.split())
CONTENT = set('''tarefa funcao gatilho etapa contato conversa mensagem arquivo acao opcao variavel
resposta permissao evento dado texto perfil grupo regra nota midia video imagem foto link destino
horario data hora envio conta usuario pessoa chamada status regra titulo aviso erro problema
repeticao validacao chave valor'''.split())

# Traducoes que colidem com globais JS quando viram nome isolado.
GLOBAL_BLOQUEADO = {'document','window','event','location','history','top','parent','status',
                    'name','navigator','screen','alert','confirm','prompt','close','focus','open',
                    'length','string','number','object','map','set','json','math','date','error',
                    'print','self','frames','origin','crypto','undefined','function','exports'}

SOBRESCREV = {
 'AV':'Standalone','funcaoTelaAberta':'openFunctionTask','FUNCAO_TELA':'FUNCTION_SCREEN_TYPES',
 'FUNCAO_TELA_AVULSO':'STANDALONE_FUNCTION_SCREEN_TYPES','tarefasAbertas':'openTasks',
 'blocosAbertos':'openBlocks','gatilhosExpandidos':'expandedTriggers','funcaoTelaY':'functionScreenScrollY',
 'painelTarefaNova':'newTaskPanel','selecionados':'selectedItems','engolido':'swallowedProfile',
 'atual':'currentFlow','documento':'doc','janelaDeEscolha':'choiceWindow','rotaRegras':'ruleRoute',
 'focoMenu':'menuFocus','seletorConta':'accountSelector','voltarEmAndamento':'backInProgress',
 'janelasComTeclado':'KEYBOARD_WINDOWS','JANELAS_COM_TECLADO':'KEYBOARD_WINDOWS',
 'escolhido':'chosenStep','etapasAdiadas':'deferredSteps','etapasPendentes':'pendingSteps',
 'totalEtapas':'totalSteps','passoAtual':'currentStep',
 'ROTULO_TIPO':'TYPE_LABELS','NOMES_GATILHO':'TRIGGER_NAMES','NOMES_TIPO_TARETA':'TASK_TYPE_NAMES',
 'CAMINHOS_ICONE':'ICON_PATHS','TIPOS_DE_TAREFA':'TASK_TYPES','TIPOS_CONHECIDOS':'KNOWN_TYPES',
 'TIPOS_GRUPO':'GROUP_TYPES','TIPOS_SEM_TAREFA':'TYPES_WITHOUT_TASK','TIPOS_SEM_DESTINO':'TYPES_WITHOUT_TARGET',
 'TIPOS_TAREFA_RESUMO':'TASK_SUMMARY_TYPES','FORMATOS_CONHECIDOS':'KNOWN_FORMATS','FORMATOS_MIDIA':'MEDIA_FORMATS',
 'DESTINOS_VISIVEIS':'VISIBLE_TARGETS','CFG_GALERIA':'GALLERY_CFG','PALETA_FLASH':'FLASH_PALETTE',
 'RODAPE_EVENTO':'EVENT_FOOTER','RODAPE_MINHAS':'MY_VARS_FOOTER','TOKENS_CATALOGO':'CATALOG_TOKENS',
 'TITULO_CONSULTA':'QUERY_TITLE','PAGINA_APPS':'APPS_PAGE','DESCRICOES_GATILHO':'TRIGGER_DESCRIPTIONS',
 'ICONES_GATILHO':'TRIGGER_ICONS','VARIAVEIS_CRUZADAS':'CROSS_VARIABLES','MODOS':'MODES','NOMES':'NAMES',
 'abrirJanelaVariaveis':'openVariablesWindow','caixaVariaveis':'variablesBox',
 'alvoDoPainel':'panelTarget','registrarFocoTexto':'registerTextFocus','janelaExpandida':'expandedWindow',
 'telaMenuAberta':'menuScreenActive','atendendo':'usingService','usandoAtendimento':'usingService',
 'nome':'nameText','janela':'win','evento':'evt','topo':'topEdge','pai':'parentRef',
 'VARIAVEIS_DO_AVISO':'ALERT_VARIABLES','VARIAVEIS_DO_EVENTO':'EVENT_VARIABLES',
 'VARIAVEIS_ESPECIAIS':'SPECIAL_VARIABLES','VARIAVEIS_GRUPOS':'VARIABLE_GROUPS',
 'VARIAVEIS_GRUPOS_DE_APELIDO':'ALIAS_GROUP_VARIABLES','VARIAVEIS_AFIXOS':'VARIABLE_AFIXOS',
 'TIPOS_CONSULTA':'QUERY_TYPES','abrirImagemDaConsulta':'openQueryImage',
 'abrirGaleria':'openGallery','abrirMapa':'openMap','abrirSalvos':'openSaved','abrirTelaFuncao':'openFunctionScreen',
 'abrirTelaMenu':'openMenuScreen','abrirJanelaProblemas':'openProblemsWindow','abaAberta':'activeTab',
}

def token(t):
    t = t.lower()
    if t in CONECTORES: return None
    if t in PLURAL: return PLURAL[t]
    return BASE.get(t, None)

def traduz(nome):
    if nome in SOBRESCREV: return SOBRESCREV[nome]
    if re.match(r'^[A-Z0-9_]+$', nome):
        partes = [p for p in nome.lower().split('_') if p and p not in CONECTORES]
        out = []
        for p in partes:
            out.append(token(p) or p)
        if not out: return None
        return '_'.join(out).upper()
    # camelCase
    partes = re.findall(r'[A-Z]+(?![a-z])|[A-Z][a-z]*|[a-z]+|\d+', nome)
    if len(partes) == 1:
        t = token(partes[0])
        if t is None: return None
        # plural isolado mantem plural em ingles
        if partes[0].lower() in PLURAL: t = t + 's'
        # nao colidir com globais JS
        if t in GLOBAL_BLOQUEADO:
            t = SOBRESCREV.get(nome, None)
        return t if t and t != nome else None
    trads = []
    tipos = []
    for p in partes:
        low = p.lower()
        if low in CONECTORES:
            continue
        t = token(low)
        if t is None:
            trads.append(p); tipos.append('?')
        else:
            trads.append(t)
            tipos.append('v' if low in VERBOS else ('a' if low in ADJS else 'n'))
    if not trads: return None
    # ordem: [n,a] inverte sempre; [n,n] usa heuristica recipiente/conteudo
    if len(trads) == 2:
        p1 = partes[0].lower(); p2 = partes[1].lower()
        if tipos[0] == 'n' and tipos[1] == 'a':
            trads = [trads[1], trads[0]]
        elif tipos[0] == 'n' and tipos[1] == 'n':
            inverter = (p1 in CONTAINER and p2 not in CONTAINER) or \
                       (p1 not in CONTAINER and p2 in CONTENT)
            if inverter:
                trads = [trads[1], trads[0]]
    out = trads[0] + ''.join(x[:1].upper() + x[1:] for x in trads[1:])
    return out

inventario = json.load(open(AQUI / 'inventario_js.json'))
mapa = {}
for nome in inventario:
    if len(nome) < 4 and nome not in SOBRESCREV: continue
    t = traduz(nome)
    if t and t != nome:
        mapa[nome] = t

# classes CSS reais (blocos <style> + avulso.css)
base = AQUI.parents[1] / 'app/src/main/assets'
css_txt = ''
h = (base / 'tarefas-editor.html').read_text(encoding='utf-8')
for m in re.finditer(r'<style>(.*?)</style>', h, re.S):
    css_txt += m.group(1) + '\n'
css_txt += (AQUI.parents[1] / 'tools/assets/avulso.css').read_text(encoding='utf-8')
classes = sorted(set(re.findall(r'\.([a-z][a-z0-9]*(?:-[a-z0-9]+)+)', css_txt)))
mapa_css = {}
for c in classes:
    partes = c.split('-')
    out = []
    for p in partes:
        t = token(p)
        out.append(t or p)
    nc = '-'.join(out)
    if nc != c:
        mapa_css[c] = nc

json.dump(mapa, open(AQUI / 'mapa_js.json', 'w'), ensure_ascii=False, indent=0)
json.dump(mapa_css, open(AQUI / 'mapa_css.json', 'w'), ensure_ascii=False, indent=0)
print('mapa js:', len(mapa), '| mapa css:', len(mapa_css))
for k in list(sorted(mapa))[:60]:
    print(f'  {k} -> {mapa[k]}')
