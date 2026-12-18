import json,pathlib,unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'
class StatusIdiomasTest(unittest.TestCase):
 def test_estados_conhecidos_e_nome_do_projeto(self):
  keys=['WHATS CONNECT API','CONEXÃO PRINCIPAL','CONECTADO','CONECTANDO','DESCONECTADO','NÃO VERIFICADO','ONLINE','OFFLINE','Online','Indisponível','Reiniciando','PRIMÁRIO','AUXILIAR','TELEGRAM']
  for lang in ('pt','en','it','fr','ru'):
   dic=json.loads((ROOT/'assets/idiomas'/f'{lang}.json').read_text())
   for key in keys:self.assertTrue(dic.get(key),f'{lang}: {key}')
   self.assertEqual(dic['TELEGRAM'],'TELEGRAM')
  ru=json.loads((ROOT/'assets/idiomas/ru.json').read_text())
  self.assertNotEqual(ru['WHATS CONNECT API'],'WHATS CONNECT API')
  self.assertEqual(ru['CONECTADO'],'ПОДКЛЮЧЕНО');self.assertEqual(ru['ONLINE'],'В СЕТИ')
 def test_somente_apresentacao_traduzida(self):
  card=(ROOT/'java/com/wca/independente/CartaoEstadoInstalacao.kt').read_text()
  # 17/12: o diagrama animado continua traduzindo cada estado via IdiomaWca.t.
  # 1.1.150: o texto de status ("API ONLINE", "WhatsApp: conectado…") saiu de
  # cena -- a animacao ja mostra o estado; os rotulos da trilha e' que traduzem.
  self.assertIn('IdiomaWca.t(context, "ARQUIVOS")',card)
  # 1.1.152: o ultimo ponto virou "OK" (pedido: mais profissional).
  self.assertIn('IdiomaWca.t(context, "OK")',card)
  self.assertNotIn('WhatsApp: conectado',card)
  self.assertNotIn('"titulo"',card)
  # 1.1.151: o numero da conta tambem nao aparece nessa tela (identidade vive
  # na aba Conexoes).
  self.assertNotIn('"sub"',card)
  self.assertIn('state.equals("CONECTADO", true)',card)
  main=(ROOT/'java/com/wca/independente/MainActivity.kt').read_text()
  self.assertIn('IdiomaWca.t(this@MainActivity, "WHATS CONNECT API")',main)
  self.assertIn('message.startsWith("API ONLINE")',main)
  avisos=(ROOT/'java/com/wca/independente/Avisos.kt').read_text()
  self.assertIn('text = estado.texto',avisos)
