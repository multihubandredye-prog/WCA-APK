# -*- coding: utf-8 -*-
"""Compila e roda TesteGerenciarPerfil.java (regras da tarefa de ligar/desligar perfil).

Mesmo padrão do test_motor_fluxo.py: sem JDK o caso e pulado, nao passa escondido.
"""
import pathlib, shutil, subprocess, tempfile, unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / "android-wca/app/src/main/java/com/wca/independente/tarefas"
FONTES = ["MotorFluxo.java", "TarefaTexto.java", "FiltroOrigens.java"]
TESTE = ROOT / "android-wca/tools/tarefas-tests/TesteGerenciarPerfil.java"


class GerenciarPerfilTest(unittest.TestCase):
    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
    def test_regras_da_acao_de_perfil(self):
        with tempfile.TemporaryDirectory() as out:
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", out]
                           + [str(BASE / f) for f in FONTES] + [str(TESTE)], check=True, capture_output=True)
            r = subprocess.run(["java", "-cp", out, "TesteGerenciarPerfil"], check=True, capture_output=True, text=True)
            self.assertIn("GERENCIAR_PERFIL", r.stdout)


if __name__ == "__main__":
    unittest.main()
