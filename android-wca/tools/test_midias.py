# -*- coding: utf-8 -*-
"""Midias do repositorio (resources/media): baixadas pelo app, nunca embutidas
no APK (18/12: "deixaria o apk muito grande então seria bem melhor realizar o
download da mídia").

A pasta tem um README segurando o diretorio (o Git nao guarda pasta vazia), o
botao "Baixar midia" do menu baixa TUDO de novo, a instalacao traz o que
faltar, e o robo do "tudo OK" e' uma dessas midias -- so' aparece com os dois
nos e os cinco pontos verdes, e nada e' exibido quando o arquivo falta.
"""
import json
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/wca/independente'
ASSETS = ROOT / 'app/src/main/assets'


class PastaDoRepositorio(unittest.TestCase):
    def test_a_pasta_existe_com_arquivo_de_protecao(self):
        # o Git nao guarda pasta vazia: o README segura o diretorio mesmo sem midias
        pasta = ROOT / 'resources/media'
        self.assertTrue((pasta / 'README.md').is_file(), 'resources/media sem o arquivo de protecao')
        self.assertTrue((pasta / 'robot-ok.gif').is_file(), 'o gif do robo tem de estar no repositorio')


class DownloadDasMidias(unittest.TestCase):
    def setUp(self):
        self.midias = (JAVA / 'MidiasWca.kt').read_text(encoding='utf-8')
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.menu = (ASSETS / 'menu-wca.html').read_text(encoding='utf-8')

    def test_baixa_tudo_de_resources_media(self):
        self.assertIn('resources/media', self.midias)
        self.assertIn('fun baixarTudo(context: Context): Int', self.midias)
        self.assertIn('filesDir, "media"', self.midias)
        self.assertIn('README.md', self.midias)
        self.assertIn('download_url', self.midias)
        # arquivo ja' baixado (mesmo tamanho) nao e' rebaixado
        self.assertIn('prontos++', self.midias)

    def test_o_menu_tem_o_botao_e_a_acao(self):
        self.assertIn('data-action="media"', self.menu)
        self.assertIn('Baixar mídia', self.menu)
        self.assertIn('"media" to { baixarMidias() }', self.main)
        self.assertIn('MidiasWca.baixarTudo(applicationContext)', self.main)

    def test_instalar_atualizar_e_reinstalar_trazem_as_midias(self):
        self.assertGreaterEqual(self.main.count('MidiasWca.baixarTudo(applicationContext)'), 4,
                                'instalar, atualizar e reinstalar tem de trazer as midias')


class RoboDoTudoOk(unittest.TestCase):
    def setUp(self):
        self.html = (ASSETS / 'status-conexao.html').read_text(encoding='utf-8')
        self.card = (JAVA / 'CartaoEstadoInstalacao.kt').read_text(encoding='utf-8')

    def test_o_robo_aparece_so_com_tudo_ok(self):
        self.assertIn('id="rb"', self.html)
        self.assertIn('id="ro"', self.html)
        self.assertIn("ro.classList.toggle('on',!!(ok&&rob))", self.html)
        # os DOIS nos e os CINCO pontos tem de estar em 'on'
        self.assertIn("$('na').dataset.s==='on'&&$('nw').dataset.s==='on'", self.html)
        self.assertIn("for(var i=0;i<5;i++)if(MO[i]!=='on')ok=false", self.html)
        # nasce escondido
        self.assertIn('.rob{display:none', self.html)

    def test_o_gif_vem_do_arquivo_baixado(self):
        self.assertIn('MidiasWca.arquivo(context, "robot-ok.gif")', self.card)
        self.assertIn('data:image/gif;base64,', self.card)
        self.assertIn('fun recarregarMidias()', self.card)
        self.assertIn('injetarRobo()', self.card)

    def test_as_chaves_estao_nos_cinco_catalogos(self):
        for lang in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads((ASSETS / ('idiomas/%s.json' % lang)).read_text(encoding='utf-8'))
            for chave in ('Baixar mídia', 'Baixar as mídias do repositório',
                          'Mídia baixada', 'Não foi possível baixar a mídia.'):
                self.assertIn(chave, d, '%s sem %r' % (lang, chave))


if __name__ == '__main__':
    unittest.main()
