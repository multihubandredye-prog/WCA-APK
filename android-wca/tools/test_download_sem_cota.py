"""O download da API não pode depender da cota de IP do GitHub.

Print de 12/12/2026 (08:54), Redmi Note 8, 4G: "NÃO FOI POSSÍVEL PREPARAR — Não
foi possível atualizar a API: GitHub respondeu HTTP 403." A release 1.3.53 estava
publicada e o endereço do binário respondia 302; o 403 vinha da LISTAGEM
(`api.github.com/repos/.../releases`), que sem token libera poucas consultas por
hora por IP e conta todos os aparelhos que saem pelo mesmo endereço da operadora.

O aplicativo já tinha aprendido isso no cartão de atualização — `Atualizacoes`
cai para `/releases/latest` e depois para o feed Atom. Quem não tinha fallback
era o download. Este arquivo trava três coisas:

  1. antes de declarar falha, o download tenta os endereços diretos da release;
  2. esses endereços são de `github.com` (sem cota), nunca de `api.github.com`;
  3. sem o tamanho vindo da listagem, a conferência ainda é exata: o tamanho
     real baixado é o que entra no manifest, e a verificação posterior compara
     com ele (tamanho zero no manifest reprovaria tudo).
"""
import json
import pathlib
import re
import unittest

APP = pathlib.Path(__file__).resolve().parents[1]
PREP = (APP / 'app/src/main/java/com/wca/independente/Preparacao.kt').read_text(encoding='utf-8')


class TravaBase(unittest.TestCase):
    def _tem(self, trecho, onde=None):
        """assertIn sem imprimir o arquivo inteiro quando falha."""
        self.assertTrue(trecho in (onde if onde is not None else PREP), 'falta: %r' % trecho)


class CaidoDireto(TravaBase):
    def setUp(self):
        i = PREP.index('private fun releasePelosEnderecosDiretos')
        self.fallback = PREP[i:i + 2200]

    def test_falha_da_listagem_nao_e_fim_de_linha(self):
        # a chamada do caminho direto vem depois do laço de páginas e antes do throw
        corpo = PREP[PREP.index('private fun latestRelease'):PREP.index('private fun releasePelosEnderecosDiretos')]
        self._tem('runCatching { releasePelosEnderecosDiretos() }.getOrNull()?.let { return it }', corpo)
        self.assertLess(corpo.index('releasePelosEnderecosDiretos'),
                        corpo.index('Nenhuma release de binários'))

    def test_enderecos_fora_da_api_de_listagem(self):
        self._tem('private const val FEED = "https://github.com/', PREP)
        self._tem('private const val BAIXAR = "https://github.com/', PREP)
        # o caminho direto não pode, nem por engano, bater em api.github.com
        self.assertNotIn('api.github.com', self.fallback)
        self._tem('texto(FEED)', self.fallback)
        self._tem('$BAIXAR/$tag/" + SOMAS', self.fallback)

    def test_so_a_release_com_os_dois_binarios(self):
        # a release do aplicativo traz só o APK no SHA256SUMS: tem de ser descartada
        self._tem('if (achados.size == filenames.size)', self.fallback)
        self._tem('tags.take(10)', self.fallback)

    def test_id_sintetico_nunca_confunde(self):
        i = self.fallback.index('return Release(tag,')
        linha = self.fallback[i:i + 120]
        self._tem('-(tag.hashCode().toLong() and 0x7fffffffL) - 1L', linha)
        # negativo: os ids do GitHub são positivos, e -0 não existe (o -1 garante)

    def test_teto_de_resposta(self):
        i = PREP.index('private fun texto(endereco: String)')
        self._tem('require(total <= 4 * 1024 * 1024)', PREP[i:i + 900])

    def test_a_mensagem_de_cota_diz_o_que_fazer(self):
        # a mensagem de cota é a constante SEU: texto interpolado não casa com o
        # catálogo (IdiomaWca/TraducaoGlobal traduzem a frase INTEIRA), então o
        # usuário veria português mesmo com o aplicativo em inglês.
        i = PREP.index('if (status == 403 || status == 429)')
        ramo = PREP[i:PREP.index('throw IllegalStateException("GitHub respondeu HTTP', i)]
        self._tem('throw IllegalStateException(COTA_CHEIA)', ramo)
        linhas = [l.strip() for l in ramo.splitlines() if l.strip() and not l.strip().startswith('//')]
        com_numero = [l for l in linhas if '$status' in l]
        # o número vive SÓ no log: a mensagem na tela é texto fixo, traduzível
        self.assertEqual(com_numero, ['android.util.Log.w("WCA", "GitHub respondeu HTTP $status")'],
                         'sobrou $status na mensagem visível: %r' % com_numero)
        # o número não se perde: vai para o logcat
        self._tem('android.util.Log.w("WCA", "GitHub respondeu HTTP $status")', ramo)
        self._tem('private const val COTA_CHEIA =', PREP)


class TamanhoSemListagem(TravaBase):
    def test_content_length_preenche_o_vazio(self):
        i = PREP.index('private fun download(a: Asset')
        bloco = PREP[i:i + 1800]
        self._tem('val esperado = if (a.size > 0L) a.size else c.contentLengthLong', bloco)
        self._tem('require(esperado in 1..LIMIT)', bloco)
        # nem o teto nem a barra de progresso podem dividir por um tamanho desconhecido
        self._tem('require(total <= esperado && total <= LIMIT)', bloco)
        self._tem('val pct = (total * 100 / esperado).toInt()', bloco)
        self._tem('require(total == esperado && hex(md) == a.sha)', bloco)
        self._tem('return total', bloco)

    def test_manifest_grava_o_tamanho_baixado(self):
        i = PREP.index('val baixados = r.assets.mapIndexed')
        bloco = PREP[i:i + 800]
        self._tem('asset.copy(size = download(asset, tmp, ETAPA_BINARIO)', bloco)
        self._tem('baixados.forEach { assets.put(it.name, JSONObject()', bloco)
        self._tem('.put("size", it.size).put("sha256", it.sha)', bloco)
        # se voltasse a usar r.assets aqui, a release do caminho direto gravaria size:0
        # e a verificação final reprovaria o pacote inteiro
        self.assertNotIn('r.assets.forEach { assets.put', bloco)

    def test_aprovacao_de_host_continua_a_mesma(self):
        # o caminho novo não abre porta para endereço fora da lista
        i = PREP.index('private fun approved(url: URL)')
        linha = PREP[i:PREP.index('}', PREP.index('host in setOf', i))].splitlines()
        declarada = [l.strip() for l in linha if 'host in setOf' in l][0]
        for host in ('api.github.com', 'github.com', 'release-assets.githubusercontent.com',
                     'objects.githubusercontent.com'):
            self._tem('"%s"' % host, declarada)
        self.assertEqual(declarada.count('"'), 8)  # exatamente os quatro hosts, nenhum a mais

    def test_manifest_guarda_a_url_do_asset(self):
        # sem URL no manifest, o auto-reparo do núcleo separado não tem de onde baixar
        i = PREP.index('.put("size", it.size)')
        self._tem('.put("url", it.url)', PREP[i:i + 200])

    def test_a_frase_de_cota_esta_nos_cinco_catalogos(self):
        # string fechada (o Kotlin não compila com aspa pendurada) E tradusada:
        # foi assim que a 1.1.57 avisou em português um erro de rede no meio do 4G.
        i = PREP.index('private const val COTA_CHEIA')
        declaracao = PREP[i:PREP.index('private', i + 10)]
        frases = re.findall(r'"([^"]*)"', declaracao)
        self.assertEqual(len(frases), 1, 'a constante tem de ser UMA string fechada: %r' % frases)
        frase = frases[0]
        self.assertGreater(len(frase), 40, 'mensagem sem instrução útil')
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads((APP / 'app/src/main/assets/idiomas' / ('%s.json' % idioma)).read_text(encoding='utf-8'))
            self.assertTrue(frase in d, 'frase de cota ausente do catálogo %s' % idioma)
            self.assertNotIn('$', d[frase], '%s: tradução com $ não casaria em runtime' % idioma)


if __name__ == '__main__':
    unittest.main()
