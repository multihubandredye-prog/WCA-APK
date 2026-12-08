// Guia de Ajuda: conteudo completo, busca e fechamento pela ponte.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/ajuda-wca.html', 'utf8');

const d = new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) {
  w.scrollTo = () => {};
  w.HTMLElement.prototype.scrollIntoView = function(){ w.__rolou = this.id; };
  w.AjudaBridge = {fechar(){ w.__fechou = true; }};
}});
const w = d.window;

// 1) o guia cobre todas as tarefas e gatilhos da grade/editor
const texto = w.document.body.textContent;
const TAREFAS = ['Texto','Texto com citação','Imagem','Vídeo','Áudio','Arquivo','Botões interativos',
  'Lista de opções','Cartão Pix','Link','Localização','Apagar mensagem','Apagar todos os status',
  'Apagar status por ID','Status de texto','Status com imagem','Status com vídeo','Responder ao status',
  'Enquete','Obter avatar','Atualizar fotos da agenda','Remover fotos da agenda','Alterar nome do perfil',
  'Marcar como lida','Fixar conversa','Mensagens temporárias','Criar grupo','Tornar administradores',
  'Alterar avatar do grupo','Alterar nome do grupo','Modo anúncio do grupo','Restrição do grupo',
  'Tópico do grupo','Eliminar grupos'];
for (const t of TAREFAS) assert(texto.includes(t), 'falta a tarefa no guia: ' + t);

const GATILHOS = ['Texto específico','Clique em botão','Qualquer mensagem','Imagem','Áudio','Vídeo',
  'Documento ou arquivo','Mídias','Figurinha','Enquete recebida','Resposta de enquete','Link recebido',
  'Localização recebida','Mensagem apagada','Boas-vindas','Resposta ao status','Faixa de dias e horários'];
for (const g of GATILHOS) assert(texto.includes(g), 'falta o gatilho no guia: ' + g);

for (const tema of ['INSTALAÇÃO','CONEXÕES','PERFIS','ENVIOS','RECEBIMENTOS','Configurações da API',
                    'Atualizações','Premium','Avaliações','caixa postal','Criar um perfil','Limites'])
  assert(texto.includes(tema), 'falta a secao no guia: ' + tema);

// 2) a busca filtra e abre o que casa
const busca = w.document.getElementById('busca');
busca.value = 'pix';
busca.dispatchEvent(new w.Event('input'));
return new Promise(resolve => setTimeout(() => {
  const visiveis = [...w.document.querySelectorAll('section.secao')].filter(s => s.style.display !== 'none');
  assert.equal(visiveis.length > 0, true, 'a busca precisa achar alguma secao');
  const abertos = [...w.document.querySelectorAll('details[open]')].filter(x => x.style.display !== 'none');
  assert(abertos.length > 0, 'a busca precisa abrir as caixas que casam');
  assert.equal(w.document.getElementById('semresultado').style.display, 'none');

  // 3) termo sem resultado mostra o aviso
  busca.value = 'zzzznadaaqui';
  busca.dispatchEvent(new w.Event('input'));
  setTimeout(() => {
    assert.equal(w.document.getElementById('semresultado').style.display, 'block');

    // 4) o botao x fecha pela ponte e o indice rola para a secao
    w.document.querySelector('[data-acao="fechar"]').click();
    assert.equal(w.__fechou, true);
    [...w.document.querySelectorAll('.indice a')][3].click();
    assert(w.__rolou, 'o indice precisa rolar para a secao');
    console.log('Guia: cobertura completa, busca, sem-resultado e fechamento OK');
    w.close(); resolve();
  }, 250);
}, 250));
