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
  self.assertIn('if(vigente.fluxo.repetirGatilho) MotorFluxo.avaliar(vigente.fluxo,e,null,null,permiteBoas(vigente))',motor)
