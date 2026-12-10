# -*- coding: utf-8 -*-
"""Prova executada: data e hora das variaveis sao as do APARELHO, em qualquer regiao.

Pedido de 10/12, 18:2x: "a hora esta diferente, tem que ser de acordo com o formato do
aparelho independente da regiao, por exemplo Brasil ou outro lugar, entao teria que pegar o
horario do aparelho mesmo". Antes da correcao, um carimbo ISO era estripado assim:

    "2025-12-10T12:00:00" -> "20251210120000" (14 digitos) -> lido como milissegundos
    -> {time} saia "00:00:00" e {date} saia "26/09/2611"

e "2025-12-10T15:00:00+05:30" virava texto vazio: a variavel de data desaparecia da frase.

Este arquivo compila o `VariaveisEvento` de verdade e roda a matriz fuso x regiao na JVM
(-Duser.timezone / -Duser.language / -Duser.country), conferindo cada variavel contra
java.time no fuso do aparelho -- o relogio que a pessoa ve na barra de status. A referencia
nao pode ser o proprio codigo: tools/tarefas-tests/TesteVariaveisEvento.java confere {time}
com new SimpleDateFormat("HH:mm:ss"), que e' a mesma linha que produz a variavel, entao ela
jamais acusaria fuso errado.

Precisa de JDK e do org.json. Sem eles a classe executavel se auto-pula, igual
tools/test_deduplicacao_eventos.py; as guardas de texto rodam sempre.
"""
import os
import pathlib
import shutil
import subprocess
import tempfile
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
JAVA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente'
JAR = pathlib.Path(os.environ.get('WCA_JSON_JAR', str(pathlib.Path.home() / '.cache/wca-java/json.jar')))
TESTE = RAIZ / 'android-wca/tools/tarefas-tests/TesteDataDoAparelho.java'
FONTE = JAVA / 'tarefas/VariaveisEvento.java'
FONTES = [JAVA / 'receiver/ParserTasker.java', FONTE,
          JAVA / 'tarefas/MotorFluxo.java',
          JAVA / 'tarefas/TarefaTexto.java',
          JAVA / 'tarefas/FiltroOrigens.java']

TEM_JDK = bool(shutil.which('javac') and shutil.which('java'))

# fuso, lingua, pais -- o telefone em tres continentes e o do proprio usuario.
MATRIZ = [('America/Sao_Paulo', 'pt', 'BR'), ('Europe/Lisbon', 'pt', 'PT'),
          ('Asia/Tokyo', 'ja', 'JP'), ('America/New_York', 'en', 'US')]


def _compila(pasta):
    c = subprocess.run(['javac', '-encoding', 'UTF-8', '-cp', str(JAR), '-d', pasta]
                       + [str(f) for f in FONTES] + [str(TESTE)],
                       capture_output=True, text=True, timeout=600)
    return c


def _roda(pasta, fuso, idioma, pais):
    r = subprocess.run(['java', '-cp', pasta + os.pathsep + str(JAR),
                        '-Duser.timezone=' + fuso, '-Duser.language=' + idioma,
                        '-Duser.country=' + pais, 'TesteDataDoAparelho'],
                       capture_output=True, text=True, timeout=300)
    return r.returncode, r.stdout + r.stderr


@unittest.skipUnless(TEM_JDK and JAR.exists(), 'JDK e org.json necessarios')
class DataDoAparelhoTest(unittest.TestCase):
    def test_a_data_bate_com_o_relogio_do_aparelho_em_toda_regiao(self):
        with tempfile.TemporaryDirectory() as out:
            c = _compila(out)
            self.assertEqual(0, c.returncode, 'nao compilou:\n' + c.stderr[-2000:])
            for fuso, idioma, pais in MATRIZ:
                codigo, saida = _roda(out, fuso, idioma, pais)
                self.assertEqual(0, codigo, '%s/%s-%s\n%s' % (fuso, idioma, pais, saida[-2500:]))
                self.assertIn('TODOS OS CASOS PASSARAM', saida, fuso)
                for nome in ('{time} no fuso do aparelho', '{date} no fuso do aparelho',
                             '{week_day} no idioma do aparelho',
                             '{time} de um ISO em outro fuso vira a hora daqui',
                             '{time} de um ISO sem fuso e a hora local',
                             'data brasileira com hora'):
                    # o rotulo do harness comeca com '{' e 'data': nunca com 'OK', entao
                    # basta procuro a linha que comeca com 'OK' e contem o nome do caso.
                    tem = [l for l in saida.splitlines() if l.startswith('OK') and nome in l]
                    self.assertTrue(tem, '%s ausente/passou-falso em %s' % (nome, fuso))

    def test_a_misma_mensagem_nao_muda_de_hora_so_por_mudar_o_fuso(self):
        """Um fuso diferente tem que dar hora diferente -- prova que e' o relogio do aparelho
        que manda, nao uma string gravada no aviso."""
        with tempfile.TemporaryDirectory() as out:
            self.assertEqual(0, _compila(out).returncode)
            _, sp = _roda(out, 'America/Sao_Paulo', 'pt', 'BR')
            _, tk = _roda(out, 'Asia/Tokyo', 'pt', 'BR')
            hora_sp = [l for l in sp.splitlines() if '{time} no fuso' in l][0]
            hora_tk = [l for l in tk.splitlines() if '{time} no fuso' in l][0]
            self.assertNotEqual(hora_sp.split('->')[1], hora_tk.split('->')[1],
                                'as duas saidas iguais: %s / %s' % (hora_sp, hora_tk))


class CarimboLidoSemInvencaoTest(unittest.TestCase):
    """Roda sem JDK: segura o que causava o relogio errado."""

    def setUp(self):
        self.texto = FONTE.read_text(encoding='utf-8')
        i = self.texto.index('static long daData(')
        # '    /**' nao presta como fim: o comentario DENTRO do corpo ("nao confunde
        # 25-12-2025...") comeca igual e a regiao cortada virava poeira. O fim de verdade
        # e' a linha em branco antes do proximo javadoc.
        j = self.texto.index('\n\n    /**', i)
        self.dadata = self.texto[i:j]

    def test_o_carimbo_nao_e_mais_so_digitos_juntos(self):
        """Foi assim que "2025-12-10T12:00:00" virou 2611: arrancar os tracos e chamar de ms."""
        self.assertNotIn('replaceAll("[^0-9]", "")', self.dadata,
                         'o daData voltou a esmagar a data em digitos')
        self.assertIn('matches("[+-]', self.dadata.replace('\\', ''),
                      'epoch agora tem que ser reconhecido como numero puro, nao como "tem digitos"')

    def test_o_fuso_do_aviso_vira_a_hora_local(self):
        self.assertIn('FUSO_FINAL', self.texto)
        self.assertIn('OffsetDateTime.parse', self.dadata)
        self.assertIn('toInstant().toEpochMilli()', self.dadata)
        # sem fuso escrito = hora do telefone (a mesma regra do carimbo do evento)
        self.assertIn('LocalDateTime.parse', self.dadata)
        self.assertIn('ZoneId.systemDefault()', self.dadata)

    def test_a_data_e_formatada_na_regiao_do_aparelho(self):
        """O idioma/region do telefone e' o que decide 'quarta-feira' vs 'Wednesday'."""
        i = self.texto.index('private static String formatado')
        corpo = self.texto[i:i + 400]
        self.assertIn('Locale.getDefault()', corpo, 'saiu a regiao do aparelho do formatado()')
        self.assertNotIn('Locale.ENGLISH', corpo)
        self.assertNotIn('Locale.UK', corpo)

    def test_a_leitura_de_data_nao_injeta_sql_dejeito(self):
        """Molde vazio/erro nao pode virar '00/00/0000' nem crashar o evento."""
        self.assertIn('return 0L;', self.dadata)
        self.assertIn('catch (RuntimeException tentaOutro)', self.dadata)


if __name__ == '__main__':
    unittest.main(verbosity=2)
