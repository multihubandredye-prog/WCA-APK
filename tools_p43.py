# -*- coding: utf-8 -*-
"""1.1.120 -- ajuste dos guardas que ainda cobravam a marca crua do Android."""
import pathlib

passos = []


def trocar(caminho, de, para, vezes=1):
    p = pathlib.Path(caminho)
    s = p.read_text(encoding='utf-8')
    n = s.count(de)
    if n == 0 and s.count(para) == vezes:
        passos.append('%s (ja)' % p.name)
        return
    assert n == vezes, '%s: %d ancoras para %r' % (caminho, n, de[:50])
    p.write_text(s.replace(de, para), encoding='utf-8')
    passos.append('%s: %r' % (p.name, de[:40]))


# o modulo nao tinha o nucleo java entre os textos lidos -- a guarda nova precisa dele
P = 'android-wca/tools/test_notificacao_ocorrencia.py'
trocar(P, "PONTE = (JAVA / 'tarefas/TelaTarefas.kt').read_text(encoding='utf-8')",
       "PONTE = (JAVA / 'tarefas/TelaTarefas.kt').read_text(encoding='utf-8')\n"
       "MOTOR = (JAVA / 'tarefas/MotorFluxo.java').read_text(encoding='utf-8')")

# a linha do grupo nao e' mais a marca crua: e' a decisao do nucleo
Q = 'android-wca/tools/test_propriedades_perfil.py'
trocar(Q, """    def test_o_aviso_sabe_se_e_resumo(self):
        self.assertIn('"grupo" to (if (runCatching { sbn.isGroup }.getOrDefault(false)) "true" else "false")', APP)""",
       """    def test_o_aviso_sabe_se_e_resumo(self):
        # 16/12, 18:08, no aparelho: "mesmo as notificacoes normais que tao chegando nao tao
        # ativando o perfil ... quando eu desmarcou comecou a exibir o flash". O Android marca
        # todo aviso de chat como grupo nesse Xiaomi, entao a marca crua no campo grupo calava
        # o perfil inteiro. Quem decide passou a ser o nucleo (medido em TesteResumoGrupo).
        self.assertIn('val resumo = MotorFluxo.pareceResumo(runCatching { sbn.isGroup }'
                      '.getOrDefault(false), titulo, corpo)', APP)
        self.assertIn('"grupo" to (if (resumo) "true" else "false")', APP)
        self.assertNotIn('"grupo" to (if (runCatching { sbn.isGroup }', APP,
                      'a marca crua do Android voltou a decidir o que e resumo')""")

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
