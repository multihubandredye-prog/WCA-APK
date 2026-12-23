"""Atualizacao ja instalada nao pode continuar aparecendo.

Caso real (print de 1.0.45): com o app ja na 1.0.45, o cartao da aba INSTALACAO
mostrava "Aplicativo 1.0.45 -> 1.0.45". A verificacao guarda a versao REMOTA da
consulta; sem revalidar contra o que esta instalado, o aviso sobrevivia ate a
proxima consulta (uma hora depois).

Duas barreiras, testadas aqui:
  1. Atualizacoes.novidades() e verificar() comparam com a versao instalada agora.
  2. CartaoAtualizacao.update() descarta versao igual a instalada.
"""
import unittest
from pathlib import Path

BASE = Path(__file__).resolve().parents[1] / 'app/src/main/java/com/wca/independente'


def trecho(texto, inicio, fim):
    return texto.split(inicio, 1)[1].split(fim, 1)[0]


class JaInstaladaTest(unittest.TestCase):
    def setUp(self):
        self.u = (BASE / 'Atualizacoes.kt').read_text()
        self.c = (BASE / 'CartaoAtualizacao.kt').read_text()

    def test_novidades_compara_com_a_versao_instalada(self):
        corpo = trecho(self.u, 'fun novidades(context: Context): Novidades {', '\n    /**')
        # a fonte do cartao precisa revalidar, nao devolver o guardado cru
        self.assertIn('versaoDoApp(context)', corpo)
        self.assertIn('versaoDaApi(context)', corpo)
        self.assertIn('maisNova(', corpo)

    def test_api_nao_instalada_continua_sendo_novidade(self):
        corpo = trecho(self.u, 'fun novidades(context: Context): Novidades {', '\n    /**')
        self.assertIn('apiLocal.isBlank()', corpo)

    def test_verificar_nao_grava_versao_que_ja_esta_instalada(self):
        corpo = trecho(self.u, 'fun checkForUpdates(context: Context', 'fun notas(')
        self.assertIn('val appGuardar = appNova?.takeIf', corpo)
        self.assertIn('val apiGuardar = apiNova?.takeIf', corpo)
        self.assertIn('.putString("app", appGuardar ?: "")', corpo)
        self.assertIn('.putString("api", apiGuardar ?: "")', corpo)
        self.assertIn('if (appGuardar != null) releaseApp.apkUrl', corpo)

    def test_cartao_descarta_versao_igual(self):
        self.assertIn('private fun mesmaVersao(a: String, b: String)', self.c)
        self.assertIn('!mesmaVersao(appNova, appAtual)', self.c)
        self.assertIn('!mesmaVersao(apiNova, apiAtual)', self.c)
        # sem nada novo, o cartao some em vez de ficar vazio
        self.assertIn('if (!temApp && !temApi) { ocultar(); return }', self.c)

    def test_aviso_pendente_e_cancelado(self):
        corpo = trecho(self.u, 'fun avisarSeNovo(context: Context, n: Novidades) {', 'val p = prefs(context)')
        self.assertIn('NotificacaoAtualizacao.cancel(context)', corpo)


if __name__ == '__main__':
    unittest.main()
