# -*- coding: utf-8 -*-
"""A prova de que as guardas da data/hora mordem (mutacao).

Regra da casa desde o comeco: guarda que nao morre com o defeito de volta nao e guarda.
As seis mutacoes abaixo sao as seis maneiras plausiveis de estragar "a data tem que ser a
do aparelho" sem parecer que estragou:

  1. esmagar a data em digitos (o defeito real de 10/12, 18:2x: "2025-12-10T12:00:00" virou
     o ano 2611 porque os digitos juntos, sem traco nem dois-pontos, foram lidos como ms);
  2. ignorar o fuso escrito no aviso (+05:30): nenhuma data casa e a variavel some da frase;
  3. esquecer o Z de UTC -- o ramo nao roda e o carimbo cai no reserva (ou em 0);
  4. tratar o Z como hora local (15:00Z vira 15:00 daqui, quando no relogio sao 12:00);
  5. perder os apelidos do dia da semana (a janela promete {dia_semana}, o motor nao sabe);
  6. fixar o idioma em EN (o dia da semana deixa de ser o do aparelho).

Duas dessas seis so' foram pegas depois que eu acrescentei casos ao harness: o "Z" passou
sem ser testado porque, com o carimbo ilegivel, o caso caia no reserva `timestamp_payload`
e continuava verde. Guarda que so' morre com mutacao de mentira nao guarda nada.

    python3 tools/mutacao_data_aparelho.py        # precisa de JDK + org.json

Saida: PEGO/NAO PEGO por mutacao + o motivo; sai 1 se alguma escapar ou se a suite
restaurada nao passar. Roda na maquina (o runner do CI nao tem JDK); no CI o que roda e'
tools/test_data_aparelho.py.
"""
import os
import pathlib
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
FONTE = RAIZ / 'app/src/main/java/com/wca/independente/tarefas/VariaveisEvento.java'
JAR = pathlib.Path(os.environ.get('WCA_JSON_JAR', str(pathlib.Path.home() / '.cache/wca-java/json.jar')))
FONTES = ['app/src/main/java/com/wca/independente/receiver/ParserTasker.java',
          'app/src/main/java/com/wca/independente/tarefas/VariaveisEvento.java',
          'app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java',
          'app/src/main/java/com/wca/independente/tarefas/TarefaTexto.java',
          'app/src/main/java/com/wca/independente/tarefas/FiltroOrigens.java',
          'tools/tarefas-tests/TesteDataDoAparelho.java']

MUTACOES = [
    # 1. O defeito de verdade, de volta: "2025-12-10T12:00:00" esmagado em 20251210120000
    #    e lido como milissegundos -> {date} sairia 26/09/2611.
    ("volta a esmagar a data em digitos", lambda t: t.replace(
        'if (v.matches("[+-]?\\\\d+")) {',
        'String digitos = v.replaceAll("[^0-9]", "");\n        if (digitos.length() >= 10 '
        '&& digitos.length() <= 17) {')),
    # 2. '+05:30' continua na string: nenhum molde casa e a variavel desaparece da frase.
    ("ignora o fuso escrito no aviso", lambda t: t.replace(
        'if (m.find()) { fuso = m.group(); v = v.substring(0, m.start()); }',
        'm.find();')),
    # 3. O ramo do Z nao existe: "2025-12-10T15:00:00Z" sobra com Z e nao casa com nada.
    ("esquece o Z de UTC no fim", lambda t: t.replace(
        'else if (v.endsWith("Z") || v.endsWith("z")) { fuso = "+00:00"; '
        'v = v.substring(0, v.length() - 1); }',
        '{}')),
    # 4. O Z sai da string mas nao vira UTC: a hora de Greenwich vale como se fosse daqui.
    ("trata Z como hora local", lambda t: t.replace(
        'else if (v.endsWith("Z") || v.endsWith("z")) { fuso = "+00:00";',
        'else if (v.endsWith("Z") || v.endsWith("z")) { fuso = "";')),
    # 5. A janela continua mostrando (dia_semana) (semana), o motor para de aceitar.
    ("perde os apelidos do dia da semana", lambda t: t.replace(
        '|| nome.equals("week_day") || nome.equals("dia_semana") '
        '|| nome.equals("dia_da_semana") || nome.equals("semana")', '')),
    # 6. 'Wednesday' no lugar de 'quarta-feira', em qualquer telefone.
    ("fixa o idioma em EN", lambda t: t.replace('Locale.getDefault()', 'Locale.ENGLISH')),
]


PRISTINA = FONTE.read_text(encoding='utf-8')


def roda_suite():
    """As duas suites que protegeem a data: a executada (JVM) e a dos apelidos (texto)."""
    r = subprocess.run([sys.executable, '-m', 'unittest', 'tools.test_data_aparelho',
                        'tools.test_apelidos_variaveis'],
                       cwd=str(RAIZ), capture_output=True, text=True, timeout=900)
    return r.returncode == 0, (r.stdout or '') + (r.stderr or '')


def roda_java_harness():
    """O harness JVM direto, para o motivo da morte aparecer (a suite so' diz 'FALHA')."""
    import tempfile
    if not (shutil.which('javac') and shutil.which('java') and JAR.exists()):
        return ''
    with tempfile.TemporaryDirectory() as out:
        c = subprocess.run(['javac', '-nowarn', '-encoding', 'UTF-8', '-cp', str(JAR), '-d', out]
                           + FONTES, cwd=str(RAIZ), capture_output=True, text=True, timeout=600)
        if c.returncode:
            return 'nao compilou: ' + c.stderr[-400:]
        r = subprocess.run(['java', '-cp', out + os.pathsep + str(JAR),
                            '-Duser.timezone=America/Sao_Paulo', '-Duser.language=pt',
                            '-Duser.country=BR', 'TesteDataDoAparelho'],
                           cwd=str(RAIZ), capture_output=True, text=True, timeout=300)
        saida = r.stdout + r.stderr
        ruins = [l for l in saida.splitlines() if l.startswith('FALHA')]
        return ' | '.join(x[:90] for x in ruins[:2])


def restaurar():
    FONTE.write_text(PRISTINA, encoding='utf-8')


def principal():
    if not (shutil.which('javac') and shutil.which('java') and JAR.exists()):
        print('pulado: JDK e org.json necessarios (javac/java no PATH e ~/.cache/wca-java/json.jar)')
        return 0
    ok, cauda = roda_suite()
    print('controle (arquivo intacto): %s' % ('PASSOU' if ok else 'FALHOU'))
    if not ok:
        print(cauda[-1500:])
        print('harness inutil: a suite nao passa sem nenhuma mutacao')
        return 1

    pegas = 0
    for nome, mutar in MUTACOES:
        restaurar()
        novo = mutar(PRISTINA)
        assert novo != PRISTINA, 'a mutacao "%s" nao mudou nada no arquivo' % nome
        FONTE.write_text(novo, encoding='utf-8')
        passou, cauda = roda_suite()
        print('  %-8s %s' % ('PEGO' if not passou else 'NAO PEGO', nome))
        if passou:
            print('     a suite continuou verde')
        else:
            motivo = roda_java_harness()
            print('     %s' % (motivo or cauda.strip().splitlines()[-1][:120]))
        pegas += 0 if passou else 1

    restaurar()
    final, cauda = roda_suite()
    total = len(MUTACOES)
    print('resultado: %d/%d mutacoes pegas | suite restaurada: %s'
          % (pegas, total, 'OK' if final else 'QUEBRADA'))
    if not final:
        print(cauda[-1500:])
    return 0 if pegas == total and final else 1


if __name__ == '__main__':
    sys.exit(principal())
