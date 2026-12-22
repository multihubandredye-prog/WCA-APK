"""Núcleo da API separado do pacote e sempre verificado antes de rodar.

O binário vem da release da versão da API (tag ``<versão>``), com o
SHA-256 do ``manifest.json`` — nada de arquivo fixo dentro do APK.
"""
from pathlib import Path
import unittest

BASE = Path(__file__).resolve().parents[1] / "app/src/main"


class NucleoIndependenteTest(unittest.TestCase):
    def test_nucleo_separado_e_verificado(self):
        p = (BASE / "java/com/wca/independente/Preparacao.kt").read_text()
        api = (BASE / "java/com/wca/independente/ApiLocal.kt").read_text()
        # Nada de binário dentro do APK.
        self.assertFalse((BASE / "assets/core/whatsapp-wca-independente.bin").exists())
        self.assertNotIn('context.assets.open("core/', api)
        # O download usa a release de binários do próprio repositório.
        # A release de binários desce de posição a cada versão publicada: a
        # listagem precisa ser paginaa, não uma janela fixa de 30 itens.
        self.assertIn("releases?per_page=100", p)
        self.assertIn("MAX_PAGINAS", p)
        self.assertIn('"$REPO&page=$pagina"', p)
        self.assertIn('Regex("^[0-9]+', p)
        self.assertIn("whatsapp-wca-aarch64.bin", p)
        self.assertIn("ffmpeg-wca-aarch64.bin", p)
        # Integridade conferida em três pontos: origem, cópia e instalado.
        self.assertIn("binarioIndependenteValido(preparedBin)", p)
        self.assertIn("binarioIndependenteValido(installed, esperado)", p)
        self.assertIn("binarioIndependenteValido(source, esperado)", p)
        self.assertIn("android.util.AtomicFile(installed)", p)
        # O SHA-256 vem do manifest, não de uma constante que envelhece.
        self.assertIn('manifest.getJSONObject("assets").getJSONObject(nameText)', p)
        self.assertIn("Preparacao.nucleoIndependente(context, binDir, report)", api)

    def test_regex_do_caminho_escrito_corretamente_em_kotlin(self):
        """Em Kotlin a barra invertida do regex precisa ser duplicada na fonte."""
        p = (BASE / "java/com/wca/independente/Preparacao.kt").read_text()
        bs = chr(92)
        esperado = 'Regex("^[0-9]+' + bs * 2 + '.[0-9]+' + bs * 2 + '.[0-9]+$")'
        self.assertIn(esperado, p)
        # se aparecer barra simples antes do ponto, o Kotlin nao compila
        self.assertNotIn('+' + bs + '.', p)

    def test_origem_unica_de_download(self):
        """O app baixa sempre deste repositório; nunca do projeto original."""
        p = (BASE / "java/com/wca/independente/Preparacao.kt").read_text()
        self.assertIn("repos/multihubandredye-prog/WCA-APK/releases", p)
        self.assertNotIn("W-C-A_GO", p)
        self.assertNotIn("WCA-API", p)


class BuildDosBinariosTest(unittest.TestCase):
    """Um workflow só compila os dois binários, a partir deste repositório."""

    RAIZ = BASE.parents[3]

    def test_workflow_compila_api_e_ffmpeg(self):
        wf = (self.RAIZ / ".github/workflows/binarios.yml").read_text()
        self.assertIn("api:", wf)
        self.assertIn("ffmpeg:", wf)
        self.assertIn("go build", wf)
        self.assertIn("ffmpeg/build_ffmpeg_bundle.py", wf)
        self.assertIn("SHA256SUMS.txt", wf)
        # a release da API tem só os dois binários e o checksum — nada de Tasker
        self.assertNotIn("WCA-Tasker-Projetos", wf)
        self.assertNotIn(".prj.xml", wf)
        self.assertIn("api-[0-9]+.[0-9]+.[0-9]+", wf)


class CodigoDaApiTest(unittest.TestCase):
    """A API é compilada neste repositório, não copiada pronta."""

    RAIZ = BASE.parents[3]

    def test_fonte_da_api_presente(self):
        api = self.RAIZ / "api"
        for item in ("go.mod", "main.go", "config/settings.go", "usecase/send.go"):
            self.assertTrue((api / item).is_file(), item)

    def test_api_usa_o_ffmpeg_do_aplicativo(self):
        send = (self.RAIZ / "api/usecase/send.go").read_text()
        self.assertNotIn('exec.Command("ffmpeg"', send)
        self.assertIn("wcaFFmpegCmd", send)
        wrapper = (self.RAIZ / "api/usecase/wca_ffmpeg_exec.go").read_text()
        self.assertIn("WCA_FFMPEG_BIN", wrapper)
        self.assertIn("/system/bin/linker64", wrapper)

    def test_api_nao_depende_do_repositorio_antigo(self):
        mod = (self.RAIZ / "api/go.mod").read_text()
        self.assertIn("module github.com/multihubandredye-prog/WCA-APK/api", mod)
        self.assertNotIn("W-C-A_GO", mod)


if __name__ == "__main__":
    unittest.main()
