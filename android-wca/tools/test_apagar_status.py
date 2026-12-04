"""Apagar status: as tarefas 021 e 022 do projeto da 003, embutidas no APK.

O ramo da 003 chama POST /message/revoke_status_full com {"phone":"status@broadcast"}
nas duas tarefas. Este teste garante que os dois tipos viraram ações próprias, que
o destino é sempre o status e que o "por ID" usa de fato o identificador (o XML
coletava %status_id e acabava apagando todos, porque apontava para o mesmo endpoint).
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/wca/independente/tarefas'
TOOLS = ROOT / 'tools'


class ApagarStatusTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.motor = (JAVA / 'MotorFluxo.java').read_text(encoding='utf-8')
        cls.despachante = (JAVA / 'DespachanteFluxos.kt').read_text(encoding='utf-8')
        cls.armazenamento = (JAVA / 'ArmazenamentoFluxos.kt').read_text(encoding='utf-8')
        cls.leitor = (JAVA / 'LeitorFluxos.kt').read_text(encoding='utf-8')
        cls.gerenciador = (JAVA / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        cls.editor = (ROOT / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')

    def test_dois_tipos_no_enum(self):
        enum = re.search(r'enum TipoAcao \{([^}]*)\}', self.motor, re.S).group(1)
        self.assertIn('APAGAR_STATUS', enum)
        self.assertIn('APAGAR_STATUS_ID', enum)

    def test_rota_do_status_completo(self):
        trecho = self.despachante[self.despachante.index('TipoAcao.APAGAR_STATUS ->'):
                                  self.despachante.index('TipoAcao.APAGAR_STATUS_ID ->')]
        self.assertIn('"/message/revoke_status_full"', trecho)
        self.assertIn('status@broadcast', trecho)

    def test_rota_por_id_usa_o_identificador(self):
        trecho = self.despachante[self.despachante.index('TipoAcao.APAGAR_STATUS_ID ->'):]
        trecho = trecho[:trecho.index('MotorFluxo.TipoAcao.IMAGEM')]
        # Mesmo endpoint pontual usado pelo "apagar mensagem".
        self.assertIn('"/message/" + java.net.URLEncoder.encode(idStatus', trecho)
        self.assertIn('+ "/revoke"', trecho)
        self.assertIn('idStatusInformado()', trecho)

    def test_status_nunca_age_na_conversa_do_evento(self):
        self.assertIn('if(ehStatus) listOf("status@broadcast")', self.gerenciador)
        self.assertIn('TipoAcao.APAGAR_STATUS || acao.tipo==MotorFluxo.TipoAcao.APAGAR_STATUS_ID', self.gerenciador)

    def test_apagar_status_nao_grava_ultimo_envio(self):
        trecho = self.despachante[self.despachante.index('// Revogar não devolve message_id'):]
        self.assertIn('TipoAcao.APAGAR_STATUS_ID', trecho[:600])

    def test_armazenamento_e_leitor_conhecem_os_campos(self):
        for fonte in (self.armazenamento, self.leitor):
            self.assertIn('APAGAR_STATUS', fonte)
            self.assertIn('APAGAR_STATUS_ID', fonte)
        # O campo é statusId={mensagem:''}, como no editor.
        self.assertIn('optJSONObject("statusId")', self.armazenamento)
        self.assertIn('optJSONObject("statusId")', self.leitor)
        self.assertIn('TipoAcao.APAGAR_STATUS_ID', self.leitor)  # textoSomente

    def test_editor_oferece_os_dois_tiles(self):
        self.assertIn("opcao('Apagar todos os status','megafone','APAGAR_STATUS'", self.editor)
        self.assertIn("opcao('Apagar status por ID','megafone','APAGAR_STATUS_ID'", self.editor)
        # O editor remove tarefaTexto: o Android rejeita envio de texto nesses tipos.
        self.assertIn("if(tipo==='APAGAR_STATUS'||tipo==='APAGAR_STATUS_ID'){delete tarefa.tarefaTexto", self.editor)

    def test_editor_valida_o_identificador(self):
        self.assertIn("if(a.tipo==='APAGAR_STATUS_ID'){const s2=a.statusId||{};", self.editor)
        self.assertIn("Informe o identificador do status.", self.editor)
        # Campos vazios de conteúdo e de envio não são exigidos nesses tipos.
        self.assertIn("a.tipo!=='APAGAR_STATUS'&&a.tipo!=='APAGAR_STATUS_ID'", self.editor)

    def test_teste_java_cobre_os_dois_tipos(self):
        teste = (TOOLS / 'tarefas-tests/TesteMotorFluxo.java').read_text(encoding='utf-8')
        self.assertIn('TipoAcao.APAGAR_STATUS_ID', teste)
        self.assertIn('TipoAcao.APAGAR_STATUS,', teste)
        trecho = teste[teste.index('Acao statusTodos'):]
        self.assertGreaterEqual(trecho.count('rejeitado=false'), 5)


if __name__ == '__main__':
    unittest.main()
