# -*- coding: utf-8 -*-
"""
16/12 — Envio avulso: "Valor inválido: chamadaDuracao" interrompia QUALQUER ação
que não fosse de chamada (o campo só é mandado pelo editor em ações CHAMADA, e o
exigia em toda ação). Texto simples da aba ENVIOS nunca enviava.
"""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class ChamadaDuracaoOpcionalTest(unittest.TestCase):
    def setUp(self):
        self.executor = (BASE / 'java/com/wca/independente/tarefas/ExecutorAvulso.kt').read_text(encoding='utf-8')
        self.avulsas = (BASE / 'assets/tarefas-avulsas.html').read_text(encoding='utf-8')

    def test_ausente_vale_zero_em_vez_de_derrubar_o_envio(self):
        # A leitura tolerante é o contrato: o editor só manda o campo em CHAMADA.
        self.assertIn('(json.opt("chamadaDuracao") as? Number)?.toInt() ?: 0', self.executor)
        f = self.executor.split('val chamadaDuracao =')[1].split('return ExecucaoTarefas.Acao')[0]
        self.assertIn('require(chamadaDuracao in 0..100000)', f, 'valor mandado continua validado')

    def test_o_editor_continua_mandando_o_campo_so_nas_chamadas(self):
        self.assertIn("...(a.tipo==='CHAMADA'?{chamadaDuracao:", self.avulsas)

    def test_os_outros_inteiros_continuam_obrigatorios(self):
        self.assertIn('inteiro("duracao")', self.executor)
        self.assertIn('inteiro("digitando")', self.executor)
        self.assertIn('inteiro("encerramentoMinutos")', self.executor)


if __name__ == '__main__':
    unittest.main()
