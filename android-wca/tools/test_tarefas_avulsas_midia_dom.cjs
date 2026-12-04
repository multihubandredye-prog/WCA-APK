// Regressão do print dev132: "SELECIONAR ARQUIVOS" não fazia nada.
// O HTML herdado do editor chamava FluxosBridge; a aba expõe AvulsoBridge.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
let pedidos=[];
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},
    escolherMidia(t){pedidos.push(t)},
    miniatura(token){w.__miniatura=token},
    permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'Andredye',estado:'CONECTADO',principal:true}]));
// abre o seletor de tarefas e escolhe as quatro de mídia
const abrir=()=>[...doc.querySelectorAll('button')].find(b=>b.textContent.includes('+ ADICIONAR TAREFA DE ENVIO'));
const escolherTarefa=(nome)=>{
  abrir().click();
  const tile=[...doc.querySelectorAll('.task-picker-tile')].find(x=>x.textContent.trim().startsWith(nome));
  assert(tile,'tile '+nome+' não encontrado');
  tile.click();
};
for(const [nome,tipo] of [['Arquivo','DOCUMENTO'],['Vídeo','VIDEO'],['Imagem','IMAGEM'],['Áudio','AUDIO']]){
  escolherTarefa(nome);
  // ha varios botoes "SELECIONAR" na tela (uma tarefa de cada tipo): pega o da ultima tarefa
  const rotulos={Arquivo:/SELECIONAR ARQUIVOS/,Vídeo:/SELECIONAR VÍDEOS/,Imagem:/SELECIONAR IMAGENS/,Áudio:/SELECIONAR ÁUDIOS/};
  const candidatos=[...doc.querySelectorAll('#app button')].filter(b=>rotulos[nome].test(b.textContent));
  const botao=candidatos[candidatos.length-1];
  assert(botao,'sem botão de selecionar para '+nome+' :: '+[...doc.querySelectorAll('#app button')].map(b=>b.textContent.trim()).slice(0,12).join(' | '));
  botao.click();
  assert.deepEqual(pedidos.slice(-1),[tipo],'clique em '+nome+' não abriu o seletor (pedidos: '+JSON.stringify(pedidos)+')');
}
assert.equal(pedidos.length,4,'quatro tipos deveriam abrir o seletor');
// a galeria de miniaturas usa a mesma ponte e não deve quebrar com token inválido
w.miniaturaRecebida(null,null);
console.log('Mídia avulsa: arquivo, vídeo, imagem e áudio abrem o seletor OK');
