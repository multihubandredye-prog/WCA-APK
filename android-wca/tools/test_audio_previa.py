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
    def test_a_previa_toca_o_arquivo_original(self):
        # 1.1.186: depois de salvar/atualizar a previa tocava o convertido de
        # chamada (16 kHz mono) e soava "distorcida/espacial" no alto-falante.
        # A previa passa a tocar SEMPRE o original escolhido; o convertido
        # (auto-call.mp3) continua existindo so' para tocar dentro da chamada.
        s=(BASE/'java/com/wca/independente/CaixaPostal.kt').read_text()
        self.assertIn('auto-call.orig', s, 'o original escolhido fica guardado ao lado do convertido')
        self.assertIn('FileInputStream(source).use { it.copyTo(outOrig) }', s,
                      'o salvamento guarda uma copia fiel do que o usuario escolheu')
        self.assertIn('val audioTela = when {', s, 'a tela escolhe a melhor fonte da previa')
        self.assertIn('orig.absolutePath', s)
        self.assertIn('else -> audioSalvo', s, 'sem original recuperavel mostra o convertido (nao mente)')
        self.assertIn('.put("audio",audioTela)', s)
        guia=(BASE/'assets/ajuda-wca.html').read_text()
        self.assertIn('A prévia toca o arquivo escolhido como ele é.', guia,
                      'o guia avisa que a chamada soa na qualidade da chamada')

    def test_a_copia_fiel_nao_envenena(self):
        # 1.1.188: quem atualizou e salvou SEM original guardado fazia o app
        # copiar o proprio convertido como "copia fiel" — a previa continuava
        # "convertida" para sempre. Agora: (a) a copia nunca nasce do convertido
        # nem de si mesma; (b) uma copia igual ao convertido e' descartada; (c) o
        # nome salvo igual ao do padrao leva a previa de volta para o padrao.
        s=(BASE/'java/com/wca/independente/CaixaPostal.kt').read_text()
        self.assertIn('source.canonicalPath != target.canonicalPath', s,
                      'nunca guarda como original uma copia do convertido')
        self.assertIn('source.canonicalPath != origAtual.canonicalPath', s,
                      'nunca regrava a copia a partir de si mesma')
        self.assertIn('val envenenada =', s, 'a copia igual ao convertido e descartada')
        self.assertIn('resumoArquivo', s, 'a comparacao e de bytes de verdade')
        self.assertIn('nomeSalvo == padrao.name', s,
                      'o voicemail padrao se cura sozinho, sem precisar salvar')
        self.assertIn('padrao.absolutePath', s)
