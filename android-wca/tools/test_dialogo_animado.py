import pathlib, unittest
BASE=pathlib.Path(__file__).resolve().parents[1]/'app/src/main/java/com/wca/independente'
class AnimacaoDialogoTest(unittest.TestCase):
 def test_conteudo_entrada_saida_e_web(self):
  s=(BASE/'DialogoAnimado.kt').read_text()
  for text in ('postOnAnimation(quadro)','SystemClock.uptimeMillis()','val target = if (abrindo) 1f else .55f','htmlDireto','zoom(content,false,ticket) { finalizar() }','FLAG_NOT_TOUCHABLE'):
   self.assertIn(text,s)
  self.assertLess(s.index('override fun dismiss()'),s.index('aoFechar() } finally'))
 def test_dialogos_usam_classe_comum(self):
  for name in ('MenuWca','DialogoWca','CaixaPostal','ConfiguracoesApi','Avaliacoes','Avisos','RenovacaoPremium','ResultadoPremium','Premium','Conexoes','MainActivity','ProgressoReinicio'):
   self.assertIn('DialogoAnimado(', (BASE/(name+'.kt')).read_text(),name)

 def test_aviso_curto_entra_na_janela_da_frente(self):
  # 20/12: "toasts atrás das janelas" — o aviso entra no decorView do dialogo
  # que esta' por cima de todas agora, nunca atras dele.
  s=(BASE/'DialogoAnimado.kt').read_text()
  a=(BASE/'AvisoCurto.kt').read_text()
  self.assertIn('fun topEdge()', s)
  self.assertIn('opens.addLast(this)', s)
  self.assertIn('synchronized(opens) { opens.remove(this) }', s)
  self.assertIn('DialogoAnimado.topEdge()', a, 'o aviso nunca fica atras de um dialogo')
  self.assertLess(a.index('DialogoAnimado.topEdge()'), a.index('android.R.id.content'))
 def test_borda_de_premium_em_telas_html(self):
  s=(BASE/'MolduraDialogo.kt').read_text()
  for text in ('transform:scale(.55)','requestAnimationFrame(quadro)','wcaEntrada','wcaBorda','wcaSaida','240% 240%','linear-gradient(115deg,#11a5c0,#b5fb2a,#e0bf4d,#11a5c0)'):
   self.assertIn(text,s)
  for name in ('MenuWca','DialogoWca','CaixaPostal','ConfiguracoesApi','Avaliacoes','Avisos','RenovacaoPremium','ResultadoPremium','ProgressoReinicio','Conexoes'):
   self.assertIn('MolduraDialogo.apply(', (BASE/(name+'.kt')).read_text(),name)


class AvisoNaoSomeComAJanela(unittest.TestCase):
    def test_aviso_somente_em_janela_que_nao_esta_fechando(self):
        """21/12: "Midia baixada" piscava ~100 ms — o aviso grudava no dialogo
        que estava fechando e sumia junto. So' entra em janela estavel."""
        a = (BASE / 'AvisoCurto.kt').read_text()
        self.assertIn('topEdge is DialogoAnimado && (!topEdge.isShowing || topEdge.isFechando())', a)
