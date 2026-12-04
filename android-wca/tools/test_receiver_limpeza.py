import pathlib, unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'
class ReceiverLimpezaTest(unittest.TestCase):
 def test_limpeza_atomica_sincronizada(self):
  s=(ROOT/'java/com/wca/independente/receiver/HistoricoReceiver.kt').read_text()
  clear=s.split('fun limpar(context: Context)',1)[1].split('fun adicionar',1)[0]
  self.assertIn('synchronized(lock)',clear);self.assertIn('AtomicFile(f)',clear)
  self.assertLess(clear.index('a.finishWrite(out)'),clear.index('MiniaturasReceiver.limpar(context, emptySet())'))
  self.assertIn('a.failWrite(out)',clear)
 def test_confirmacao_e_animacoes(self):
  s=(ROOT/'java/com/wca/independente/MainActivity.kt').read_text()
  self.assertIn('Limpar histórico?',s);self.assertIn('setNegativeButton("CANCELAR"',s);self.assertIn('HistoricoReceiver.limpar(applicationContext)',s)
  theme=(ROOT/'res/values/tema.xml').read_text();self.assertIn('android:dialogTheme',theme);self.assertIn('android:windowExitAnimation',theme);self.assertIn('android:windowEnterAnimation',theme)
