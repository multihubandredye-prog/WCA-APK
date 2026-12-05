import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class RemocaoConectandoTest(unittest.TestCase):
    """Uma sessao presa em CONECTANDO precisa poder ser removida."""

    def setUp(self):
        self.src = (BASE / 'java/com/wca/independente/Conexoes.kt').read_text()
        self.bloco = self.src[self.src.index('snapshot.forEach { d ->'):]
        self.bloco = self.bloco[:self.bloco.index('ui { status.text = ')]

    def test_connecting_esta_entre_os_estados_removiveis(self):
        self.assertIn('"connecting"', self.bloco)
        # a recusa antiga nao pode voltar
        self.assertNotIn('state in listOf("disconnected", "logged_in")', self.bloco)

    def test_sempre_tenta_o_delete(self):
        self.assertIn('"DELETE", "/devices/${Uri.encode(id)}"', self.bloco)
        # o DELETE nao pode depender do estado: antes era so para "disconnected"
        self.assertNotIn('if (state == "disconnected") "/devices/', self.bloco)

    def test_logout_nao_impede_a_remocao(self):
        # logout dentro de runCatching: falha dele nao interrompe o DELETE
        i = self.bloco.index('/app/logout')
        trecho = self.bloco[max(0, i-220):i]
        self.assertIn('runCatching', trecho)

    def test_confirma_que_saiu_da_lista(self):
        self.assertIn('A API ainda mostra este dispositivo', self.bloco)


if __name__ == '__main__':
    unittest.main()
