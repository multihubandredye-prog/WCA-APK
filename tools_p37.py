# -*- coding: utf-8 -*-
"""1.1.119 -- os guardas passam a cobrar a trilha FORA da tela (o registro fica no aparelho)."""
import pathlib

passos = []


def trocar(caminho, de, para, vezes=1):
    p = pathlib.Path(caminho)
    s = p.read_text(encoding='utf-8')
    n = s.count(de)
    if n == 0 and s.count(para) == vezes:
        passos.append('%s (ja)' % p.name)
        return
    assert n == vezes, '%s: %d ancoras para %r' % (caminho, n, de[:60])
    p.write_text(s.replace(de, para), encoding='utf-8')
    passos.append('%s: %r' % (p.name, de[:36]))


T = 'android-wca/tools/test_propriedades_perfil.py'
trocar(T, """        self.assertIn("av.grupo==='true'?tr('resumo'):tr('reposta')", EDITOR,
                      'sem a marca a pessoa nao entende por que "nao casou"')""",
       """        # 16/12, 16:45: a lista saiu do cartao -- com ela o selo resumo/reposta. O registro
        # no aparelho continua (e' o que deixa a tela voltar sem mexer na coleta).
        for fora in ('app-trilho', "tr('AVISOS RECEBIDOS PELO WCA')", 'function avisosDoOuvinte()',
                     'function rotuloAviso(codigo)', 'function ouvinteConectado()'):
            self.assertNotIn(fora, EDITOR, 'a trilha voltou para a tela: %s' % fora)
        self.assertIn('.put("grupo", campos["grupo"] ?: "false")', APP, 'o registro nao guarda mais o resumo')""")

trocar(T, "'{notif_grupo}', 'AVISOS RECEBIDOS PELO WCA', '7 novas mensagens'):",
       "'{notif_grupo}', 'não lista mais essa trilha', '7 novas mensagens'):")

trocar(T, """        self.assertIn('resumo (era a linha do grupo)', AJUDA)
        self.assertIn('reposta (o mesmo conteúdo outra vez)', AJUDA)""",
       """        self.assertIn('O resumo do grupo e a re-postagem do mesmo aviso eram as duas linhas', AJUDA)
        self.assertIn('Os rótulos que o WCA dá a cada evento querem dizer', AJUDA)
        self.assertNotIn('AVISOS RECEBIDOS PELO WCA', AJUDA, 'a guia aponta para uma tela que nao existe mais')""")

D = 'android-wca/tools/test_propriedades_marcacao_dom.cjs'
trocar(D, """        const marcas = [...w.document.querySelectorAll('.app-trilho-marca')].map(n => n.textContent.trim());
        assert.deepEqual(marcas.sort(), ['reposta', 'resumo'], 'a trilha nao marcou os avisos: ' + marcas.join(','));
        assert.ok(textoDaPagina(w).includes('NÃO CASOU COM NENHUM PERFIL'), 'o rotulo do resultado sumiu');""",
       """        // 16/12, 16:45: "no caso em questao tambem essas informacoes nao sao necesarias, nao e'
        // necessario ter isso" -- a lista de avisos saiu do cartao, com o selo resumo/reposta.
        const pagina = textoDaPagina(w);
        assert.ok(!pagina.includes('AVISOS RECEBIDOS PELO WCA'), 'a lista voltou para o cartao');
        assert.equal(w.document.querySelectorAll('.app-trilho, .app-trilho-linha').length, 0,
                     'sobrou linha da trilha na tela');
        assert.equal(w.document.querySelectorAll('.app-trilho-marca').length, 0, 'sobrou o selo de resumo');
        // o que fica sao os filtros que decidem o aviso, e a ponte continua expondo o registro
        assert.ok([...w.document.querySelectorAll('.option')].some(n => n.textContent.includes('Só notificações novas')),
                  'sumiu o filtro de repostagem');
        assert.ok(w.eval('typeof window.FluxosBridge.avisosRecentes') === 'function',
                  'a ponte deixou de expor os avisos registrados');""")

C = 'android-wca/tools/conferir_apk.py'
trocar(C, """    confere('o ouvinte conta os avisos que chegaram',
            tem(dex, 'wca_avisos_recentes') and 'avisosDoOuvinte' in editor and 'avisosDoOuvinte' in avulsas)""",
       """    confere('o ouvinte conta os avisos que chegaram', tem(dex, 'wca_avisos_recentes')
            and tem(dex, 'registrarAviso') and tem(dex, 'avisosRecentes'))""")

trocar(C, """    confere('a trilha dos avisos diz qual era o caso',
            'app-trilho-marca' in editor and "tr('resumo')" in editor and "tr('reposta')" in editor)""",
       """    # 16/12, 16:45: a lista saiu do cartao (registro continua no aparelho)
    confere('o cartao do gatilho nao lista mais os avisos recebidos',
            'app-trilho' not in editor and 'AVISOS RECEBIDOS PELO WCA' not in editor
            and 'app-trilho' not in avulsas and 'AVISOS RECEBIDOS PELO WCA' not in avulsas
            and 'function avisosDoOuvinte()' not in editor)""")

trocar(C, "            and 'resumo (era a linha do grupo)' in ajuda and 'espera 45 s' in ajuda",
       "            and 'O resumo do grupo e a re-postagem do mesmo aviso eram as duas linhas' in ajuda\n"
       "            and 'espera 45 s' in ajuda and 'não lista mais essa trilha' in ajuda")

trocar(C, """                and 'resumo' in catalogo[i] and 'reposta' in catalogo[i])""",
       """                and 'não lista mais essa trilha' in catalogo[i])""")

N = 'android-wca/tools/test_notificacao_ocorrencia.py'
trocar(N, """    def test_o_cartao_do_gatilho_mostra_a_trilha(self):
        self.assertIn('function avisosDoOuvinte()', EDITOR)
        self.assertIn('function rotuloAviso(codigo)', EDITOR)
        self.assertIn("tr('AVISOS RECEBIDOS PELO WCA')", EDITOR)
        self.assertIn('ouvinteConectado()', EDITOR)""",
       """    def test_o_cartao_do_gatilho_nao_mostra_mais_a_trilha(self):
        # 16/12, 16:45, print das cinco linhas repetidas: "essas informacoes nao sao necesarias,
        # nao e' necessario ter isso". A coleta continua no aparelho (os tres testes acima); o
        # que saiu foi o lugar onde ela aparecia.
        for fora in ('function avisosDoOuvinte()', 'function rotuloAviso(codigo)',
                     "tr('AVISOS RECEBIDOS PELO WCA')", 'function ouvinteConectado()', 'app-trilho'):
            self.assertNotIn(fora, EDITOR, 'a trilha voltou para a tela: %s' % fora)""")

trocar(N, """    def test_a_trilha_nao_vira_rascunho(self):
        # Nada de estado de tela dentro do perfil: so' notificacaoApp/Campo/Novos/texto.
        self.assertNotIn('g.notificacaoTrilha', EDITOR)
        for chave in ('avisosDoOuvinte()', 'trilho.slice(0,5)'):
            self.assertIn(chave, EDITOR)""",
       """    def test_a_trilha_nao_vira_rascunho(self):
        # Nada de estado de tela dentro do perfil: so' notificacaoApp/Campo/Novos/texto/chave.
        self.assertNotIn('g.notificacaoTrilha', EDITOR)
        self.assertNotIn('trilho.slice(0,5)', EDITOR, 'sobrou pedaco da lista no rascunho')""")

# o teste dos rotulos foi trocado inteiro (a ancora antiga nao sobrevive ao corte)
N = pathlib.Path('android-wca/tools/test_notificacao_ocorrencia.py')
t = N.read_text(encoding='utf-8')
if 'test_a_guia_explica_os_rotulos_que_o_motor_da' not in t:
    raise SystemExit('sem o teste novo dos rotulos na guia')
passos.append('test_notificacao_ocorrencia.py: teste dos rotulos reescrito')

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
