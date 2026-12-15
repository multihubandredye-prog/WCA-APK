# -*- coding: utf-8 -*-
"""1.1.119 -- os guardas cobram o resumo LIGADO por padrao e a lista de variaveis fora da tela."""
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
    passos.append('%s: %r' % (p.name, de[:40]))


T = 'android-wca/tools/test_propriedades_perfil.py'
# ARMAZ e LEITOR tem de dar o MESMO padrao: senao o validador confere um perfil com um criterio
# (resumo ignorado) e o motor roda com outro (resumo acionando). Sao tres pontos no arquivo.
trocar(T, "'g.optBoolean(\"notificacaoSemGrupo\",false)'", "'g.optBoolean(\"notificacaoSemGrupo\",true)'", vezes=3)

trocar(T, "        self.assertIn('g.notificacaoSemGrupo=not?g.notificacaoSemGrupo===true:false;', EDITOR)",
       """        # 16/12, 16:45: "essa opcao deveria ser marcada por padrao". Ausente vale ligado,
        # entao perfil guardado antes da chave existir tambem passa a ignorar o resumo.
        self.assertIn('g.notificacaoSemGrupo=not?g.notificacaoSemGrupo!==false:false;', EDITOR)
        self.assertIn('cg.checked=g.notificacaoSemGrupo!==false;', EDITOR)
        self.assertIn('g.notificacaoNovos=true;g.notificacaoSemGrupo=true;', EDITOR)
        self.assertNotIn('g.notificacaoSemGrupo=false;', EDITOR, 'o gatilho novo nasceu sem o filtro')""")

trocar(T, "    def test_a_guia_fala_do_gatilho_de_notificacao(self):",
       """    def test_as_variaveis_moram_na_guia_e_nao_na_tela(self):
        # 16/12, 16:45, print do cartao: "essas informacoes aqui nao sao necesarias na tela,
        # so' na guia ... na guia deve deixar todas as instrucoes o mais detalhado possivel"
        self.assertNotIn('Nas tarefas use', EDITOR, 'a lista de variaveis voltou para o cartao')
        self.assertNotIn('Nas tarefas use', AVULSAS, 'a aba avulsa ainda mostra a lista na tela')
        for v in ('{notif_app}', '{notif_pacote}', '{notif_titulo}', '{notif_texto}', '{notif_sub}',
                  '{notif_linhas}', '{notif_categoria}', '{notif_grupo}', '{notif_hora}',
                  '{notif_data}', '{notif_data_hora}'):
            self.assertIn('<li>%s:' % v, AJUDA, 'a guia nao descreve %s' % v)
        self.assertIn('com segundos, do tipo 16:45:07', AJUDA, 'a guia nao diz o formato da hora')
        self.assertIn('true quando o aviso é a linha de resumo', AJUDA, 'a guia nao explica {notif_grupo}')
        self.assertIn('Na tarefa de Flash você escreve o título e o texto do cartão', AJUDA)

    def test_a_guia_fala_do_gatilho_de_notificacao(self):""")

D = 'android-wca/tools/test_propriedades_marcacao_dom.cjs'
trocar(D, """        assert.equal(flag.checked, false, 'a chave nova vem desligada (ninguem e' + ' pego de surpresa)');
        flag.checked = true;
        flag.dispatchEvent(new w.Event('change', {bubbles: true}));
        assert.equal(w.eval('atual.gatilhos[0].notificacaoSemGrupo'), true, 'marcar nao foi para o rascunho');
        w.eval('atual.gatilhos[0].notificacaoApp="com.whatsapp";salvar()');
        const salvo = enviados[enviados.length - 1].fluxos[0];
        assert.equal(salvo.gatilhos[0].notificacaoSemGrupo, true, 'a chave nao foi gravada no perfil');""",
       """        // 16/12, 16:45: "ignorar resumo do grupo deveria ser marcado por padrao" -- o cartao
        // de um perfil salvo antes da chave existir ja' vem marcado, e desmarcar e' que grava false
        assert.equal(flag.checked, true, 'a chave do resumo nao vem ligada por padrao');
        assert.equal(w.eval('atual.gatilhos[0].notificacaoSemGrupo'), undefined,
                     'a tela gravou a chave sem a pessoa mexer');
        flag.checked = false;
        flag.dispatchEvent(new w.Event('change', {bubbles: true}));
        assert.equal(w.eval('atual.gatilhos[0].notificacaoSemGrupo'), false, 'desmarcar nao foi para o rascunho');
        w.eval('atual.gatilhos[0].notificacaoApp="com.whatsapp";salvar()');
        const salvo = enviados[enviados.length - 1].fluxos[0];
        assert.equal(salvo.gatilhos[0].notificacaoSemGrupo, false, 'a chave nao foi gravada no perfil');""")

trocar(D, "    // 8 -- o gatilho de aviso ganha a chave do resumo de grupo",
       "    // 8 -- o gatilho de aviso tem a chave do resumo de grupo, LIGADA por padrao")

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
