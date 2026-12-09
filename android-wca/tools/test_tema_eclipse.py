import json,pathlib,unittest
BASE=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'
class TemaTest(unittest.TestCase):
 def test_padrao_persistencia_e_escolha(self):
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text(); c=(BASE/'java/com/wca/independente/ConfiguracoesApp.kt').read_text(); i=(BASE/'java/com/wca/independente/IdiomaWca.kt').read_text()
  self.assertIn('getString("tema", "padrao")',t); self.assertIn('paleta(c).bg',t)
  self.assertIn('putString("tema", tema)',t); self.assertIn("TemaWca.definir(activity, id)",c)
  # Tema e idioma em campos de selecao: a lista abre so quando o usuario toca.
  self.assertIn("campoSelecao(",c)
  self.assertIn("seletor(activity, t(\"Tema\"), TemaWca.paletas.map",c)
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
class TemasFemininosTest(unittest.TestCase):
 """Os quatro temas pedidos em 16/09: Rose, Orquidea, Pessego e Noite de gala.

 As cores sao as mesmas do catalogo de previa (temas-femininos.html). Se alguem
 mexer numa ponta, o teste avisa: a tela de escolha nao pode mostrar uma cor e o
 app usar outra.
 """
 ESPERADO = {
  'rose': ('Rosé', '#1b0f14', '#2a1720', '#361d29', '#ffe9ef', '#d9aebd', '#5e3244', '#ff7aa2', '#2a0713', False),
  'orquidea': ('Orquídea', '#170d1c', '#221228', '#2d1836', '#f8e9ff', '#c9a6d6', '#4d2a5c', '#d97bff', '#24022f', False),
  'pessego': ('Pêssego', '#fff6f0', '#ffffff', '#ffeadf', '#40241a', '#7f5644', '#f7d3c0', '#c04a25', '#ffffff', True),
  'gala': ('Noite de gala', '#0b0a0d', '#141319', '#1c1b22', '#f5f1e6', '#a9a294', '#35323d', '#e6c069', '#241b06', False),
 }

 def test_paletas_no_app(self):
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  for ident, (nome, bg, sup, interno, texto, secundario, borda, acento, textoAcento, claro) in self.ESPERADO.items():
   linha=('Paleta("%s","%s",cor("%s"),cor("%s"),cor("%s"),cor("%s"),cor("%s"),cor("%s"),cor("%s"),cor("%s")%s)'
          % (ident, nome, bg, sup, interno, texto, secundario, borda, acento, textoAcento, ',true' if claro else ''))
   self.assertIn(linha, t, ident)

 def test_contraste_legivel(self):
  # Texto sobre o fundo e texto do botao sobre o acento precisam passar em 4.5:1.
  def lum(h):
   ch=[int(h[i:i+2],16)/255 for i in (1,3,5)]
   ch=[c/12.92 if c<=0.03928 else ((c+0.055)/1.055)**2.4 for c in ch]
   return .2126*ch[0]+.7152*ch[1]+.0722*ch[2]
  def razao(a,b):
   la,lb=lum(a),lum(b);return (max(la,lb)+.05)/(min(la,lb)+.05)
  for ident, (nome, bg, sup, interno, texto, secundario, borda, acento, textoAcento, claro) in self.ESPERADO.items():
   self.assertGreaterEqual(razao(texto,bg),4.5,ident)
   self.assertGreaterEqual(razao(textoAcento,acento),4.5,ident)

 def test_nomes_traduzidos(self):
  for lang in ('pt','en','fr','it','ru'):
   d=json.loads((BASE/'assets/idiomas'/f'{lang}.json').read_text(encoding='utf-8'))
   for nome in ('Rosé','Orquídea','Pêssego','Noite de gala'):
    self.assertTrue(d.get(nome), f'{lang}: {nome}')

 def test_tema_claro_marcado(self):
  # Só o Pessego e' claro: os outros tres tem fundo escuro.
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  self.assertIn('cor("#c04a25"),cor("#ffffff"),true)',t)

if __name__ == "__main__":
 unittest.main()

class TemaNaoVoltaAoTempoDeExecucao(unittest.TestCase):
 """Bug do print de 08/12 21:14: abas com o petroleo do projeto por 3-4 s.

 O pintor generico marcava desenho e texto como \"ja' pintado\" na primeira
 passada. As abas e o cartao de status sao recriados em tempo de execucao, entao
 voltavam com as cores do projeto e o pintor se recusava a corrigi-los ate' a
 proxima troca de aba.
 """

 def test_pintor_nao_marca_o_que_ainda_vai_mudar(self):
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  # Nada de guardar "ja' pintei esta View/texto" no pintor generico.
  self.assertNotIn('val texts=WeakHashMap<TextView,Int>(); val draws', t)
  # O que nasceu com o tema e' respeitado pela marca, e a View marcada nao e' tocada.
  self.assertIn('MarcaTema.marcar(novo)', t)
  self.assertIn('desenhosPintados[d] = true', t)
  self.assertIn('!MarcaTema.ignorada(v) && !MarcaTema.pronta(v)', t)
  # Cor que ja' e' da paleta fica como esta' (senao o tema claro escurece).
  self.assertIn('if (alvo==rgb(p.bg) || alvo==rgb(p.superficie)', t)

 def test_abas_aplicam_o_tema_antes_de_mostrar(self):
  a=(BASE/'java/com/wca/independente/AnimacaoAbas.kt').read_text()
  self.assertIn('fun aplicarDesenho(doProjeto: GradientDrawable)', a)
  self.assertIn('TemaWca.pintarDesenho(context, doProjeto)', a)
  self.assertIn('aplicarFundo(b, i == ativo)', a)

 def test_marca_nao_usa_api_inexistente(self):
  # `Drawable.setTag(Object)` nao existe (a 1.1.26 quebrou no CI por isso) e
  # `GradientDrawable.strokeWidth/strokeColor` sao @hide.
  t=(BASE/'java/com/wca/independente/TemaWca.kt').read_text()
  self.assertNotIn('.strokeWidth', t); self.assertNotIn('.strokeColor', t)
  self.assertNotIn('getTag()!=', t)
  self.assertIn('getDeclaredField("mStrokeWidth")', t)

 def test_cartao_de_status_nasce_com_o_tema(self):
  c=(BASE/'java/com/wca/independente/CartaoEstadoInstalacao.kt').read_text()
  self.assertIn('TemaWca.pintarDesenho(context, GradientDrawable().apply {', c)
  # O verde-limao de Online/CONECTADO passa pelo acento do tema.
  # Um unico verde no cartao: fica no estado da CONEXAO, nao na API.
  self.assertIn('TemaWca.adaptar(context, if (conectado) 0xffb5fb2a.toInt()', c)

class CoresDasAbasSeguemOTema(unittest.TestCase):
 """Print de 08/12 22:50: a aba ativa saia verde-limao por ~1 s depois de voltar.

 O `AnimacaoAbas` recebia as cores do projeto (verde-limao/cinza-azul) e as
 aplicava cruas; o pintor da tela so' corrigia na proxima passada de layout.
 Agora a conversao acontece na origem (`corDoTema`), antes do `setTextColor`.
 """

 def test_texto_das_abas_passa_pelo_tema(self):
  a=(BASE/'java/com/wca/independente/AnimacaoAbas.kt').read_text()
  self.assertIn('private fun corDoTema(cor: Int) = TemaWca.adaptar(activity, cor, true)', a)
  self.assertIn('corTexto[i] = corDoTema(if (i == ativo) corAtiva else corInativa)', a)
  self.assertIn('val textoAba = corDoTema(if (i == ativo) corAtiva else corInativa)', a)
  self.assertIn('private fun corDoRealce() = TemaWca.adaptar(activity, 0xff9fe3f2.toInt())', a)
  # nenhuma cor CRUA chega ao botao: ou vem de corDoTema, ou de corTexto (que
  # tambem passa por corDoTema antes de ser guardado).
  self.assertNotIn('b.setTextColor(if (i == ativo) corAtiva else corInativa)', a)
  self.assertNotIn('corTexto[i] = if (i == ativo) corAtiva else corInativa', a)
  # `::propriedade` so' existe para lateinit; animacaoAbas e' nullable.
  self.assertNotIn('::animacaoAbas', (BASE/'java/com/wca/independente/MainActivity.kt').read_text())

 def test_verde_limao_vira_o_acento_do_tema(self):
  # O verde-limao do projeto (#b5fb2a) e' o que aparecia na aba ativa. Em todos
  # os temas ele tem de sair como o acento, e o cinza-azul como o texto.
  def hsv(hexa):
   rgb=[int(hexa[i:i+2],16)/255 for i in (1,3,5)]
   mx,mn=max(rgb),min(rgb); d=mx-mn
   h=0 if d==0 else (60*((rgb[0]-rgb[1])/d)%360 if mx==rgb[0] else (60*((rgb[2]-rgb[0])/d)+120 if mx==rgb[1] else 60*((rgb[0]-rgb[1])/d)+240))
   return h, (0 if mx==0 else d/mx), mx
  def adaptar(hexa, p, texto):
   h,s,v=hsv(hexa)
   if s>0.45 and (h<25 or h>340) and v>0.45: return hexa
   if v>0.55 and s>0.42 and 65<=h<=190: return p['acento']
   if texto and v<0.28: return p['textoAcento']
   if texto and v>0.70: return p['texto']
   if texto: return p['secundario']
   if v<0.055: return p['bg']
   if v<0.18: return p['superficie']
   if v<0.32: return p['interno']
   if v<0.55: return p['borda']
   return p['acento'] if s>=0.25 else p['texto']
  temas={'gala':('#0b0a0d','#141319','#1c1b22','#f5f1e6','#a9a294','#35323d','#e6c069','#241b06'),
         'rose':('#1b0f14','#2a1720','#361d29','#ffe9ef','#d9aebd','#5e3244','#ff7aa2','#2a0713'),
         'orquidea':('#170d1c','#221228','#2d1836','#f8e9ff','#c9a6d6','#4d2a5c','#d97bff','#24022f'),
         'pessego':('#fff6f0','#ffffff','#ffeadf','#40241a','#7f5644','#f7d3c0','#c04a25','#ffffff')}
  for nome,(bg,sup,interno,texto,secundario,borda,acento,textoAcento) in temas.items():
   p=dict(bg=bg,superficie=sup,interno=interno,texto=texto,secundario=secundario,borda=borda,acento=acento,textoAcento=textoAcento)
   self.assertEqual(adaptar('#b5fb2a',p,True), acento, nome)
   self.assertEqual(adaptar('#c0d5d9',p,True), texto, nome)
