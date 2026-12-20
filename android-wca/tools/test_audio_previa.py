from pathlib import Path
import unittest
BASE=Path(__file__).resolve().parents[1]/'app/src/main'
class AudioPreviaTest(unittest.TestCase):
    def test_reproducao_local_nao_faz_chamada(self):
        src=(BASE/'java/com/wca/independente/CaixaPostal.kt').read_text()
        html=(BASE/'assets/caixa-postal.html').read_text()
        preview=src.split('@JavascriptInterface fun testarAudio',1)[1].split('@JavascriptInterface fun escolherAudio',1)[0]
        for part in ('File("/storage/emulated/0").canonicalFile','File(caminho).canonicalFile','20_000_000','setDataSource(it.fd)','prepareAsync()', 'liberarPlayer()'):
            self.assertIn(part,preview)
        # 20/12: a instrução saiu da tela do sistema ("não é pra ser exibido na
        # tela") e passou a valer no guia de ajuda; o status do teste ficou curto.
        self.assertNotIn('não realiza uma chamada', html)
        guia = (BASE/'assets/ajuda-wca.html').read_text()
        self.assertIn('O teste reproduz o arquivo neste aparelho; não realiza uma chamada.', guia)
        self.assertIn('Reproduzindo no aparelho.', src)
        self.assertNotIn('ApiLocal.requisicao', preview)
    def test_integracao_preserva_segurança_basica(self):
        s=(BASE/'java/com/wca/independente/CaixaPostal.kt').read_text()
        for part in ('/call/auto-policy','"PUT"','WHATSAPP_AUTO_REJECT_CALL','AtomicFile(file)','file.readText()==original','reiniciar { update','20_000_000','id in idPermitidos.get()'):
            self.assertIn(part,s)
