const assert=require('node:assert/strict'),fs=require('fs');
const A='android-wca/app/src/main/assets/';
const J='android-wca/app/src/main/java/com/wca/independente/';

// Causa do defeito relatado: abria animando e fechava seco no aparelho.
// O fechamento consultava prefers-reduced-motion do sistema, a abertura nao.
// Regra: quem decide e SOMENTE a chave "Animacao ao abrir e fechar janelas"
// do proprio app (window.wcaAnimacoes / IdiomaWca.animacoes).
const telas=fs.readdirSync(A).filter(f=>f.endsWith('.html'));
for(const f of telas){
  const s=fs.readFileSync(A+f,'utf8');
  assert(!s.includes('prefers-reduced-motion:reduce'),
    `${f}: o sistema nao pode desligar a animacao (abre animado e fecha seco)`);
  assert(!/matchMedia\([^)]*prefers-reduced-motion/.test(s),
    `${f}: JS nao deve consultar prefers-reduced-motion`);
}

// editor: abrir e fechar usam a MESMA condicao de chave
const ed=fs.readFileSync(A+'tarefas-editor.html','utf8');
const abre=ed.includes('function animarEntrada(no,modo){if(!no||window.wcaAnimacoes===false');
assert(abre,'animarEntrada deve depender apenas da chave do app');
assert(ed.includes('function fecharJanela(no){') && ed.includes('const reduz=window.wcaAnimacoes===false;'),
  'fecharJanela deve depender apenas da chave do app');
assert(!ed.includes("window.matchMedia&&window.matchMedia('(prefers-reduced-motion: reduce)')"),
  'nenhuma janela pode desistir da animacao por reduced-motion');

// todas as janelas e paineis continuam animando nos dois sentidos
for(const k of ["animarEntrada(fundo,'janela');\n  const primeiro=card.querySelector('.task-picker-tile')",
                "document.body.append(fundo);animarEntrada(fundo,'janela');cancelar.focus()",
                "document.body.append(fundo);janelaDeEscolha=fundo;animarEntrada(fundo,'janela');const atual=lista.querySelector",  // 12/12, 10:27: a janela de escolha passou a lembrar do no, o animarEntrada continua logo depois do append
                "{duration:480,easing:'ease-out'}",
                "{duration:320,easing:'ease-in',fill:'forwards'}",
                'function fecharPainel(painel)'])
  assert(ed.includes(k),'faltou: '+k);

// nativo: DialogoAnimado anima abrir e fechar pela chave do app
const da=fs.readFileSync(J+'DialogoAnimado.kt','utf8');
assert(da.includes('if (abrindo) 480L else 400L'),'duracoes 480/400');
assert(da.includes('!IdiomaWca.animacoes(owner)'),'nativo deve usar a chave do app');
assert(da.includes('private fun contemWebView'),'deteccao de WebView em profundidade (telas com moldura)');
// a moldura injetada nao pode desligar por reduced-motion
const mol=fs.readFileSync(J+'MolduraDialogo.kt','utf8');
assert(!mol.includes('prefers-reduced-motion:reduce'),'MolduraDialogo nao pode desligar por reduced-motion');
assert(mol.includes('.overlay[data-aberta]>.confirm'),'moldura anima confirmacoes reexibidas');
// transicao de tela nao pode deixar o #app invisivel (regressao: fill forwards sem cancel)
assert(ed.includes('function trocarTela(modoOrigem,depois)'),'trocarTela ausente');
const iTroca=ed.indexOf('function trocarTela');
const trechoTroca=ed.slice(iTroca, iTroca+1200);
assert(trechoTroca.includes('a.cancel()')||trechoTroca.includes('.cancel()'),
  'trocarTela precisa cancelar a animacao de saida (senao o #app fica com opacidade 0)');
assert(trechoTroca.includes("area.style.opacity=''"),'trocarTela precisa limpar a opacidade inline');
assert(!trechoTroca.includes("fill:'forwards'})")||trechoTroca.includes('limpar()'),
  'animacao com fill forwards exige limpeza explicita');
console.log('Animacoes dependem apenas da chave do app, em todas as telas OK');
