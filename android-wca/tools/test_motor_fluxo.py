import os, pathlib, shutil, subprocess, tempfile, unittest
ROOT=pathlib.Path(__file__).resolve().parents[2]
# org.json para o teste do interpretador: variável WCA_JSON_JAR (nada de caminho fixo).
JAR=pathlib.Path(os.environ.get("WCA_JSON_JAR", pathlib.Path.home()/".cache/wca-java/json.jar"))
class MotorFluxoTest(unittest.TestCase):
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_ordem_da_agenda(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteOrdemAgenda.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"MotorFluxo.java"),str(base/"TarefaTexto.java"),
                   str(base/"FiltroOrigens.java"),str(base/"OrdemAgenda.java"),str(test)],check=True,capture_output=True)
   r=subprocess.run(["java","-cp",out,"TesteOrdemAgenda"],check=True,capture_output=True,text=True)
   self.assertIn("grupo-por-grupo",r.stdout)

 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_motor_puro(self):
  with tempfile.TemporaryDirectory() as out:
   source=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteMotorFluxo.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(source),str(source.parent/"TarefaTexto.java"),str(source.parent/"FiltroOrigens.java"),str(test)],check=True,capture_output=True)
   r=subprocess.run(["java","-cp",out,"TesteMotorFluxo"],check=True,capture_output=True,text=True)
   # o bloco dos cards do menu (10/12, 20:30) tem de rodar de verdade: apagar o case inteiro
   # nao pode deixar o teste verde, como acontecia com a contagem solta de stdout.
   self.assertIn("cards do menu de atendimento (uma regra, um menu) OK",r.stdout)

 @unittest.skipUnless(shutil.which("javac") and shutil.which("java") and JAR.exists(), "JDK e org.json necessários")
 def test_webhook_enquete(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   jar=str(JAR)
   test=ROOT/"android-wca/tools/tarefas-tests/TesteInterpretadorEvento.java"
   subprocess.run(["javac","-encoding","UTF-8","-cp",jar,"-d",out,str(base/"MotorFluxo.java"),str(base/"TarefaTexto.java"),str(base/"FiltroOrigens.java"),str(base/"InterpretadorEvento.java"),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out+":"+jar,"TesteInterpretadorEvento"],check=True,capture_output=True)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_janela_de_horario(self):
  with tempfile.TemporaryDirectory() as out:
   source=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas/JanelaHorario.java"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteJanelaHorario.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(source),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out,"TesteJanelaHorario"],check=True,capture_output=True)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_resumo_de_grupo_do_android(self):
  # 16/12, print do cartao "Divulgação 02 / Novas mensagens: 7": o perfil foi acionado pelo
  # resumo que o proprio Android junta, nao pela mensagem de alguem. Medido na JVM.
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteResumoGrupo.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"MotorFluxo.java"),str(base/"TarefaTexto.java"),
                   str(base/"FiltroOrigens.java"),str(test)],check=True,capture_output=True)
   r=subprocess.run(["java","-cp",out,"TesteResumoGrupo"],check=True,capture_output=True,text=True)
   self.assertIn("RESUMO DE GRUPO OK",r.stdout)
   self.assertNotIn("FALHOU",r.stdout)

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


 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_filtro_origens(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteFiltroOrigens.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"FiltroOrigens.java"),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out,"TesteFiltroOrigens"],check=True,capture_output=True)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_parametros_tarefa_texto(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteTarefaTexto.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"FiltroOrigens.java"),str(base/"TarefaTexto.java"),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out,"TesteTarefaTexto"],check=True,capture_output=True)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_agenda_semanal(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteAgendaSemanal.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"AgendaSemanal.java"),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out,"TesteAgendaSemanal"],check=True,capture_output=True)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_agenda_repeticao(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteAgendaRepeticao.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"AgendaSemanal.java"),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out,"TesteAgendaRepeticao"],check=True,capture_output=True)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_agenda_faixa(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteAgendaFaixa.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"AgendaSemanal.java"),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out,"TesteAgendaFaixa"],check=True,capture_output=True)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_chamada(self):
  """Gatilhos e tarefa de chamada: filtros de tipo/numero, recusa e o perfil pelo avaliar()."""
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteChamadaMotor.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"MotorFluxo.java"),str(base/"TarefaTexto.java"),str(base/"FiltroOrigens.java"),str(test)],check=True,capture_output=True)
   r=subprocess.run(["java","-cp",out,"TesteChamadaMotor"],check=True,capture_output=True,text=True)
   self.assertIn("Chamada:",r.stdout)
 @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK necessário")
 def test_agenda_pontual(self):
  with tempfile.TemporaryDirectory() as out:
   base=ROOT/"android-wca/app/src/main/java/com/wca/independente/tarefas"
   test=ROOT/"android-wca/tools/tarefas-tests/TesteAgendaPontual.java"
   subprocess.run(["javac","-encoding","UTF-8","-d",out,str(base/"AgendaPontual.java"),str(test)],check=True,capture_output=True)
   subprocess.run(["java","-cp",out,"TesteAgendaPontual"],check=True,capture_output=True)
