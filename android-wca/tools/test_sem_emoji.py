import pathlib, unittest
ROOT = pathlib.Path(__file__).resolve().parents[1] / 'app/src/main'
# Pictogramas e emojis proibidos no projeto (proibido usar o caractere literal aqui).
SEMPRE = set(range(0x1F300, 0x1FB00)) | {0xFE0F, 0x2B50,
    0x23F0, 0x25F7, 0x2630, 0x2709, 0x275D, 0x26A0, 0x26A1, 0x2301,
    0x260E, 0x2605, 0x2606, 0x2661, 0x2665, 0x2659, 0x265B, 0x270E,
    0x27A4, 0x25B6, 0x25A0, 0x25A7, 0x2191, 0x2193, 0x21BB, 0x2304,
    0x25B4, 0x25BE, 0x2726, 0x2727, 0x1F514, 0x1F451}
# Na web (HTML/JSON) até marcas monocromáticas usam SVG; no nativo elas seguem texto.
WEB_EXTRA = {0x25CF, 0x25CB, 0x2713}

class SemEmojiTest(unittest.TestCase):
    def test_nenhum_emoji_nos_textos_e_telas(self):
        alvos = sorted((ROOT / 'assets').glob('*.html')) + sorted((ROOT / 'assets/idiomas').glob('*.json')) \
            + sorted((ROOT / 'java').rglob('*.kt')) + sorted((ROOT / 'java').rglob('*.java'))
        erros = []
        for f in alvos:
            web = f.suffix in ('.html', '.json')
            for n, linha in enumerate(f.read_text(encoding='utf8').splitlines(), 1):
                for c in linha:
                    o = ord(c)
                    if o in SEMPRE or (web and o in WEB_EXTRA):
                        if f.name == 'Avaliacoes.kt' and o == 0x2B50 and 'raw.count' in linha:
                            continue  # leitura de notas antigas (compatibilidade de dados)
                        erros.append(f'{f.name}:{n}: U+{o:04X}')
        self.assertEqual(erros, [])

    def test_editor_usa_biblioteca_svg(self):
        s = (ROOT / 'assets/tarefas-editor.html').read_text(encoding='utf8')
        for chave in ('CAMINHOS_ICONE=', 'function icone(', 'createElementNS', 'chevron()', 'setaSelecao()'):
            self.assertIn(chave, s)

    def test_pesquisa_por_prefixo_de_palavra(self):
        s = (ROOT / 'assets/tarefas-editor.html').read_text(encoding='utf8')
        self.assertIn('filter(w=>w.length>=2)', s)
        self.assertIn('p.startsWith(q)', s)

    def test_telas_usam_svg_em_vez_de_simbolos(self):
        cx = (ROOT / 'assets/caixa-postal.html').read_text(encoding='utf8')
        self.assertIn('SVG_TOCAR', cx)
        self.assertIn('testAudioLabel', cx)
        rc = (ROOT / 'assets/receiver-eventos.html').read_text(encoding='utf8')
        self.assertIn('SVG_MIDIA_VIDEO', rc)
        self.assertIn('SVG_MIDIA_IMAGEM', rc)
        av = (ROOT / 'assets/avaliacoes.html').read_text(encoding='utf8')
        self.assertIn('SVG_ESTRELA', av)
        rn = (ROOT / 'assets/renovacao-premium.html').read_text(encoding='utf8')
        self.assertIn('<svg viewBox="0 0 24 24"', rn)

    def test_botoes_adicionar_com_cores_distintas(self):
        s = (ROOT / 'assets/tarefas-editor.html').read_text(encoding='utf8')
        for chave in ('btn-gatilho', 'btn-tarefa', 'btn-regra', '.add-response{border-color'):
            self.assertIn(chave, s)
