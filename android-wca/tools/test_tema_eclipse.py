import json,pathlib,unittest
BASE=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'
class TemaTest(unittest.TestCase):
 def test_padrao_persistencia_e_escolha(self):
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text(); c=(BASE/'java/com/wca/independente/ConfiguracoesApp.kt').read_text(); i=(BASE/'java/com/wca/independente/IdiomaWca.kt').read_text()
  self.assertIn('getString("tema", "padrao")',t); self.assertIn('paleta(c).bg',t)
  self.assertIn('putString("tema", tema)',t); self.assertIn("TemaWca.paletas.chunked(2)",c); self.assertIn("TemaWca.definir(activity,tema.id)",c)
  self.assertIn('activity.recreate()',c); self.assertIn('TemaWca.aplicarHtml(c, html)',i);self.assertIn('return pagina',i)
  for lang in ('pt','en','it','fr','ru'):
   d=json.loads((BASE/'assets/idiomas'/f'{lang}.json').read_text());self.assertTrue(all(d.get(x) for x in ('Tema','Padrão','Eclipse','Claro','Oceano','Floresta','Pôr do sol','Selecionado','Musgo')))
 def test_posicionamento_e_sem_dados_em_css(self):
  m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text();t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  self.assertIn('ic_ajustes_wca',m);self.assertIn('Gravity.TOP or android.view.Gravity.START',m);self.assertIn('Gravity.TOP or android.view.Gravity.END',m)
  self.assertIn('rootWindowInsets?.systemWindowInsetTop',m);self.assertIn('aviso.translationX = -120*d',m)
  self.assertNotIn('innerHTML',t);self.assertNotIn('filter:invert',t);self.assertIn('cor("#000000")',t)
class MusgoTest(unittest.TestCase):
 """Tema Musgo: fundo verde-mar, cartao grafite esverdeado e acento verde-menta."""
 def test_paleta_musgo(self):
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  self.assertIn('Paleta("musgo","Musgo",cor("#061313"),cor("#101c19"),cor("#16241f"),cor("#e6f2ec"),cor("#9fb9ae"),cor("#1e3a30"),cor("#9fe5c2"),cor("#06251a"))',t)
  # o acento e' claro: o texto por cima dele tem de ser escuro
  self.assertIn('cor("#9fe5c2"),cor("#06251a")',t)
 def test_acento_nao_e_confundido_com_aviso(self):
  # O remapeamento preserva vermelho/laranja: o verde do acento nao cai nessa faixa.
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  self.assertIn('if (sat>.45f && (h<25f || h>340f) && v>.45f) return original',t)
