# -*- coding: utf-8 -*-
"""Guardas da leitura em memoria dos perfis e dos envios salvos (11/12, 10:54).

O relato: "tá demorando muito para carregar as informações" e, ao sair e voltar de uma
tela, "tenta recarregar todas as informações, meio que não tivesse mantendo em segundo
plano". Medido na JVM (tools/receiver-tests/CronoPerfis.java, 60 perfis = 410 KB): uma
leitura dos perfis custava 31 ms -- e o relógio de 5 s da tela inicial fazia isso doze
vezes por minuto (372 ms), cada troca de tela mais uma, e cada mensagem recebida
também (agenda, localização). Os bytes do mesmo arquivo parado dão a mesma resposta,
então a leitura fica na memória até o arquivo mudar -- e qualquer escrita nossa derruba
a memória na hora.

Este arquivo é a arapuca: se alguém jogar a invalidação fora, o app volta a mostrar
perfil velho depois de salvar, e isso é pior do que a lentidão.
"""
from __future__ import annotations

import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
FLUXOS = (RAIZ / 'app/src/main/java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt').read_text(encoding='utf-8')
ENVIOS = (RAIZ / 'app/src/main/java/com/wca/independente/tarefas/ArmazenamentoEnvios.kt').read_text(encoding='utf-8')


def corpo(texto: str, assina: str) -> str:
    """O corpo da funcao que comeca em `assina` (ate' a proxima linha no mesmo nivel)."""
    ini = texto.index(assina)
    resto = texto[ini:]
    fim = resto.index('\n    }\n') + len('\n    }\n')
    return resto[:fim]


class LeituraPerfisTest(unittest.TestCase):
    def test_a_leitura_repetida_nao_revalida_os_mesmos_bytes(self):
        listar = corpo(FLUXOS, 'fun listar(c: Context): String')
        self.assertIn('if (marca == lidoMarca && lidoTexto.isNotEmpty()) return@synchronized lidoTexto', listar,
                      'sem a memoria, cada tique de 5 s revalida os perfis inteiros (31 ms medidos)')
        # a assinatura e' tamanho + data: os dois, porque um arquivo reescrito com o mesmo
        # tamanho no mesmo segundo e' raro, mas um update que troca o conteudo nao pode
        # ficar escondido
        self.assertIn("f.length().toString() + '@' + f.lastModified().toString()", listar,
                      'assinar so pelo tamanho esconde uma edicao do arquivo')

    def test_a_leitura_fria_continua_validando(self):
        listar = corpo(FLUXOS, 'fun listar(c: Context): String')
        self.assertIn('validar(c, it); lidoTexto = it; lidoMarca = marca', listar,
                      'o cache nao pode virar uma porta: o que entra na memoria passou pela conferencia')

    def test_salvar_derruba_a_memoria(self):
        salvar = corpo(FLUXOS, 'fun salvar(c: Context, json: String)')
        self.assertIn('LeitorFluxos.invalidar(); lidoMarca = ""; lidoTexto = ""', salvar,
                      'salvar e ler em seguida tem de mostrar o perfil novo')
        self.assertLess(salvar.index('a.finishWrite(out)'), salvar.index('lidoMarca = ""'),
                        'limpar a memoria antes da escrita concluir deixaria o perfil velho no ar')

    def test_arquivo_apagado_nao_fica_na_memoria(self):
        listar = corpo(FLUXOS, 'fun listar(c: Context): String')
        self.assertIn('if (!f.exists()) { lidoMarca = ""; lidoTexto = "";', listar,
                      'restaurar um backup por fora mostraria a lista antiga')

    def test_a_lista_de_envios_tem_a_mesma_memoria(self):
        listar = corpo(ENVIOS, 'fun listar(c: Context): String')
        self.assertIn('if (marca.isNotEmpty() && marca == lidoMarca) return@synchronized lidoTexto', listar)
        gravar = corpo(ENVIOS, 'private fun gravar(c: Context, lista: JSONArray)')
        self.assertIn('lidoMarca = ""; lidoTexto = ""', gravar,
                      'LIMPAR TUDO e recarregar um envio precisam aparecer na hora')
        self.assertLess(gravar.index('a.finishWrite(out)'), gravar.index('lidoMarca = ""'))

    def test_o_resumo_da_tela_inicial_usa_o_mesmo_caminho(self):
        main = (RAIZ / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        trecho = main[main.index('private fun atualizarResumoApp('):]
        trecho = trecho[:trecho.index('/**\n     * Fundo das abas')]
        # o relogio de 5 s continua lendo (para ver o que mudou), mas agora barato: a
        # leitura em si veio do ArmazenamentoFluxos, que e' onde mora a memoria
        self.assertIn('ArmazenamentoFluxos.listar(applicationContext)', trecho)
        self.assertIn('ArmazenamentoEnvios.listar(applicationContext)', trecho)
        self.assertIn('HistoricoReceiver.recebidasHoje(applicationContext)', trecho)


if __name__ == '__main__':
    unittest.main()
