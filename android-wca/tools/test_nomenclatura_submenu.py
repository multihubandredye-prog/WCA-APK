# -*- coding: utf-8 -*-
"""Trava da nomenclatura dos caminhos (round 12 -- print de 09/12, 18:20).

O usuario: "em relacao a essa nomenclatura... la onde ta adicionar mais respostas
nao acho que faz muito sentido, teria que procurar uma logica melhor".

A logica que estava errada: a palavra "resposta" fazia dois papeis no mesmo seletor
-- (a) o que o CLIENTE envia (a linha "Resposta 1", o botao "+" com aria-label
"Adicionar resposta") e (b) o que o BOT mostra (a opcao "Mostrar mais respostas",
que na verdade abre um MENU NOVO dentro do caminho). Com dois sentidos na mesma
palavra, a opcao parecia o botao "+". A escolha foi (b) -> "Abrir um submenu", e no
construtor de enquete -> "ADICIONAR OPÇÃO" (o texto digitado la e a opcao que o
cliente toca).

O vocabulario que fica valendo:
  resposta = o que o cliente envia | opcao/menu = o que o bot mostra.
"""
import json
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
IDIOMAS = ['pt', 'en', 'fr', 'it', 'ru']
VELHAS = ['Mostrar mais respostas', 'Mais respostas', 'ADICIONAR RESPOSTA']
NOVAS = ['Abrir um submenu', 'Submenu', 'ADICIONAR OPÇÃO', '+ ADICIONAR OPÇÃO',
         '+ ADICIONAR SUBMENU', 'Opção ', 'Submenu ', 'Opções']


class NomenclaturaSubmenuTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.editor = (ASSETS / 'tarefas-editor.html').read_text(encoding='utf-8')
        cls.avulso = (ASSETS / 'tarefas-avulsas.html').read_text(encoding='utf-8')

    def test_seletor_tem_as_tres_opcoes_certas(self):
        m = re.search(r"select\(card,tr\('Enviar'\),tipo,\[(.*?)\],v=>|select\(blocoOp,tr\('Enviar'\),tipoV,\[(.*?)\],v=>", self.editor)
        self.assertIsNotNone(m, 'seletor de destino nao encontrado no editor (card de submenu)')
        # o mesmo trio aparece no card de dentro (op-vinculo) e no card compacto
        # de opcao sem regra propria: vale o que o editor casar primeiro
        trio = m.group(1) or m.group(2)
        for esperado in ["['BLOCO',tr('Ir para um menu')]",
                         "['TAREFAS',tr('Executar tarefas')]",
                         "['REGRA',tr('Abrir um submenu')]"]:
            self.assertIn(esperado, trio, 'seletor mudou: ' + trio)
        self.assertNotIn('Mostrar mais respostas', trio)

    def test_mapa_e_resumo_usam_a_mesma_palavra(self):
        self.assertIn("tr(filho.modoRamo==='REGRA'?'Submenu':'Executar tarefas')", self.editor)
        # o nome antigo nao pode sobreviver em parte nenhuma das duas telas
        for nome, texto in [('editor', self.editor), ('avulso', self.avulso)]:
            for velha in VELHAS:
                self.assertNotIn(velha, texto, f'{nome}: ainda cita "{velha}"')

    def test_enquete_acrescenta_opcao_e_nao_resposta(self):
        self.assertIn("button(tr('ADICIONAR OPÇÃO')", self.editor)
        # o campo continua sendo "resposta que aciona": la de fato e o que o cliente
        # responde na enquete -- a regra e' sobre o rotulo do que o bot MOSTRA.
        self.assertIn("tr('Resposta que aciona (opcional)')", self.editor)

    def test_o_que_e_resposta_continua_resposta(self):
        """10/12 (21:55): a linha passou a se chamar Receber/Enviar, como no AutoResponder,
        mas o que o cliente manda continua sendo uma RESPOSTA -- no dados (o.resposta), no
        aviso de remover e na trilha. Trocar a palavra no modelo seria mentir no JSON."""
        self.assertIn("tr('Receber')", self.editor)
        self.assertIn("tr('Enviar')", self.editor)
        # 12/12: o botao de criar card de dentro mudou de nome conforme o escopo; 'Regra' ficou
        # so para a raiz (o FAB da lista). A palavra do rotulo vem do nivel do card.
        self.assertIn("tr('+ ADICIONAR OPÇÃO')", self.editor)
        self.assertIn("tr('+ ADICIONAR SUBMENU')", self.editor)
        self.assertIn("tr('ADICIONAR REGRAS')", self.editor)
        self.assertIn("tr('EDITAR REGRAS')", self.editor)
        self.assertIn("tr('+ ADICIONAR REGRAS')", self.editor)
        self.assertNotIn("tr('Adicionar regra')", self.editor)
        self.assertNotIn("tr('TELA DO MENU')", self.editor)
        self.assertNotIn("btn-fab-regra", self.editor)
        self.assertNotIn("tr('+ ADICIONAR REGRA')", self.editor)
        self.assertIn("cab.append(el('h3',e.interno?tr('Submenu'):tr('Opções')))", self.editor)
        # a trilha descreve o que o card tem (11/12, 09:24: o card de dentro pode apenas
        # responder, sem abrir outro submenu -- entao nao pode ser rotulado por modo fixo)
        self.assertIn("'Respostas e tarefas deste caminho'", self.editor)
        self.assertIn("'Tarefas deste caminho'", self.editor)
        self.assertIn("el('span','· '+tr(!e.opcoes.length?'Tarefas deste caminho'", self.editor)
        self.assertIn("tr('Resposta')+': '+o.resposta", self.editor)
        self.assertIn("o.resposta=v", self.editor)

    def test_os_tres_escopos_tem_palavra_e_conta_propria(self):
        """12/12: raiz = Regra, card de dentro = Opcao, do terceiro para dentro = Submenu, e o
        numero de cada um conta no PAI -- a queixa do print das 14:17 era 'adiciono a regra 5 e
        depois na regra 15, regra 20'. A palavra sai de nivelDoCard, a conta sai de paiDoCard, e o
        badge 'Nivel N' da tela e' a mesma conta (antes o filho de uma raiz dizia 'Nivel 1')."""
        self.assertIn("function paiDoCard(f,e){if(!e||!e.interno)return null;", self.editor)
        self.assertIn("const p=paiDoCard(f,e);if(!p)return Math.max(1,blocosVisiveis(f).findIndex(x=>x===e)+1)", self.editor)
        self.assertIn("function palavraDoCard(f,e){const n=nivelDoCard(f,e);return n<=1?tr('Regra '):n===2?tr('Opção '):tr('Submenu ')}", self.editor)
        self.assertIn("return palavraDoCard(f,e)+numeroDoCard(f,e)", self.editor)
        self.assertIn("function nivelInterno(f,alvo){return nivelDoCard(f,alvo)}", self.editor)
        # o contador plano de etapas nao pode voltar a ser a origem do rotulo
        self.assertNotIn("function numeroDoCard(f,e){const n=f.etapas.findIndex(x=>x===e)", self.editor)

    def test_catalogos_nos_cinco_idiomas(self):
        # "Submenu" em ingles e igual a chave de proposito; por isso a tabela abaixo
        # espera o valor exato em cada idioma, em vez de exigir que seja diferente.
        esperado = {
            'pt': {'Abrir um submenu': 'Abrir um submenu', 'Submenu': 'Submenu',
                   'ADICIONAR OPÇÃO': 'ADICIONAR OPÇÃO', '+ ADICIONAR OPÇÃO': '+ ADICIONAR OPÇÃO',
                   '+ ADICIONAR SUBMENU': '+ ADICIONAR SUBMENU', 'Opção ': 'Opção ',
                   'Submenu ': 'Submenu ', 'Opções': 'Opções'},
            'en': {'Abrir um submenu': 'Open a submenu', 'Submenu': 'Submenu',
                   'ADICIONAR OPÇÃO': 'ADD OPTION', '+ ADICIONAR OPÇÃO': '+ ADD OPTION',
                   '+ ADICIONAR SUBMENU': '+ ADD SUBMENU', 'Opção ': 'Option ',
                   'Submenu ': 'Submenu ', 'Opções': 'Options'},
            'fr': {'Abrir um submenu': 'Ouvrir un sous-menu', 'Submenu': 'Sous-menu',
                   'ADICIONAR OPÇÃO': 'AJOUTER UNE OPTION', '+ ADICIONAR OPÇÃO': '+ AJOUTER UNE OPTION',
                   '+ ADICIONAR SUBMENU': '+ AJOUTER UN SOUS-MENU', 'Opção ': 'Option ',
                   'Submenu ': 'Sous-menu ', 'Opções': 'Possibilités'},
            'it': {'Abrir um submenu': 'Apri un sottomenu', 'Submenu': 'Sottomenu',
                   'ADICIONAR OPÇÃO': 'AGGIUNGI OPZIONE', '+ ADICIONAR OPÇÃO': '+ AGGIUNGI OPZIONE',
                   '+ ADICIONAR SUBMENU': '+ AGGIUNGI SOTTOMENU', 'Opção ': 'Opzione ',
                   'Submenu ': 'Sottomenu ', 'Opções': 'Opzioni'},
            'ru': {'Abrir um submenu': 'Открыть подменю', 'Submenu': 'Подменю',
                   'ADICIONAR OPÇÃO': 'ДОБАВИТЬ ВАРИАНТ', '+ ADICIONAR OPÇÃO': '+ ДОБАВИТЬ ВАРИАНТ',
                   '+ ADICIONAR SUBMENU': '+ ДОБАВИТЬ ПОДМЕНЮ', 'Opção ': 'Вариант ',
                   'Submenu ': 'Подменю ', 'Opções': 'Опции'},
        }
        for idi in IDIOMAS:
            catalogos = json.loads((ASSETS / 'idiomas' / f'{idi}.json').read_text(encoding='utf-8'))
            for nova in NOVAS:
                self.assertIn(nova, catalogos, f'{idi}: falta a chave "{nova}"')
                self.assertEqual(catalogos[nova], esperado[idi][nova],
                                 f'{idi}: "{nova}" traduzida como "{catalogos[nova]}"')
            for velha in VELHAS:
                self.assertNotIn(velha, catalogos, f'{idi}: a chave velha "{velha}" continua la')

    def test_editor_e_avulsa_dizem_o_mesmo(self):
        for padrao in [r"tr\('Abrir um submenu'\)", r"'Submenu'", r"tr\('ADICIONAR OPÇÃO'\)"]:
            self.assertEqual(len(re.findall(padrao, self.editor)),
                             len(re.findall(padrao, self.avulso)), padrao)


if __name__ == '__main__':
    unittest.main()
