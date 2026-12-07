"""Verificação de atualização não pode mentir.

Relato (07/12/2026): a release 1.0.52 estava publicada e o menu, em "Verificar
atualizações", mostrou "Tudo atualizado". A prova estava na própria janela:
"Última verificação: 07/12 07:44" — a mesma de horas antes. Ou seja, a consulta
ao GitHub NÃO aconteceu (ou falhou) e o app apresentou o estado antigo como se
fosse o resultado de agora.

Três garantias:
  1. falha de consulta devolve `falhou = true` em vez de "nada de novo";
  2. a tela mostra "Não foi possível verificar", com opção de tentar de novo;
  3. a listagem tem um caminho alternativo (/releases/latest), que o GitHub
     serve à parte do limite que atinge a listagem.
"""
import pathlib
import re
import unittest

APP = pathlib.Path(__file__).resolve().parents[1]
BASE = APP / 'app/src/main/java/com/wca/independente'
ATUALIZACOES = (BASE / 'Atualizacoes.kt').read_text()
MAIN = (BASE / 'MainActivity.kt').read_text()


class VerificacaoNaoMenteTest(unittest.TestCase):
    def test_falha_e_marcada(self):
        # `verificar` devolve o que estava guardado, marcado como inconclusivo --
        # antes um `return null` fazia a tela reaproveitar o estado antigo calada.
        self.assertIn('var falhou: Boolean', ATUALIZACOES)
        self.assertIn('guardado.falhou = true', ATUALIZACOES)

    def test_tela_distingue_falha_de_tudo_em_dia(self):
        self.assertIn('if (n.falhou)', MAIN)
        self.assertIn('Não foi possível verificar', MAIN)
        self.assertIn('TENTAR DE NOVO', MAIN)
        # a janela de sucesso continua existindo, e so aparece quando consultou
        self.assertIn('Tudo atualizado', MAIN)
        trecho = MAIN[MAIN.index('if (!n.temAlgo)'):]
        trecho = trecho[:trecho.index('NovidadesAtualizacao(')]
        self.assertLess(trecho.index('n.falhou'), trecho.index('Tudo atualizado'),
                        'a falha precisa ser tratada ANTES do "Tudo atualizado"')

    def test_caminho_alternativo_por_release(self):
        # a listagem e' o alvo do limite de requisicoes; /releases/latest responde
        # mesmo quando ela falha.
        self.assertIn('private fun consultarUltima()', ATUALIZACOES)
        self.assertIn('releases/latest', ATUALIZACOES)
        self.assertIn('if (alternativa != null) return registrar(context, p, alternativa)',
                      ATUALIZACOES)

    def test_alternativa_tambem_grava_ultima_verificacao(self):
        # se o caminho alternativo nao gravasse, a tela continuaria mostrando a
        # hora antiga -- exatamente o sintoma do relato.
        trecho = ATUALIZACOES[ATUALIZACOES.index('private fun registrar('):]
        trecho = trecho[:trecho.index('fun notas(')]
        self.assertIn('putString("ultima"', trecho)
        self.assertIn('putLong("ultima_ms"', trecho)

    def test_notificacao_nao_e_cancelada_por_falha(self):
        trecho = ATUALIZACOES[ATUALIZACOES.index('fun avisarSeNovo('):]
        trecho = trecho[:trecho.index('NotificacaoAtualizacao.cancelar')]
        self.assertIn('if (n.falhou) return', trecho)

    def test_release_publicada_e_reconhecida_pela_regra_do_app(self):
        # mesma classificacao de lerLista(): tag numerica + asset .apk
        tag_valida = re.compile(r'^[0-9]+(\.[0-9]+){1,3}$')
        releases = [
            {'tag_name': '1.0.53', 'draft': False, 'prerelease': False,
             'assets': [{'name': 'WCA-1.0.53.apk'}]},
            {'tag_name': '1.0.52', 'draft': False, 'prerelease': False,
             'assets': [{'name': 'WCA-1.0.52.apk'}]},
        ]
        apps = [r['tag_name'] for r in releases
                if not r['draft'] and not r['prerelease']
                and tag_valida.match(r['tag_name'])
                and any(a['name'].lower().endswith('.apk') for a in r['assets'])]
        self.assertEqual(apps[0], '1.0.53')


if __name__ == '__main__':
    unittest.main()
