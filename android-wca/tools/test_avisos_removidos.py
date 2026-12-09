import pathlib, unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'
class AvisosRemovidosTest(unittest.TestCase):
 def test_avisos_ocultos_sem_remover_regra(self):
  ajustes=(ROOT/'java/com/wca/independente/ConfiguracoesApp.kt').read_text()
  editor=(ROOT/'assets/tarefas-editor.html').read_text()
  motor=(ROOT/'java/com/wca/independente/tarefas/GerenciadorFluxos.kt').read_text()
  self.assertNotIn('Tradução em andamento: algumas telas ainda aparecem em português.',ajustes)
  self.assertNotIn('perfil-descricao',editor)
  self.assertIn('PERFIS_CONFLITANTES',motor)
  # O reinicio do gatilho continua no motor; agora com um freio opcional (o tempo
  # marcado na tela) medido desde a ultima movimentacao do atendimento.
  self.assertIn('vigente.fluxo.repetirGatilho&&semFreio',motor)
  self.assertIn('MotorFluxo.avaliar(vigente.fluxo,e,null,null,permiteBoas(vigente))',motor)
  self.assertIn('now-session.atualizado>=vigente.intervaloRepeticaoMin*60_000L',motor)
  self.assertIn('vigente.intervaloRepeticaoMin<=0',motor)
