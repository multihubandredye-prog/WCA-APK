# -*- coding: utf-8 -*-
"""1.1.115 -- tela: campos livres no Flash do perfil e as variaveis do aviso por contexto."""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
bruto = ARQ.read_text(encoding='utf-8')


def um(antigo, novo, nome):
    global bruto
    if novo in bruto:
        print('  ja estava:', nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    bruto = bruto.replace(antigo, novo, 1)
    print('  ok:', nome)


# --- 1) tabela das variaveis do aviso + o grupo delas
um("""const VARIAVEIS_GRUPOS=[['quem',tr('Quem enviou')],['mensagem',tr('A mensagem')],""",
"""/**
 * As variaveis do gatilho "Notificacao de aplicativo" (15/12, expostas na janela em 16/12).
 *
 * Sao os campos que NotificacoesApp.campos le do aviso -- o contrato esta la, e a fonte de
 * troca e o mapa NotificacoesApp.VARIAVEIS. So' fazem sentido num perfil que tem gatilho de
 * notificacao: em perfil de mensagem nada aqui teria valor, entao a janela esconde o grupo
 * (e, quando o perfil so' tem aviso, esconde os nomes do WhatsApp pelo mesmo motivo).
 */
const VARIAVEIS_DO_AVISO=[
 ['notif_app',tr('Aplicativo que postou o aviso'),'aviso'],
 ['notif_pacote',tr('Pacote do aplicativo'),'aviso'],
 ['notif_titulo',tr('Título da notificação'),'aviso'],
 ['notif_texto',tr('Texto da notificação'),'aviso'],
 ['notif_sub',tr('Subtexto da notificação'),'aviso'],
 ['notif_linhas',tr('Linhas da conversa'),'aviso'],
 ['notif_categoria',tr('Categoria do aviso'),'aviso'],
 ['notif_hora',tr('Hora do aviso'),'aviso'],
 ['notif_data',tr('Data do aviso'),'aviso'],
 ['notif_data_hora',tr('Data e hora do aviso'),'aviso']];
function gatilhosDoPerfil(f){if(!f)return[];const l=(Array.isArray(f.gatilhos)?f.gatilhos:[]).filter(x=>x&&x.tipo);
 if(l.length)return l;return f.tipoGatilho?[{tipo:f.tipoGatilho}]:[]}
function perfilTemAviso(){return gatilhosDoPerfil(atual).some(g=>g.tipo==='NOTIFICACAO')}
function perfilSoAviso(){const l=gatilhosDoPerfil(atual);return l.length>0&&l.every(g=>g.tipo==='NOTIFICACAO')}
const VARIAVEIS_GRUPOS=[['aviso',tr('O aviso que chegou')],['quem',tr('Quem enviou')],['mensagem',tr('A mensagem')],""",
 'tabela')

# --- 2) a janela so' monta os grupos que o perfil pode usar
um(""" if(!naAvulsa)VARIAVEIS_GRUPOS.forEach(par=>{secoes[par[0]]=secao(par[0],par[1])});""",
""" // 16/12: o grupo do aviso entra so' quando o perfil tem gatilho de notificacao, e os grupos
 // do WhatsApp saem quando o perfil so' tem aviso -- oferecer nome que nunca teria valor e'
 // a pessoa descobrir depois, no texto enviado.
 const comAviso=!naAvulsa&&perfilTemAviso(),soAviso=!naAvulsa&&perfilSoAviso();
 if(!naAvulsa)VARIAVEIS_GRUPOS.forEach(par=>{const pode=par[0]==='aviso'?comAviso:!soAviso;
  if(pode)secoes[par[0]]=secao(par[0],par[1])});""", 'secoes')

um(""" if(!naAvulsa){
 VARIAVEIS_DO_EVENTO.forEach(par=>secaoDe(par[2]).grade.append(item(par[1],par[0])));""",
""" if(!naAvulsa&&!soAviso){
 VARIAVEIS_DO_EVENTO.forEach(par=>secaoDe(par[2]).grade.append(item(par[1],par[0])));""", 'itens')

um(""" VARIAVEIS_CRUZADAS.filter(nome=>!VARIAVEIS_DO_EVENTO.some(par=>par[0]===nome))
  .forEach(nome=>secaoDe(grupoDaVariavel(nome)).grade.append(item(rotuloDaVariavel(nome),nome)));
 }""",
""" VARIAVEIS_CRUZADAS.filter(nome=>!VARIAVEIS_DO_EVENTO.some(par=>par[0]===nome))
  .forEach(nome=>secaoDe(grupoDaVariavel(nome)).grade.append(item(rotuloDaVariavel(nome),nome)));
 }
 if(comAviso)VARIAVEIS_DO_AVISO.forEach(par=>secaoDe(par[2]).grade.append(item(par[1],par[0])));""", 'itens_aviso')

um("""  if(!naAvulsa)VARIAVEIS_GRUPOS.forEach(par=>{const s=secoes[par[0]];""",
"""  if(!naAvulsa)VARIAVEIS_GRUPOS.forEach(par=>{const s=secoes[par[0]];if(!s)return;""", 'filtrar')

# --- 3) os campos livres no cartao da tarefa de Flash
um("""      box.dataset.semVariaveis='1';const campoSegundos=input(box,tr('Segundos na tela'),a.conteudo||'',""",
"""      const campoSegundos=input(box,tr('Segundos na tela'),a.conteudo||'',""", 'tira_trava')
um("""      const campoAparencia=(chave,rotulo)=>{""",
"""      // 16/12, com o print da 'Caixa de Diálogo' do Tasker (%evtprm1..8 no texto): em tarefa
      // de PERFIL a pessoa quer escolher o que aparece no cartao -- exibir so' o titulo de um
      // aviso, por exemplo. Em branco, sai o cartao automatico com todos os campos do evento,
      // que e' o comportamento de sempre. O texto livre passa pelo mesmo trocacao de variaveis
      // da mensagem, entao {notif_titulo} e {name} saem preenchidos na hora de mostrar.
      const campoTitulo=input(box,tr('Título do cartão (opcional)'),a.flashTitulo||'',v=>a.flashTitulo=String(v||'').slice(0,120),false);
      vincular(a,'flashTitulo',campoTitulo);
      const campoTexto=input(box,tr('Texto do cartão (opcional)'),a.flashTexto||'',v=>a.flashTexto=String(v||'').slice(0,2000),true);
      campoTexto.placeholder=tr('Ex.: {notif_titulo}');
      vincular(a,'flashTexto',campoTexto);
      caixaVariaveis(box);
      box.append(el('p',tr('Deixe em branco para mostrar todos os dados do evento. Com texto, o cartão mostra só o que você escrever, e as variáveis saem trocadas na hora.'),'muted'));
      const campoAparencia=(chave,rotulo)=>{""", 'campos')

# --- 4) o cartao do gatilho passa a listar as dez variaveis
um("""    caixa.append(el('p',tr('Com o texto vazio, qualquer notificação daquele aplicativo aciona o perfil. Nas tarefas você pode usar {notif_app}, {notif_titulo}, {notif_texto} e {notif_sub}.'),'muted'));""",
"""    caixa.append(el('p',tr('Com o texto vazio, qualquer notificação daquele aplicativo aciona o perfil.'),'muted'));
    // 16/12: a frase anterior listava 4 das 8 variaveis, e a janela de variaveis nao tinha
    // nenhuma. A lista completa sai aqui e entra na janela, no grupo do aviso.
    caixa.append(el('p',tr('Nas tarefas use {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data} e {notif_data_hora}. Na tarefa de Flash dá para escrever só o que você quer ver.'),'muted'));""",
 'lista_variaveis')

ARQ.write_text(bruto, encoding='utf-8')
