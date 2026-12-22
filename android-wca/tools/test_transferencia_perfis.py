# -*- coding: utf-8 -*-
"""Exportar/importar perfis (17/12): levar tudo a outro aparelho SEM tocar no que existe.

- TransferenciaFluxos.kt: export em Download/perfis-wca (pasta fixa, SEM zip:
  um .json por exportacao + midias/<token>, mesmo nome substitui), mesclagem que
  pula id igual, renomeia nome repetido e copia as midias ANTES da validacao;
- TelaTarefas.kt: pontes exportProfiles/importProfiles + compartilhamento;
- MainActivity.kt: seletores (criar arquivo / abrir arquivo);
- tarefas-editor.html: botoes na lista (a aba ENVIOS nao mostra).
"""
import unittest
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
JAVA = RAIZ / 'app/src/main/java/com/wca/independente'
ASSETS = RAIZ / 'app/src/main/assets'


class PacoteTest(unittest.TestCase):
    def setUp(self):
        self.fonte = (JAVA / 'tarefas/TransferenciaFluxos.kt').read_text(encoding='utf-8')

    def test_pasta_fixa_sem_zip(self):
        # 1.1.149: export NAO sai mais zipado -- vai direto para Download/perfis-wca
        # (pasta fixa, sem data) com um .json por exportacao + midias/<token>.
        self.assertIn('PASTA_DOWNLOADS = "perfis-wca"', self.fonte)
        self.assertIn('Environment.DIRECTORY_DOWNLOADS', self.fonte)
        self.assertIn('midias/', self.fonte)
        self.assertNotIn('ZipOutputStream', self.fonte)

    def test_mesmo_nome_substitui_o_arquivo(self):
        # Reexportar o perfil editado (mesmo nome + id) substitui; nao cria outro.
        self.assertIn('openDestination(', self.fonte)
        self.assertIn('DISPLAY_NAME', self.fonte)
        self.assertIn('fun defaultName(tudo: Boolean, nameText: String = "", id: String = "")', self.fonte)

    def test_mesclagem_nunca_toca_no_existente(self):
        # Reimportar o mesmo arquivo nao duplica nada (id igual e' pulado).
        self.assertIn('if (id.isBlank() || id in ids)', self.fonte)
        # Nome repetido vira "Nome (importado)".
        self.assertIn('(importado)', self.fonte)
        # Midias novas sao copiadas; a existente nunca e' substituida.
        self.assertIn('if (!target.exists())', self.fonte)

    def test_midia_antes_da_validacao(self):
        # O save() recusa documento com midia ausente: copiar antes e' obrigatorio.
        self.assertLess(self.fonte.index('target.writeBytes(bytes)'),
                        self.fonte.index('ArmazenamentoFluxos.save('))

    def test_aceita_json_puro(self):
        self.assertIn("ehZip", self.fonte)


class PonteTest(unittest.TestCase):
    def setUp(self):
        self.tela = (JAVA / 'tarefas/TelaTarefas.kt').read_text(encoding='utf-8')
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')

    def test_pontes_exportar_importar(self):
        self.assertIn('fun exportProfiles()', self.tela)
        self.assertIn('fun importProfiles()', self.tela)
        self.assertIn('TransferenciaFluxos.exportarParaDownloads(', self.tela)
        self.assertIn('TransferenciaFluxos.importarDe(', self.tela)
        self.assertIn('fun exportProfile(id: String)', self.tela)
        self.assertIn('exportarUm(', self.tela)
        self.assertIn('Você quer renomear o arquivo ou continuar com a exportação?', self.tela)

    def test_compartilhamento(self):
        # O arquivo sai ja' com a folha do WhatsApp/Telegram aberta.
        self.assertIn('Intent.createChooser', self.tela)
        self.assertIn('FLAG_GRANT_READ_URI_PERMISSION', self.tela)

    def test_seletores(self):
        self.assertIn('ACTION_CREATE_DOCUMENT', self.main)
        self.assertIn('EXPORTAR_PERFIS_REQUEST', self.main)
        self.assertIn('IMPORTAR_PERFIS_REQUEST', self.main)


class TelaPerfisTest(unittest.TestCase):
    def setUp(self):
        self.html = (ASSETS / 'tarefas-editor.html').read_text(encoding='utf-8')

    def test_botoes_na_lista(self):
        self.assertIn("'EXPORTAR PERFIS'", self.html)
        self.assertIn("'IMPORTAR PERFIS'", self.html)
        self.assertIn('function transferenciaResultado', self.html)
        # 1.1.149: exportar UM perfil pelo icone da propria linha.
        self.assertIn('FluxosBridge.exportProfile(f.id)', self.html)
        self.assertIn("tr('Exportar perfil')", self.html)

    def test_aba_envios_nao_mostra_os_botoes(self):
        self.assertIn('if(!window.standaloneTab)', self.html)
        self.assertIn("'EXPORTAR PERFIS'", (ASSETS / 'tarefas-avulsas.html').read_text(encoding='utf-8'))


class CatalogosTest(unittest.TestCase):
    FRASES = [
        'EXPORTAR PERFIS', 'IMPORTAR PERFIS', 'Exportação cancelada.',
        'Perfil exportado para Downloads.', 'Não foi possível exportar os perfis.',
        'Nenhum perfil encontrado no arquivo.', 'Arquivo de perfis inválido.',
        'Perfis importados com sucesso.', 'Compartilhar perfis',
        'RENOMEAR', 'Exportar perfis',
        'Você quer renomear o arquivo ou continuar com a exportação?',
        'Exportar perfil',
    ]

    def test_chaves_nos_cinco_idiomas(self):
        import json
        for lang in ('pt', 'en', 'it', 'fr', 'ru'):
            cat = (ASSETS / f'idiomas/{lang}.json').read_text(encoding='utf-8')
            for frase in self.FRASES:
                self.assertIn('"%s"' % frase.replace('\\', '\\\\'), cat,
                              '%s sem chave em %s' % (frase, lang))


if __name__ == '__main__':
    unittest.main()
