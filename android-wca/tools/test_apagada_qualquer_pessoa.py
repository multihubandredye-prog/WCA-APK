"""A mensagem apagada precisa acionar o perfil para qualquer pessoa.

O webhook marca RevokedFromMe/IsFromMe conforme quem apagou. Se o app tratasse
esse campo como "mensagem minha", o gatilho só dispararia quando o próprio
número apagasse — o oposto do pedido (qualquer pessoa).
"""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/wca/independente/tarefas'
CJS = ROOT / 'tools/tarefas-tests'


class ApagadaQualquerPessoaTest(unittest.TestCase):
    def test_interpretador_nao_marca_apagada_como_propria(self):
        fonte = (JAVA / 'InterpretadorEvento.java').read_text(encoding='utf-8')
        trecho = fonte[fonte.index('TipoEvento.APAGADA ? false'):
                        fonte.index('TipoEvento.APAGADA ? false') + 120]
        self.assertIn('TipoEvento.APAGADA ? false', trecho)
        self.assertIn('p.optBoolean("IsFromMe")', trecho)

    def test_teste_java_cobre_revoked_from_me_verdadeiro(self):
        teste = (CJS / 'TesteInterpretadorEvento.java').read_text(encoding='utf-8')
        self.assertIn('RevokedFromMe', teste)
        self.assertIn('IsFromMe', teste[-3000:])
        self.assertIn('!meuApagada.enviadoPorMim', teste)

    def test_gatilho_apagada_aceita_os_dois_lados(self):
        teste = (CJS / 'TesteMotorFluxo.java').read_text(encoding='utf-8')
        inicio = teste.index('fApagada')
        trecho = teste[inicio:inicio + 1600]
        # Dispara tanto para evento de terceiro quanto para evento marcado como meu.
        self.assertGreaterEqual(trecho.count('TipoEvento.APAGADA'), 3)


if __name__ == '__main__':
    unittest.main()
