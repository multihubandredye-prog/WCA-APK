# -*- coding: utf-8 -*-
"""1.1.121 -- janela, guia, catalogos, guardas e changelog da variavel {notif_nao_lidas}."""
import json
import pathlib

D = json.loads(pathlib.Path('tools_p45_dados.json').read_text(encoding='utf-8'))
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')
passos = []


def trocar(caminho, de, para, vezes=1, nome=''):
    p = pathlib.Path(caminho)
    s = p.read_text(encoding='utf-8')
    n = s.count(de)
    if n == 0 and s.count(para) == vezes:
        passos.append('%s (ja)' % (nome or pathlib.Path(caminho).name))
        return
    assert n == vezes, '%s: %d ancoras para %r' % (caminho, n, de[:60])
    p.write_text(s.replace(de, para), encoding='utf-8')
    passos.append('%s: %s' % (nome or pathlib.Path(caminho).name, de[:40].replace('\n', ' ')))


# 1 -- o teste java entra no portao, ao lado do do resumo
METODO = '''
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_a_contagem_de_nao_lidas_sai_do_titulo(self):
  # 16/12, 18:43, print do cartao do Flash: "a variavel ta mostrando tambem as mensagens nao
  # lidas, seria melhor colocar uma variavel separada para isso". Medido na JVM, porque o
  # que decide aqui e' o nucleo java -- e nao o texto da fonte.
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteContagemDoTitulo.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"MotorFluxo.java"),str(base/"TarefaTexto.java"),
                   str(base/"FiltroOrigens.java"),str(test)],check=True,capture_output=True)
   r=subprocess.run(["java","-Dfile.encoding=UTF-8","-cp",out,"TesteContagemDoTitulo"],check=True,capture_output=True,text=True)
   self.assertIn("CONTAGEM DO TITULO OK",r.stdout)
   self.assertNotIn("FALHOU",r.stdout)

'''
ANCORA = '''
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_filtro_origens(self):'''
trocar('android-wca/tools/test_motor_fluxo.py', ANCORA, METODO + ANCORA, nome='test_motor_fluxo.py')

# 2 -- o azulejo novo na janela VARIÁVEIS
trocar('android-wca/app/src/main/assets/tarefas-editor.html',
       " ['notif_grupo',tr('É resumo de grupo?'),'aviso'],",
       " ['notif_grupo',tr('É resumo de grupo?'),'aviso'],\n"
       " ['notif_nao_lidas',tr('Mensagens não lidas'),'aviso'],", nome='tarefas-editor.html')

# 3 -- a guia: o {notif_titulo} novo texto e o {notif_nao_lidas}
trocar('android-wca/app/src/main/assets/ajuda-wca.html',
       '<li>{notif_titulo}: o título do aviso. Num grupo costuma ser o nome do contato ou do grupo.</li>',
       '<li>%s</li>' % D['li_titulo']['pt'], nome='ajuda (titulo)')
trocar('android-wca/app/src/main/assets/ajuda-wca.html',
       '<li>{notif_grupo}: true quando o aviso é a linha de resumo que o Android junta do chat, '
       'false quando é um aviso individual.</li>',
       '<li>{notif_grupo}: true quando o aviso é a linha de resumo que o Android junta do chat, '
       'false quando é um aviso individual.</li>\n<li>%s</li>' % D['li_nova']['pt'], nome='ajuda (nao lidas)')

# 4 -- catalogos: o azulejo, as duas frases da guia e a nota do changelog
for i in IDIOMAS:
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    antes = len(dados)
    assert D['li_titulo_velha'] in dados or D['li_titulo']['pt'] in dados, '%s: guia sem a chave' % i
    dados.pop(D['li_titulo_velha'], None)
    dados[D['tile']['pt']] = D['tile'][i]
    dados[D['li_titulo']['pt']] = D['li_titulo'][i]
    dados[D['li_nova']['pt']] = D['li_nova'][i]
    dados[D['nota']['pt']] = D['nota'][i]
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d -> %d chaves' % (i, antes, len(dados)))

# 5 -- guardas que enumeram as variaveis do aviso
LISTA = '''                     'notif_linhas', 'notif_categoria', 'notif_grupo', 'notif_hora', 'notif_data',
                     'notif_data_hora'):'''
LISTA_NOVA = '''                     'notif_linhas', 'notif_categoria', 'notif_grupo', 'notif_hora', 'notif_data',
                     'notif_data_hora', 'notif_nao_lidas'):'''
trocar('android-wca/tools/test_variaveis_evento.py', LISTA, LISTA_NOVA, nome='test_variaveis_evento (lista)')
trocar('android-wca/tools/test_variaveis_evento.py',
       "        self.assertEqual(32, len(pares), 'nomes amigaveis: %d' % len(pares))",
       "        # 16/12, 18:43: {notif_nao_lidas} e a decima segunda, o contador que saía no título.\n"
       "        self.assertEqual(33, len(pares), 'nomes amigaveis: %d' % len(pares))",
       nome='test_variaveis_evento (contagem)')
MAPA = """        for nome in ('\"notif_data\"', '\"notif_data_hora\"', '\"notif_pacote\"', '\"notif_linhas\"'):"""
MAPA_NOVO = """        for nome in ('\"notif_data\"', '\"notif_data_hora\"', '\"notif_pacote\"', '\"notif_linhas\"',
                     '\"notif_nao_lidas\"'):"""
trocar('android-wca/tools/test_variaveis_evento.py', MAPA, MAPA_NOVO, nome='test_variaveis_evento (mapa)')

trocar('android-wca/tools/test_notificacao_ocorrencia.py',
       "                     'notif_linhas', 'notif_categoria', 'notif_hora', 'notif_data', 'notif_data_hora'):",
       "                     'notif_linhas', 'notif_categoria', 'notif_hora', 'notif_data', 'notif_data_hora',\n"
       "                     'notif_nao_lidas'):", nome='test_notificacao_ocorrencia (lista)')

trocar('android-wca/tools/test_propriedades_perfil.py',
       "                  '{notif_data}', '{notif_data_hora}'):",
       "                  '{notif_data}', '{notif_data_hora}', '{notif_nao_lidas}'):",
       nome='test_propriedades_perfil (guia)')
trocar('android-wca/tools/test_propriedades_perfil.py',
       '''        self.assertIn("['notif_grupo',tr('É resumo de grupo?'),'aviso']", EDITOR)''',
       '''        self.assertIn("['notif_grupo',tr('É resumo de grupo?'),'aviso']", EDITOR)
        # 16/12, 18:43: o contador que vinha escrito dentro do titulo ganhou azulejo e campo proprios
        self.assertIn("['notif_nao_lidas',tr('Mensagens não lidas'),'aviso']", EDITOR)
        self.assertIn('"notif_nao_lidas" to "nao_lidas"', APP)
        self.assertIn('"nao_lidas" to naoLidas', APP)
        self.assertIn('val particao = MotorFluxo.separarContagemDoTitulo(bruto)', APP)''',
       nome='test_propriedades_perfil (azulejo)')

# 6 -- o verificador do apk
C = 'android-wca/tools/conferir_apk.py'
trocar(C, "    confere('{notif_hora} virou hora de relogio', tem(dex, 'notif_data_hora') and 'notif_data_hora' in editor)",
       "    confere('{notif_hora} virou hora de relogio', tem(dex, 'notif_data_hora') and 'notif_data_hora' in editor)\n"
       "    # 16/12, 18:43: o contador de nao lidas saiu do titulo e virou variavel\n"
       "    confere('{notif_nao_lidas} sai do titulo e tem campo proprio',\n"
       "            tem(dex, 'separarContagemDoTitulo') and tem(dex, 'notif_nao_lidas')\n"
       "            and 'notif_nao_lidas' in editor and 'notif_nao_lidas' in avulsas\n"
       "            and D_CHAVE_CONTAGEM in ajuda and D_CHAVE_CONTAGEM in catalogo['pt'])",
       nome='conferir_apk (cheque)')

# a constante da frase da guia, gerada do mesmo dado que entrou na tela
c = pathlib.Path(C).read_text(encoding='utf-8')
nada = "CHAVE_GRUPO = ("
pedaco, partes = '', []
for palavra in D['li_nova']['pt'].split(' '):
    if len(pedaco) + len(palavra) + 1 > 68:
        partes.append(pedaco)
        pedaco = ''
    pedaco += palavra + ' '
partes.append(pedaco.rstrip())
assert ''.join(partes) == D['li_nova']['pt'], 'a quebra de linha comeu espaco'
defs = ('# a frase da guia que apresenta {notif_nao_lidas} (16/12, 18:43). Literal de proposito:\n'
        '# o cheque roda contra o apk, nao contra a arvore.\nD_CHAVE_CONTAGEM = (\n')
for parte in partes:
    defs += '    %s\n' % json.dumps(parte, ensure_ascii=False)
defs += ')\n\n'
assert c.count(nada) == 1
c = c.replace(nada, defs + nada, 1)
pathlib.Path(C).write_text(c, encoding='utf-8')
passos.append('conferir_apk.py: D_CHAVE_CONTAGEM')

# 7 -- changelog
CL = pathlib.Path('resources/changelog.txt')
texto = CL.read_text(encoding='utf-8')
if D['nota']['pt'] not in texto:
    linhas = texto.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    linhas.insert(1, '➪ ' + D['nota']['pt'])
    CL.write_text('\n'.join(linhas), encoding='utf-8')
    passos.append('changelog: nota da contagem')
else:
    passos.append('changelog (ja)')

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
