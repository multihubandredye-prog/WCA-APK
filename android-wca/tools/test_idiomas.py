import json, pathlib, re, unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'
class IdiomasTest(unittest.TestCase):
 def test_catalogos_com_mesmas_chaves(self):
  cats={lang:json.loads((ROOT/'assets/idiomas'/f'{lang}.json').read_text()) for lang in ('pt','en','it','fr','ru')}
  for lang,c in cats.items():
   self.assertEqual(set(c),set(cats['pt']),lang)
   self.assertTrue(all(isinstance(v,str) and v.strip() for v in c.values()),lang)
  for key in ('INSTALAÇÃO','CONEXÕES','RECEBIMENTOS','Idioma do aparelho','Animação ao abrir e fechar janelas'):
   self.assertIn(key,cats['pt'])
 def test_config_nao_altera_api_e_animacao(self):
  s=(ROOT/'java/com/wca/independente/IdiomaWca.kt').read_text()
  self.assertIn('configuracoes_aplicativo',s);self.assertIn('Resources.getSystem()',s);self.assertNotIn('HttpURLConnection',s)
  d=(ROOT/'java/com/wca/independente/DialogoAnimado.kt').read_text();self.assertGreaterEqual(d.count('IdiomaWca.animacoes(owner)'),2)
  mold=(ROOT/'java/com/wca/independente/MolduraDialogo.kt').read_text();self.assertIn('if(!window.wcaAnimacoes)',mold);self.assertIn('wcaBordaDupla 6s linear infinite',mold)

 def test_todo_texto_da_interface_tem_traducao(self):
  """Toda string passada a tr() nos dois editores precisa existir nos 5 catalogos.

  Antes daqui as tarefas novas (avatar/agenda, aba ENVIOS, permissoes) entravam em
  portugues e ficavam sem traducao: o usuario via a tela metade em outro idioma.
  """
  import re
  base=ROOT/'assets'
  textos=set()
  for nome in ('tarefas-editor.html','tarefas-avulsas.html'):
   s=(base/nome).read_text(encoding='utf-8')
   textos |= set(re.findall(r"tr\('([^']{2,120})'\)", s)) | set(re.findall(r'tr\("([^"]{2,120})"\)', s))
  (base/'..'/'..').resolve()
  textos |= set()
  ex = (pathlib.Path(__file__).resolve().parents[1]/'tools/assets/avulso-extra.js').read_text(encoding='utf-8')
  textos |= set(re.findall(r"tr\('([^']{2,120})'\)", ex)) | set(re.findall(r'tr\("([^"]{2,120})"\)', ex))
  # fragmentos montados por concatenacao ("Enviados: ") nao sao textos completos.
  reais={t for t in textos if t.strip() and t==t.strip()}
  for lang in ('pt','en','it','fr','ru'):
   dic=json.loads((base/'idiomas'/f'{lang}.json').read_text(encoding='utf-8'))
   faltando=sorted(t for t in reais if t not in dic)
   self.assertEqual(faltando,[],f'{lang}: {len(faltando)} texto(s) sem traducao, ex.: {faltando[:3]}')
