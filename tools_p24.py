# -*- coding: utf-8 -*-
"""1.1.117 -- tela: propriedades na LISTA, sem botao SAIR, toque longo que funciona.

Cobranca do aparelho (16/12, prints da lista PERFIS e do EDITAR PERFIL):
  "as propriedades do perfil nao e' para ficar na tela de editar o perfil, e' para
   ficar la na aba dos perfis mesmo ... adicionado um icone relacionado a propriedade,
   quando clicar em cima ai abriria as propriedades"
  "nao e' necessario o botao de sair, sendo que eu posso sair com o botao de voltar"
  "quando eu aperto e seguro no perfil nao ta marcando, nao ta selecionando"
"""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
s = ARQ.read_text(encoding='utf-8')
PASSOS = []


def troca(antes, depois, nome):
    global s
    if depois in s and antes not in s:
        PASSOS.append(nome + ' (ja)')
        return
    if s.count(antes) != 1:
        raise SystemExit('ANCORA %dx em %s: %r' % (s.count(antes), nome, antes[:80]))
    s = s.replace(antes, depois)
    PASSOS.append(nome)


def span(inicio, fim, novo, nome):
    """Troca o trecho fechado pelos dois marcadores (verificados antes)."""
    global s
    if novo in s:
        PASSOS.append(nome + ' (ja)')
        return
    i = s.index(inicio)
    j = s.index(fim, i) + len(fim)
    s = s[:i] + novo + s[j:]
    PASSOS.append(nome)


# 1 -- CSS: a linha do perfil nao pode deixar o Android selecionar texto (e' isso que
#    rouba o toque longo para ele), e o icone de propriedades + as marcas da trilha.
troca(".profile-actions button{font-size:1.5rem;padding:.8rem .9rem;margin:0}",
      ".profile-actions button{font-size:1.5rem;padding:.8rem .9rem;margin:0}"
      ".profile-row,.profile-row *{-webkit-user-select:none;-moz-user-select:none;user-select:none;-webkit-touch-callout:none}"
      ".profile-actions button.prop-icone{display:inline-flex;align-items:center;gap:.35rem;padding:.7rem .8rem;border:.12rem solid #2f5b68;border-radius:2rem;background:#0d2b33;color:#b5fb2a}"
      ".profile-actions button.prop-icone svg{width:1.7rem;height:1.7rem}"
      ".profile-actions button.prop-icone span{font-size:1.2rem;color:#e8d38a}"
      ".app-trilho-marca{margin-left:.5rem;padding:.05rem .55rem;border:.1rem solid #6b5d2f;border-radius:2rem;font-size:1.14rem;color:#e8d38a}",
      'css')

# 2 -- o toque longo: 420 ms, idempotente, e pointercancel nao mata o cronometro.
span("  let crono=null,x0=0,y0=0;\n", "else marcar(f.id)});",
     """  let crono=null,x0=0,y0=0,mudo=null;
  const soltarCrono=()=>{if(crono){clearTimeout(crono);crono=null}};
  // 16/12, cobranca no aparelho: "aperto e seguro e nao marca". O Android reconhece o
  // gesto antes dos 550 ms, toma o toque para si (selecao de texto / menu) e manda
  // pointercancel -- o cronometro morria ali e nada era marcado. Tres mudanças: a linha
  // nao deixa selecionar texto (CSS), o cronometro corta antes do gesto do sistema
  // (420 ms) e pointercancel nao cancela mais nada: quem desfaz e' o dedo andando, o
  // toque subindo ou o dedo saindo da linha.
  const reconhecer=()=>{if(mudo)return;mudo=f.id;soltarCrono();engolido=f.id;entrarSelecao(f.id)};
  const esperar=ev=>{engolido=null;soltarCrono();mudo=null;if(selecionados)return;
   const p=ev.touches&&ev.touches[0]||ev;x0=p.clientX||0;y0=p.clientY||0;crono=setTimeout(reconhecer,420)};
  const mover=ev=>{if(!crono)return;const p=ev.touches&&ev.touches[0]||ev;
   if(Math.abs((p.clientX||0)-x0)>12||Math.abs((p.clientY||0)-y0)>12)soltarCrono()};
  const largar=()=>soltarCrono();
  row.addEventListener('pointerdown',esperar);
  row.addEventListener('pointermove',mover);
  row.addEventListener('touchstart',esperar,{passive:true});
  row.addEventListener('touchmove',mover,{passive:true});
  row.addEventListener('touchend',largar);
  ['pointerup','pointerleave'].forEach(ev=>row.addEventListener(ev,largar));
  // o gesto que o proprio Android reconhece: sem preventDefault ele abre o menu do WebView
  row.addEventListener('contextmenu',ev=>{ev.preventDefault();
   if(selecionados&&mudo!==f.id){marcar(f.id);return}reconhecer()});""",
     'toque longo')

# 3 -- PROPRIEDADES na lista (icone na linha), nao mais dentro de EDITAR PERFIL.
troca("  if(!selecionados)actions.append(button(tr('EDITAR'),()=>solicitarEditor(f)),button(tr('EXCLUIR'),()=>excluir(f),'danger'));",
      "  if(!selecionados){\n"
      "   // 16/12, cobranca no aparelho: as propriedades sao da LISTA, cada perfil com o seu\n"
      "   // icone -- nao um botao escondido dentro de EDITAR PERFIL. O relogio mostra o tempo\n"
      "   // marcado, para a pessoa ver quem espera sem abrir nada.\n"
      "   const relogio=button('',()=>janelaPropriedades(f),'prop-icone');relogio.type='button';\n"
      "   relogio.append(icone('relogio'));relogio.setAttribute('aria-label',tr('Propriedades do perfil'));\n"
      "   relogio.title=tr('Propriedades do perfil');\n"
      "   if((Number(f.atrasoSegundos)||0)>0)relogio.append(el('span',tempoDeEsperaLegivel(f)));\n"
      "   actions.append(relogio,button(tr('EDITAR'),()=>solicitarEditor(f)),button(tr('EXCLUIR'),()=>excluir(f),'danger'));\n"
      "  }",
      'propriedades na linha')
i = s.index("  // 16/12: o icone de PROPRIEDADES do perfil (tempo de espera + comentario), do lado do nome.")
j = s.index("cabProp.append(abrirProp);base.append(cabProp);", i) + len("cabProp.append(abrirProp);base.append(cabProp);")
if 'cabProp' in s:
    s = s[:i] + "  // 16/12: as propriedades sairam daqui e foram para a linha do perfil na lista." + s[j:]
    PASSOS.append('sumiu o botao de dentro do editar')
else:
    PASSOS.append('sumiu o botao de dentro do editar (ja)')

# 4 -- a barra fica com ATIVAR / DESATIVAR / EXCLUIR: sair e' o botao voltar do Android.
troca("barra.append(acoes,button(tr('SAIR'),sairSelecao,'prop-abrir'));return barra}",
      "barra.append(acoes);return barra}   // sem botao SAIR: o voltar do Android desfaz a marcacao",
      'sem sair')

# 5 -- e o voltar trata a marcacao antes de fechar a janela.
troca("function voltarEditor(){if(overlayMaisAlto())return fecharOverlayMaisAlto();",
      "function voltarEditor(){if(selecionados){sairSelecao();return true}if(overlayMaisAlto())return fecharOverlayMaisAlto();",
      'voltar desfaz a marcacao')

# 6 -- o gatilho de aviso ganha a chave do resumo de grupo.
troca("    ajudaAo(caixa,novos,tr('Desligado, o perfil também aciona quando um aplicativo atualiza a mesma notificação já na tela (repostagem).'));",
      "    ajudaAo(caixa,novos,tr('Desligado, o perfil também aciona quando um aplicativo atualiza a mesma notificação já na tela (repostagem).'));\n"
      "    // 16/12, print do cartao \"Divulgação 02 / Novas mensagens: 7\": o perfil foi acionado\n"
      "    // pela linha que o Android junta dos avisos do chat, nao pela mensagem de alguem. O\n"
      "    // resumo muda de texto a cada mensagem, entao passa em \"so' notificacoes novas\" e\n"
      "    // disparava de novo -- aqui ele tem chave propria.\n"
      "    const semGrupo=el('label',undefined,'option');const cg=el('input');cg.type='checkbox';cg.style.width='auto';\n"
      "    cg.checked=g.notificacaoSemGrupo===true;\n"
      "    cg.onchange=()=>{g.notificacaoSemGrupo=cg.checked;render()};\n"
      "    semGrupo.append(cg,document.createTextNode(' '+tr('Ignorar o resumo do grupo')));caixa.append(semGrupo);\n"
      "    ajudaAo(caixa,semGrupo,tr('O Android junta os avisos do mesmo chat numa linha só (\"7 novas mensagens\"). Ligado, essa linha não aciona o perfil — só as mensagens de verdade.'));",
      'chave na tela do gatilho')
troca("g.notificacaoNovos=not?g.notificacaoNovos!==false:true;if(!not){delete g.notificacaoApp;delete g.notificacaoCampo;delete g.notificacaoNovos}",
      "g.notificacaoNovos=not?g.notificacaoNovos!==false:true;"
      "g.notificacaoSemGrupo=not?g.notificacaoSemGrupo===true:false;"
      "if(!not){delete g.notificacaoApp;delete g.notificacaoCampo;delete g.notificacaoNovos;delete g.notificacaoSemGrupo}",
      'normalizacao do rascunho')
troca(" if(t==='NOTIFICACAO'){g.notificacaoApp='';g.notificacaoCampo='AMBOS';g.notificacaoNovos=true;}",
      " if(t==='NOTIFICACAO'){g.notificacaoApp='';g.notificacaoCampo='AMBOS';g.notificacaoNovos=true;g.notificacaoSemGrupo=false;}",
      'gatilho novo')

# 7 -- {notif_grupo} na lista de variaveis do aviso e na janela.
troca("{notif_categoria}, {notif_hora}, {notif_data} e {notif_data_hora}.",
      "{notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} e {notif_data_hora}.",
      'nota das variaveis')
troca(" ['notif_linhas',tr('Linhas da co", " ['notif_grupo',tr('É resumo de grupo?'),'aviso'],\n ['notif_linhas',tr('Linhas da co", 'variavel na janela')

# 8 -- a trilha diz POR QUE a linha nao casou: era resumo ou era repostagem.
troca("        linha.append(el('span',relogio,'app-trilho-hora'),el('b',String(av.app||av.pacote||'').slice(0,40)),\n"
      "          el('span',String(av.titulo||'').slice(0,70),'muted'),el('span',rotuloAviso(av.resultado),'app-trilho-resultado'));",
      "        linha.append(el('span',relogio,'app-trilho-hora'),el('b',String(av.app||av.pacote||'').slice(0,40)),\n"
      "          el('span',String(av.titulo||'').slice(0,70),'muted'),el('span',rotuloAviso(av.resultado),'app-trilho-resultado'));\n"
      "        // 16/12, duvida no aparelho (\"por que nao casou com nenhum perfil?\"): as duas\n"
      "        // linhas iguais na tela sao avisos diferentes -- um e o resumo do grupo, o outro\n"
      "        // e a mesma notificacao repostada. A marca diz qual e qual.\n"
      "        if(av.grupo==='true'||av.novo==='false'){\n"
      "          const marca=av.grupo==='true'?tr('resumo'):tr('reposta');\n"
      "          linha.insertBefore(el('span',marca,'app-trilho-marca'),linha.lastChild);\n"
      "        }",
      'marca na trilha')

ARQ.write_text(s, encoding='utf-8')
print('%d passos: %s' % (len(PASSOS), ', '.join(PASSOS)))
