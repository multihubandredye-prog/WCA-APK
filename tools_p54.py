# -*- coding: utf-8 -*-
"""1.1.122 -- a linha que o p46 triplicou dentro do campos(), e a guarda que faltava."""
import pathlib

KOT = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas/NotificacoesApp.kt')
k = KOT.read_text(encoding='utf-8')
VELHA = '            "titulo" to titulo, "nao_lidas" to naoLidas, "nao_lidas" to naoLidas, "nao_lidas" to naoLidas,\n'
NOVA = '            "titulo" to titulo, "nao_lidas" to naoLidas,\n'
if VELHA in k:
    k = k.replace(VELHA, NOVA, 1)
    KOT.write_text(k, encoding='utf-8')
    print('campos(): a chave "nao_lidas" aparecia 3 vezes na mesma linha, ficou uma')
else:
    assert NOVA in k, 'a linha do campos() nao bate'
    print('campos(): (ja)')

T = pathlib.Path('android-wca/tools/test_propriedades_perfil.py')
t = T.read_text(encoding='utf-8')
alvo = '    def test_as_variaveis_moram_na_guia_e_nao_na_tela(self):'
assert t.count(alvo) == 1, 'a ancora do teste da guia mudou'
GUARDA = '''    def test_toda_variavel_do_aponta_para_um_campo_que_existe(self):
        # Sem isso um nome trocado no mapa passa despercebido na tela e no APK: a variavel
        # simplesmente nunca troca, e vira texto literal no aviso. Vale ainda mais agora que o
        # mapa cresceu com os apelidos em portugues (16/12, 19:24).
        mapa = re.search(r'val VARIAVEIS = mapOf\\((.*?)\\n    \\) \\+ ANTIGAS', APP, re.S)
        self.assertTrue(mapa, 'o mapa VARIAVEIS mudou de forma')
        pares = dict(re.findall(r'"(notif_[a-z_]+)" to "(\\w+)"', mapa.group(1)))
        self.assertEqual(12, len(pares), 'a janela tem 12 azulejos: %d' % len(pares))
        antigas = re.search(r'private val ANTIGAS = mapOf\\((.*?)\\n    \\)', APP, re.S)
        self.assertTrue(antigas, 'a tabela ANTIGAS mudou de forma')
        apelidos = dict(re.findall(r'"(notif_[a-z_]+)" to "(\\w+)"', antigas.group(1)))
        self.assertEqual(10, len(apelidos), 'sao 10 nomes antigos: %d' % len(apelidos))
        # os campos que o campos() devolve ao motor
        corpo = APP[APP.index('return mapOf('):]
        corpo = corpo[:corpo.index('\\n        )')]
        campos = set(re.findall(r'"(\\w+)" to ', corpo))
        for nome, campo in sorted(list(pares.items()) + list(apelidos.items())):
            self.assertIn(campo, campos, '{%s} aponta para "%s", que o campos() nao devolve' % (nome, campo))

'''
if 'test_toda_variavel_do_aponta_para_um_campo_que_existe' in t:
    print('test_propriedades_perfil (ja)')
else:
    T.write_text(t.replace(alvo, GUARDA + alvo, 1), encoding='utf-8')
    print('test_propriedades_perfil: guarda do mapa para campo')
