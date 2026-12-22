# -*- coding: utf-8 -*-
"""Guardas da variável própria (1.1.95): o motor rodando na JVM + as tabelas de nome.

Duas partes, como em tools/test_variaveis_evento.py:

- tools/tarefas-tests/TesteVariaveisProprias.java e compilado e EXECUTADO (javac + kotlinc +
  java): a troca, o ciclo, a colisão com o aviso e os campos da tarefa são medidos no objeto
  real, nenhum caso é escrito relendo texto-fonte;
- as tabelas de nome são conferidas nos tres arquivos (Java, Kotlin e HTML). Um nome que o
  procurar() do Java trata sozinho e que falte numa das listas é a porta para a pessoa criar
  "date" e perder a data do aviso -- exatamente o tipo de coisa que a 1.1.93 deixou passar com
  um marcador que ninguém lia.
"""
from __future__ import annotations

import json
import os
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
BASE = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas'
EDITOR = RAIZ / 'android-wca/app/src/main/assets/tarefas-editor.html'
AVULSA = RAIZ / 'android-wca/app/src/main/assets/tarefas-avulsas.html'
KOTLIN = BASE / 'VariaveisProprias.kt'
DO_APARELHO = BASE / 'VariaveisDoAparelho.kt'
JAVA = BASE / 'VariaveisEvento.java'
FLUXOS = BASE / 'GerenciadorFluxos.kt'
AVULSO_EXEC = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas/ExecutorAvulso.kt'
EDITOR_KT = BASE / 'TelaTarefas.kt'
AVULSO_KT = BASE / 'TelaEnvioAvulso.kt'
TESTE = RAIZ / 'android-wca/tools/tarefas-tests/TesteVariaveisProprias.java'
JAR = pathlib.Path(os.environ.get('WCA_JSON_JAR', str(pathlib.Path.home() / '.cache/wca-java/json.jar')))
TEM_JDK = bool(shutil.which('javac') and shutil.which('java'))


def kotlinc():
    achado = os.environ.get('WCA_KOTLINC') or shutil.which('kotlinc')
    return pathlib.Path(achado) if achado and pathlib.Path(achado).exists() else None


def stdlib(kc):
    candidato = kc.parent.parent / 'lib' / 'kotlin-stdlib.jar'
    return candidato if candidato.exists() else None


def versao_kotlin_do_projeto():
    """A versao do plugin que o CI usa (build.gradle.kts da raiz)."""
    m = re.search(r'org\.jetbrains\.kotlin\.android"\) version "([0-9.]+)"',
                  (RAIZ / 'android-wca/build.gradle.kts').read_text(encoding='utf-8'))
    return m.group(1) if m else ''


def versao_do_kotlinc(kc):
    try:
        s = subprocess.run([str(kc), '-version'], capture_output=True, text=True, timeout=180)
    except Exception:
        return ''
    m = re.search(r'kotlinc[-a-z]*\s+(\d+\.\d+\.\d+)', (s.stderr or '') + (s.stdout or ''))
    return m.group(1) if m else ''


class MotorRodandoNaJvm(unittest.TestCase):
    """A troca de verdade: os nomes criados pela pessoa no texto das tarefas."""

    @staticmethod
    def _roda():
        kc = kotlinc()
        if not (TEM_JDK and kc and JAR.exists()):
            return None, 'sem JDK, kotlinc (WCA_KOTLINC) ou org.json (WCA_JSON_JAR)', ''
        lib = stdlib(kc)
        if not lib:
            return None, 'sem kotlin-stdlib.jar ao lado do kotlinc', ''
        # O build do APK usa o plugin declarado no gradle. Compilar com outro kotlinc nao prova
        # nada: o 12/12 (1.1.95) o CLI 2.0.21 aceitou um `val naoAbre = valor == null || ...` que
        # o 1.9.24 do CI recusou (type mismatch: String? where String was expected) -- o APK quebrou
        # no CI depois de todas as suites locais verdes.
        pedida, usada = versao_kotlin_do_projeto(), versao_do_kotlinc(kc)
        if pedida and usada != pedida:
            return None, '', ("o kotlinc local e' %s, mas o aplicativo compila com %s; baixar o do "
                              "projeto: https://github.com/JetBrains/kotlin/releases/download/v%s/"
                              "kotlin-compiler-%s.zip (e apontar WCA_KOTLINC para ele)"
                              % (usada or '?', pedida, pedida, pedida))
        # Dois diretorios: o kotlinc 1.9.24 nao enxerga uma classe que esta' no classpath E no -d
        # ao mesmo tempo ("cannot access class ... Fonte") -- foi assim que o build do CI caiu com
        # todas as suites locais verdes. Cada etapa escreve num lugar, le do outro.
        with tempfile.TemporaryDirectory() as motor, tempfile.TemporaryDirectory() as saida:
            out = motor
            c = subprocess.run(['javac', '-encoding', 'UTF-8', '-d', out,
                                str(BASE / 'MotorFluxo.java'), str(BASE / 'TarefaTexto.java'),
                                str(BASE / 'FiltroOrigens.java'), str(JAVA)],
                               capture_output=True, text=True, timeout=600)
            if c.returncode:
                return '', '', 'javac motor: ' + c.stderr[-700:]
            k = subprocess.run([str(kc), '-nowarn', '-classpath', '%s:%s' % (JAR, motor), '-d', saida, str(KOTLIN)],
                               capture_output=True, text=True, timeout=900)
            if k.returncode:
                return '', '', 'kotlinc: ' + k.stderr[-700:]
            j = subprocess.run(['javac', '-encoding', 'UTF-8', '-cp', '%s:%s:%s' % (motor, saida, lib),
                                '-d', saida, str(TESTE)],
                               capture_output=True, text=True, timeout=600)
            if j.returncode:
                return '', '', 'javac teste: ' + j.stderr[-900:]
            r = subprocess.run(['java', '-cp', '%s:%s:%s:%s' % (saida, motor, JAR, lib),
                                'TesteVariaveisProprias'],
                               capture_output=True, text=True, timeout=300)
            return r.stdout + r.stderr, '', ('o teste JVM falhou: ' + (r.stdout + r.stderr)[-1200:]
                                             if r.returncode else '')

    def test_o_motor_troca_a_variavel_criada(self):
        saida, pular, erro = self._roda()
        if erro:
            self.fail(erro)          # compilou mal ou rodou mal: nada aqui pode ser "pular"
        if saida is None:
            self.skipTest(pular)      # so' falta de ferramenta pula, e diz o que falta
        self.assertIn('TODOS OS CASOS PASSARAM', saida, saida[-1500:])


def lista_kotlin(texto):
    bloco = re.search(r'val ESPECIAIS = listOf\((.*?)\)', texto, re.S)
    assert bloco, 'sumiu VariaveisProprias.ESPECIAIS'
    return sorted(set(re.findall(r'"([a-z_]+)"', bloco.group(1))))


def lista_js(texto):
    bloco = re.search(r'const SPECIAL_VARIABLES=\[(.*?)\];', texto, re.S)
    assert bloco, 'sumiu SPECIAL_VARIABLES no editor'
    return sorted(set(re.findall(r"'([a-z_]+)'", bloco.group(1))))


def nomes_do_java():
    """Os nomes que o procurar() do Java responde sem olhar o aviso."""
    corpo = JAVA.read_text(encoding='utf-8')
    dentro = corpo[corpo.index('private static String procurar('):corpo.index('private static String formatado(')]
    return sorted(set(re.findall(r'nameText\.equals\("([a-z_]+)"\)', dentro)))


class TabelasDeNome(unittest.TestCase):

    def setUp(self):
        self.kotlin = lista_kotlin(KOTLIN.read_text(encoding='utf-8'))
        self.js = lista_js(EDITOR.read_text(encoding='utf-8'))
        self.java = nomes_do_java()

    def test_as_duas_listas_de_nome_especial_sao_a_mesma_lista(self):
        self.assertEqual(self.kotlin, self.js,
                         'Kotlin %s x HTML %s' % (self.kotlin, self.js))

    def test_nenhum_nome_que_o_java_trata_so_zinho_fica_de_fora(self):
        faltando = [n for n in self.java if n not in self.kotlin]
        self.assertEqual([], faltando, 'o Java responde %s e a recusa de nome nao conhece' % faltando)

    def test_a_lista_nao_inventa_nome_que_o_java_nao_conhece(self):
        sobrando = [n for n in self.kotlin if n not in self.java]
        self.assertEqual([], sobrando, '%s nao e tratado pelo procurar(): recusar sem motivo' % sobrando)

    def test_o_editor_recusa_pelo_nome_normalizado(self):
        ed = EDITOR.read_text(encoding='utf-8')
        self.assertIn('if(reservadoEvent(nameText))return tr(', ed)
        for tabela in ('SPECIAL_VARIABLES', 'CROSS_VARIABLES', 'EVENT_VARIABLES', 'ALIAS_GROUP_VARIABLES'):
            self.assertIn(tabela, ed, 'reservadoDeEvento nao consulta ' + tabela)

    def test_o_molde_de_nome_e_o_mesdo_dos_dos_lados(self):
        kt = re.search(r'MOLDE = Regex\("\[a-z\]\[a-z0-9_\]\{1,(\d+)\}"\)', KOTLIN.read_text(encoding='utf-8'))
        js = re.search(r"if\(!/\^\[a-z\]\[a-z0-9_\]\{1,(\d+)\}\$/.test\(nameText\)\)", EDITOR.read_text(encoding='utf-8'))
        self.assertTrue(kt and js, 'sumiu o molde de nome em um dos lados')
        self.assertEqual(kt.group(1), js.group(1))
        self.assertEqual('40', re.search(r'NOME_MAX = (\d+)', KOTLIN.read_text(encoding='utf-8')).group(1))


class FiosDoApp(unittest.TestCase):
    """Os cabos: ponte, gravação e a passada dentro do envio."""

    def setUp(self):
        self.editor = EDITOR.read_text(encoding='utf-8')
        self.avulsa = AVULSA.read_text(encoding='utf-8')
        self.fluxos = FLUXOS.read_text(encoding='utf-8')

    def test_as_das_pontes_oferecem_a_mesma_janela(self):
        for kt, nome in ((EDITOR_KT, 'FluxosBridge'), (AVULSO_KT, 'AvulsoBridge')):
            texto = kt.read_text(encoding='utf-8')
            self.assertIn('@JavascriptInterface fun variaveisProprias(): String', texto, nome)
            self.assertIn('@JavascriptInterface fun gravarVariaveisProprias(bruto: String): String', texto, nome)
            self.assertIn('IdiomaWca.t(activity, it)', texto, nome + ': a frase de recusa sai sem traduo')

    def test_a_ponte_e_escolhida_pelo_editor_e_pelo_avulso(self):
        self.assertIn("function bridgeVariable(){return (typeof bridgeStandalone==='function'&&bridgeStandalone())"
                     "||window.FluxosBridge||window.AvulsoBridge}", self.editor)
        for arquivo in (self.editor, self.avulsa):
            self.assertIn('bridgeVariable()', arquivo)
            self.assertIn('gravarVariaveisProprias(', arquivo)

    # 1.1.95: tres caminhos de envio (aviso do perfil, agenda, aba ENVIOS). A conta correta nao e'
    # "uma vez no arquivo", e "uma vez por envio": ler preferencia dentro do laco de tarefas foi o
    # que a guarda sempre proibiu, e continua sendo o que ela mide -- agora em cada caminho.
    def test_a_lista_e_lida_uma_vez_por_caminho_de_envio(self):
        cortes = {'aviso do perfil': 'for ((indice,action) in next.actions.withIndex())',
                  'agenda': 'for(item in fila)'}
        aviso = self.fluxos.index('internal fun processar(')
        ocorrencia = self.fluxos.index('internal fun executarOcorrencia(')
        partes = (self.fluxos[aviso:ocorrencia], self.fluxos[ocorrencia:])
        self.assertEqual(2, len(partes), 'sumiu um caminho de envio do arquivo')
        for (nome, corte), alvo in zip(cortes.items(), partes):
            self.assertEqual(1, alvo.count('VariaveisDoAparelho.source('),
                             'o caminho %s le a lista do aparelho mais de uma vez' % nome)
            self.assertLess(alvo.index('VariaveisDoAparelho.source('), alvo.index(cortes[nome]),
                            'no caminho %s a lista foi lida DENTRO do laco de tarefas' % nome)
        antes = self.fluxos.index('val proprias = VariaveisDoAparelho.source(c, source)')
        depois_fonte = self.fluxos.index('val source = VariaveisEvento.comNomeDaAgenda(bruta)')
        self.assertLess(depois_fonte, antes, 'a lista e lida antes da fonte do evento')

    def test_a_avulsa_e_a_agenda_trocam_as_variaveis_criadas(self):
        # Decisao do usuario para a 1.1.95: a variavel tem que valer na tarefa avulsa/agendada.
        # Os dois caminhos nao tem aviso, entao vao com a fonte do evento nula e a do aparelho.
        # 15/12: a ocorrencia passou a aceitar a fonte do aviso (notificacao). O valor
        # continua nulo no caminho do horario -- a assinatura e' que garante -- e a lista
        # do aparelho segue entrando no preencher, que e' o que esta guarda mede.
        self.assertIn('VariaveisEvento.preencher(action, fonteEvento, proprias)', self.fluxos,
                      'a agenda voltou a mandar o texto cru')
        self.assertIn('fonteEvento:VariaveisEvento.Fonte?=null', self.fluxos,
                      'a ocorrencia sem aviso deixou de ter fonte de evento nula')
        avulso = AVULSO_EXEC.read_text(encoding='utf-8')
        self.assertIn('VariaveisEvento.preencher(paraMotor(efetiva, chat), null, VariaveisDoAparelho.source(c, null))',
                      avulso, 'a aba ENVIOS voltou a mandar {nome} cru para o WhatsApp')

    def test_a_passada_das_duas_fontes_entra_no_preencher(self):
        self.assertIn('}, source, proprias)', self.fluxos)
        self.assertIn('public static MotorFluxo.Acao preencher(MotorFluxo.Acao a, Fonte source, Fonte proprias)',
                      JAVA.read_text(encoding='utf-8'))
        self.assertIn('return preencher(a, source, null);', JAVA.read_text(encoding='utf-8'),
                      'a passada antiga mudou de comportamento')

    def test_a_janela_nao_e_a_mesma_em_duas_paginas(self):
        # classe CSS e literal de tr(); marcador de teste se escreve `dataset.x=...` no codigo --
        # o atributo nunca aparece escrito no HTML (mesma armadilha da guarda de class= em 1.1.93).
        for alvo in ('var-tabs', 'var-row', 'var-criar', 'MINHAS VARIÁVEIS', "dataset.varField='nameText'",
                     'dataset.varName=p.nameText', 'varPainel'):
            self.assertIn(alvo, self.avulsa, 'a janela da aba ENVIOS nao e a mesma do editor')

    def test_um_so_caminho_insere_no_campo(self):
        # a definicao + o cartao do evento + o cartao criado
        self.assertEqual(3, self.editor.count('insertIntoField('), 'o caminho de inserir se duplicou')
        self.assertNotIn("insertVariable(alvo,'{'+nome+'}');\n  usados++;", self.editor)

    def test_o_documento_gravado_e_o_que_a_tela_mostra(self):
        self.assertIn('const treta=saveOwnVars(after);', self.editor)
        self.assertIn('VAR_PROPRIAS.list=after;', self.editor,
                      'a tela adotou a lista antes de o aparelho confirmar a gravao')

    def test_a_gravacao_recusa_em_vez_de_gravar_meio_documento(self):
        texto = DO_APARELHO.read_text(encoding='utf-8')
        self.assertIn('if (treta != null) return treta', texto)
        self.assertIn('if (canonicos.isEmpty()) editor.remove(CHAVE)', texto)
        self.assertIn('commit()', texto, 'apply() mente quando a gravao falha')

    def test_o_arquivo_de_lista_e_compartilhado_por_perfil(self):
        texto = DO_APARELHO.read_text(encoding='utf-8')
        self.assertIn('"configuracoes_aplicativo"', texto)
        self.assertIn('"variaveis_proprias"', texto)


class FrasesNovas(unittest.TestCase):
    """Toda frase da aba nova e chave de catalogo nos cinco idiomas."""

    NOVAS = [
        'MINHAS VARIÁVEIS', 'VARIÁVEIS DO EVENTO', 'Nome da variável', 'text_message_show',
        'Só letra minúscula, número e traço embaixo. No texto, o nome entra entre chaves.',
        'Texto da variável',
        'O texto pode trazer variáveis do evento dentro: na hora de enviar, elas saem certas.',
        '+ ADICIONAR VARIÁVEL', 'SALVAR VARIÁVEL', 'CANCELAR CRIAÇÃO', 'Remover esta variável?',
        'Nenhuma variável ainda. Escreva um nome e um texto acima, e ela entra nesta lista.',
        'Variável guardada no aparelho.', 'sem texto ainda', 'Minhas variáveis',
        'A variável entra no campo onde você está digitando. O texto é o que você escreveu nela.',
        'A variável precisa de um nome.',
        'O nome precisa começar com letra e ter só letra minúscula, número ou traço embaixo.',
        'Esse nome já é de uma variável do evento.', 'Você já criou uma variável com esse nome.',
        'O limite de 50 variáveis próprias foi atingido.', 'O texto da variável é longo demais.',
        'Não foi possível guardar as variáveis.', 'Esse nome já mostra a data e a hora do aviso.',
        'O texto da variável é longo demais.',
    ]

    def test_cada_frase_e_chave_em_todos_os_idiomas(self):
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            c = json.loads((RAIZ / ('android-wca/app/src/main/assets/idiomas/%s.json' % idioma))
                           .read_text(encoding='utf-8'))
            faltando = sorted({f for f in self.NOVAS if f not in c})
            self.assertEqual([], faltando, '%s sem %s' % (idioma, faltando))

    def test_o_kotlin_so_usa_frase_de_catalogo(self):
        chaves = set(self.NOVAS)
        for arquivo in (KOTLIN, DO_APARELHO):
            texto = arquivo.read_text(encoding='utf-8')
            for frase in re.findall(r'return "([^"]{14,})"', texto):
                self.assertIn(frase, chaves, '%s devolve frase que nao e chave: %r' % (arquivo.name, frase))


if __name__ == '__main__':
    unittest.main()
