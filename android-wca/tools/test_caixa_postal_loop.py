# -*- coding: utf-8 -*-
"""Regressao do travamento de 21/12 (1.1.201): tocar no campo de audio abria a
lista e a resposta da lista reabria a lista — um pedido infinito de
abrirListaAudios x atualizarAudios que congelava o aplicativo inteiro.

Este teste roda a pagina REAL em jsdom com uma ponte falsa que responde
SINCRONAMENTE (pior caso): sem o corte do loop, a recursao estoura aqui.
"""
import os
import pathlib
import subprocess
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
TOOLS = pathlib.Path(__file__).resolve().parent

JS = r"""
const {TextDecoder,TextEncoder}=require('util');globalThis.TextDecoder=TextDecoder;globalThis.TextEncoder=TextEncoder;
const assert=require('node:assert/strict');const fs=require('fs');const {JSDOM}=require('jsdom');

let audios=0;const pedidos=[];
const html=fs.readFileSync('android-wca/app/src/main/assets/caixa-postal.html','utf8');
const dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.TextDecoder=globalThis.TextDecoder;w.Postal={
 inicializar(){pedidos.push('inicializar')},dispositivos(){pedidos.push('dispositivos')},chamadas(){},sincronizar(){},carregar(){},fechar(){},
 escolherAudio(){},testarAudio(){},pararAudio(){},salvar(){},limparChamadas(){},paginaPronta(){pedidos.push('paginaPronta')},
 audios(){audios++;w.atualizarAudios([{nome:'voicemail.ogg',caminho:'/x/voicemail.ogg',padrao:true}])}}}});
const w=dom.window,d=w.document,$=id=>d.getElementById(id);
// 21/12: o init da pagina tem que rodar ATE' O FIM — um erro de digitacao
// (tr() no lugar de trUi()) ja' matou tudo depois dele: sem estado, sem contas,
// sem salvar, sem fechar. Este teste pega essa CLASSE de bug em runtime.
assert.ok(pedidos.includes('inicializar'),'INIT DA PAGINA NAO RODOU (estadoInicial nunca pedido): '+pedidos.join(','));
assert.ok(pedidos.includes('dispositivos'),'INIT DA PAGINA NAO RODOU (contas nunca pedidas): '+pedidos.join(','));
assert.ok(pedidos.includes('paginaPronta'),'INIT DA PAGINA NAO RODOU (fila nunca liberada): '+pedidos.join(','));
$('audio').click();
$('audio').click();
assert.ok(audios<=4,'LOOP: abrirListaAudios x atualizarAudios fez '+audios+' pedidos');
console.log('sem loop: '+audios+' pedidos; init: '+pedidos.join(','));
// O init liga setInterval(...) que seguram o node vivo pra sempre — sai aqui.
process.exit(0);
"""


class LoopDaLista(unittest.TestCase):
    def test_a_lista_nao_vira_pedido_infinito(self):
        if not (TOOLS / 'node_modules' / 'jsdom').is_dir():
            self.skipTest('jsdom ausente (cd android-wca/tools && npm install)')
        ambiente = dict(os.environ)
        ambiente['NODE_PATH'] = str(TOOLS / 'node_modules')
        r = subprocess.run(['node', '-e', JS], cwd=str(RAIZ), env=ambiente,
                           capture_output=True, text=True, timeout=60)
        self.assertEqual(r.returncode, 0, r.stderr[-800:])
        self.assertIn('sem loop:', r.stdout)
        self.assertIn('paginaPronta', r.stdout, 'o init da pagina precisa chegar ao fim')


if __name__ == '__main__':
    unittest.main()
