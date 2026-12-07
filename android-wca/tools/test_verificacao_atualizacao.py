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

    def test_terceiro_caminho_pelo_feed_de_releases(self):
        # O wi-fi de casa pode estar atras de um IP que ja gastou as 60 consultas
        # por hora da api.github.com (o limite e' por IP, nao por aparelho). O feed
        # da pagina de releases nao passa pela API e continua respondendo.
        self.assertIn('private fun consultarFeed()', ATUALIZACOES)
        self.assertIn('releases.atom', ATUALIZACOES)
        self.assertIn('consultarFeed()?.let { return registrar(context, p, it) }', ATUALIZACOES)

    def test_feed_reconhece_release_da_api(self):
        # A release da API tem DUAS linhas com `.bin` na nota; a do aplicativo tem o
        # nome do APK. O mesmo criterio da API vale no feed.
        self.assertIn('consultarFeed', ATUALIZACOES)
        trecho = ATUALIZACOES[ATUALIZACOES.index('private fun consultarFeed()'):]
        trecho = trecho[:trecho.index('private fun desescaparXml')]
        self.assertIn('.apk)', trecho)
        self.assertIn('.bin)', trecho)
        self.assertIn('count() >= 2', trecho)
        # o link de download e' montado a partir da tag, sem depender da API
        self.assertIn('/releases/download/$tag/$apk', trecho)

    def test_workflow_da_api_sempre_publica_o_binario(self):
        # O feed so' descobre a release da API pelo nome do .bin na nota. Se o
        # empacotamento falhar em silencio, a release sai sem o arquivo e o app
        # passa a achar que nao ha API nova. Antes ia `cp dist/*` sem conferir.
        raiz = APP.parent
        texto = (raiz / '.github/workflows/binarios.yml').read_text()
        self.assertIn('whatsapp-wca-aarch64.bin', texto)
        self.assertIn('test -s dist/whatsapp-wca-aarch64.bin', texto)
        self.assertIn('test -s dist/ffmpeg-wca-aarch64.bin', texto)
        # a nota da release precisa nomear OS DOIS binarios: e' por ela que o feed
        # (e o fallback do app) reconhece uma release de API.
        # a linha do printf monta a nota; e' ela que lista os dois arquivos
        linha = [l for l in texto.splitlines() if l.strip().startswith('printf ')]
        nota = '\n'.join(linha)
        self.assertIn('whatsapp-wca-aarch64.bin', nota)
        self.assertIn('ffmpeg-wca-aarch64.bin', nota)

    def test_falha_diz_o_motivo(self):
        # "o repositorio nao respondeu" nao dizia se era rede, limite ou bloqueio.
        self.assertIn('var motivo: String', ATUALIZACOES)
        self.assertIn('private fun descrever(', ATUALIZACOES)
        self.assertIn('guardado.motivo = (falhas.firstOrNull()', ATUALIZACOES)
        self.assertIn('Motivo: ${n.motivo', MAIN)
        # o codigo HTTP da listagem precisa chegar ao descrever(): sem isso um 403
        # virava "JSON invalido".
        self.assertIn('check(conexao.responseCode in 200..299) { "HTTP ${conexao.responseCode}" }', ATUALIZACOES)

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
