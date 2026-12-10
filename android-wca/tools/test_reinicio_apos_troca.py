"""Reinício da API depois de trocar os binários.

O que acontecia no aparelho: depois de atualizar a API, ela ficava offline e
só voltava saindo e entrando no aplicativo. O processo antigo era encerrado,
mas a porta 3000 continuava presa por alguns instantes; o `iniciar` via
"porta em uso", desistia com "Nenhum processo foi alterado" e nada era
iniciado. Além disso, o binário em execução segura o arquivo aberto
("text file busy"), então a cópia do núcleo falhava se a API não parasse
ANTES da troca.

As checagens são sobre o código porque o comportamento real depende do
Android (porta, /proc); o teste no aparelho segue sendo o do usuário.
"""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
FONTE = ROOT / 'app/src/main/java/com/wca/independente'


class ApiLocalTest(unittest.TestCase):
    def setUp(self):
        self.api = (FONTE / 'ApiLocal.kt').read_text(encoding='utf-8')

    def test_parada_espera_a_porta_livrar(self):
        trecho = self.api[self.api.index('fun encerrarEsperando'):]
        trecho = trecho[:trecho.index('fun pararParaTroca')]
        # Mata o processo e só retorna quando a porta deixar de responder.
        self.assertIn('p.destroy()', trecho)
        self.assertIn('isOccupied()', trecho)
        self.assertIn('Thread.sleep', trecho)
        # Espera medida na porta: waitFor() sozinho não garante a liberação.
        self.assertIn('return null', trecho)

    def test_iniciar_nao_desiste_na_primeira_porta_ocupada(self):
        trecho = self.api[self.api.index('fun iniciar(context: Context'):]
        self.assertIn('encerrarEsperando()', trecho)
        self.assertIn('killProcess', trecho)
        # O aviso de porta em uso continua existindo, mas depois da tentativa.
        # A porta e' configuravel desde a 1.1.16: a frase nao cita mais o 3000
        # (o numero vai entre parenteses, fora da frase traduzivel).
        self.assertLess(trecho.index('encerrarEsperando()'), trecho.index('a porta da API já está em uso'))

    def test_so_mata_processo_do_proprio_binario(self):
        trecho = self.api[self.api.index('fun donoDaPorta'):]
        trecho = trecho[:trecho.index('fun status(')]
        self.assertIn('/proc/net/tcp', trecho)
        self.assertIn('whatsapp-wca', trecho)

    def test_parar_para_troca_usa_a_mesma_espera(self):
        self.assertIn('fun pararParaTroca(): Boolean = encerrarEsperando() == null', self.api)


class PreparacaoTest(unittest.TestCase):
    def setUp(self):
        self.prep = (FONTE / 'Preparacao.kt').read_text(encoding='utf-8')

    def test_para_a_api_antes_de_copiar_o_nucleo(self):
        trecho = self.prep[self.prep.index('fun prepararLinha'):]
        trecho = trecho[:trecho.index('val parent = File(raiz(context)')]
        self.assertIn('encerrarEsperando', trecho)
        self.assertIn('registrarApiParada', trecho)
        # Tem de vir antes da cópia/renomeação da pasta preparada.
        self.assertLess(trecho.index('encerrarEsperando'), self.prep.index('val tmp = File(parent', self.prep.index('fun prepararLinha')) - self.prep.index('fun prepararLinha'))


class MainActivityTest(unittest.TestCase):
    def setUp(self):
        self.main = (FONTE / 'MainActivity.kt').read_text(encoding='utf-8')

    def test_reinicio_tem_segunda_tentativa(self):
        trecho = self.main[self.main.index('private fun reiniciarApiComEspera'):]
        trecho = trecho[:trecho.index('private fun atualizarApiPelaJanela')]
        self.assertIn('ApiLocal.reiniciar', trecho)
        self.assertEqual(trecho.count('ApiLocal.reiniciar'), 2)
        self.assertIn('encerrarEsperando', trecho)

    def test_atualizacao_e_reinstalacao_usam_o_reinicio_com_espera(self):
        trecho = self.main[self.main.index('private fun atualizarApiPelaJanela'):]
        trecho = trecho[:trecho.index('private fun confirmarDesabilitar')]
        # Quatro chamadas: cada fluxo reinicia uma vez e, se a versão que respondeu
        # for a ANTIGA (o processo velho sobreviveu), reinicia de novo com a porta
        # já liberada. Nenhuma delas pode virar ApiLocal.reiniciar direto: sem
        # esperar a porta, o start desiste e a API fica offline.
        self.assertEqual(trecho.count('reiniciarApiComEspera()'), 4)
        for nome in ('private fun atualizarApiPelaJanela', 'private fun confirmarReinstalacaoApi'):
            corpo = trecho[trecho.index(nome):]
            corpo = corpo[:corpo.index('\n    private fun ')] if '\n    private fun ' in corpo else corpo
            self.assertIn('reiniciarApiComEspera()', corpo, '%s parou de reiniciar' % nome)
            self.assertIn('confirmarVersaoEmExecucao()', corpo, '%s anuncia sem provar a versão' % nome)
        self.assertNotIn('val result = ApiLocal.reiniciar(applicationContext) { update', trecho)


if __name__ == '__main__':
    unittest.main()
