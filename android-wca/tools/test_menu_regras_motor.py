# -*- coding: utf-8 -*-
"""O motor tem de chegar ao grupo de resposta, nao so' a tela (pedido 10/12, 20:30).

As regras do card ja' eram gravadas no JSON (`regra` em cada opcao) e o nome do card tambem
(`nome` na etapa), mas o caminho que le o perfil jogava os dois fora: `LeitorFluxos` montava
`Opcao(resposta, destino, descricao)`, entao dois grupos de respostas viravam uma lista so'
no WhatsApp -- e era ai' que "os blocos nao estavam funcionando". Estes testes prendem as
quatro pontas do caminho: leitura, validacao do salvamento, decisao e envio.

O que cada menu diz, de fato, e' medido no JVM por tools/tarefas-tests/TesteMotorFluxo.java
(compilado e executado por tools/test_motor_fluxo.py); aqui fica a parte Kotlin, que so' o
build da release compila.
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
TAREFAS = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas'
MOTOR = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
LEITOR = (TAREFAS / 'LeitorFluxos.kt').read_text(encoding='utf-8')
ARMAZENA = (TAREFAS / 'ArmazenamentoFluxos.kt').read_text(encoding='utf-8')
GERENCIA = (TAREFAS / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')


class MotorTemGrupo(unittest.TestCase):
    def test_opcao_carrega_a_regra(self):
        self.assertIn('public final String regra;', MOTOR)
        self.assertIn('public Opcao(String resposta, String target, String descricao, String regra)', MOTOR)

    def test_etapa_carrega_o_nome_do_card(self):
        self.assertIn('public Etapa(String id, List<Acao> actions, List<Opcao> options, boolean showMenu, int posicaoMenu, String nameText)', MOTOR)
        self.assertIn('this.nameText = Objects.requireNonNull(nameText).trim();', MOTOR)

    def test_unicidade_e_por_menu_nao_por_card(self):
        self.assertIn('vistos.add(o.regra + "\\u0000" + normalizar(o.resposta))', MOTOR)
        self.assertIn('Opções duplicadas em um mesmo menu', MOTOR)

    def test_grupos_e_textos_estao_no_motor(self):
        for trecho in ('public List<List<Opcao>> groups()', 'public List<String> textosMenu()',
                       'public static List<String> textosMenu(String nameText, List<List<Opcao>> groups)'):
            self.assertIn(trecho, MOTOR, trecho)

    def test_decisao_leva_nome_e_grupos(self):
        self.assertIn('nameText=e.nameText; groups=e.groups();', MOTOR)
        self.assertIn('public List<String> textosMenu() { return Etapa.textosMenu(nameText, groups); }', MOTOR)


class CaminhoKotlin(unittest.TestCase):
    def test_leitor_nao_descarta_a_regra(self):
        self.assertIn('MotorFluxo.Opcao(o.getString("resposta"),o.getString("target"),o.optString("descricao",""),o.optString("regra",""))', LEITOR)

    def test_leitor_passa_o_nome_do_card(self):
        self.assertIn('MotorFluxo.Etapa(e.getString("id"),actions,options,e.optBoolean("showMenu",false),posicaoExpandida,e.optString("nameText",""))', LEITOR)

    def test_validacao_do_savamento_conhece_os_grupos(self):
        # sem `regra` aqui, "1" em dois menus seria barrado na hora de salvar
        trecho = ARMAZENA[ARMAZENA.index('options.add(MotorFluxo.Opcao(text(o,"resposta",200)'):]
        trecho = trecho[:trecho.index('\n')]
        self.assertIn('o.optString("regra","")', trecho, trecho)
        self.assertIn('etapas.add(MotorFluxo.Etapa(text(e,"id",80),actions,options,e.optBoolean("showMenu",false),actions.size,if (e.has("nameText")) text(e,"nameText",40,false) else ""))', ARMAZENA)

    def test_envio_manda_um_menu_por_grupo(self):
        bloco = GERENCIA[GERENCIA.index('fun enviarMenu()'):]
        bloco = bloco[:bloco.index('// Diagnostico do fim do caminho')]
        self.assertIn('for (menu in next.textosMenu())', bloco)
        # a lista nao pode mais ser montada dentro do envio: quem decide o texto e' o motor,
        # que e' o que a guarda JVM mede
        self.assertNotIn('next.opcoes.joinToString', bloco)
        # cada menu e' um envio com espera e registro proprios
        self.assertEqual(bloco.count('transporte.enviar(c,config,e.conversa,MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO,menu,emptyList())'), 1)
        self.assertEqual(bloco.count('dbh.confirmarEnvio(db,e.account,e.conversa,idMenu)'), 1)
        self.assertLess(bloco.index('for (menu in next.textosMenu())'), bloco.index('transporte.enviar('))


if __name__ == '__main__':
    unittest.main()
