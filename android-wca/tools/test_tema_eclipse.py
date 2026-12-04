import json,pathlib,unittest
BASE=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'
class TemaTest(unittest.TestCase):
 def test_padrao_persistencia_e_escolha(self):
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text(); c=(BASE/'java/com/wca/independente/ConfiguracoesApp.kt').read_text(); i=(BASE/'java/com/wca/independente/IdiomaWca.kt').read_text()
  self.assertIn('getString("tema", "padrao")',t); self.assertIn('paleta(c).bg',t)
  self.assertIn('putString("tema", tema)',t); self.assertIn("TemaWca.paletas.chunked(2)",c); self.assertIn("TemaWca.definir(activity,tema.id)",c)
  self.assertIn('activity.recreate()',c); self.assertIn('TemaWca.aplicarHtml(c, html)',i);self.assertIn('return pagina',i)
  for lang in ('pt','en','it','fr','ru'):
   d=json.loads((BASE/'assets/idiomas'/f'{lang}.json').read_text());self.assertTrue(all(d.get(x) for x in ('Tema','Padrão','Eclipse','Claro','Oceano','Floresta','Pôr do sol','Selecionado')))
 def test_posicionamento_e_sem_dados_em_css(self):
  m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text();t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  self.assertIn('ic_ajustes_wca',m);self.assertIn('Gravity.TOP or android.view.Gravity.START',m);self.assertIn('Gravity.TOP or android.view.Gravity.END',m)
  self.assertIn('rootWindowInsets?.systemWindowInsetTop',m);self.assertIn('aviso.translationX = -120*d',m)
  self.assertNotIn('innerHTML',t);self.assertNotIn('filter:invert',t);self.assertIn('cor("#000000")',t)
