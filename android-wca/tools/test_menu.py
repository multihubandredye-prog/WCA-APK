import pathlib
import re
import unittest

BASE = pathlib.Path(__file__).resolve().parents[2] / 'android-wca/app/src/main'
class MenuTest(unittest.TestCase):
    def test_menu_visual_and_actions(self):
        html=(BASE/'assets/menu-wca.html').read_text()
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        bridge=(BASE/'java/com/wca/independente/MenuWca.kt').read_text()
        botao=(BASE/'java/com/wca/independente/BotaoMenu.kt').read_text()
        actions=set(re.findall(r'data-action="([a-z]+)"',html))
        self.assertEqual(actions, {'help','support','settings','voicemail','verify','review','update','reinstall','media','toggle','restart','premium','close'})
        for act in actions - {'close'}: self.assertIn('"'+act+'" to', m)
        for token in ('@keyframes girar', '@keyframes entrar', '<svg', 'data-action="toggle"', 'Habilitar WCA', 'Desabilitar WCA', 'data-action="close"'):
            self.assertIn(token, html)
        # 21/12: o menu fecha ao escolher o item (senao um voltar fechava duas telas).
        for token in ('!actions.containsKey(id)', 'settings.blockNetworkLoads = true', 'setCanceledOnTouchOutside(true)', 'if (id != "close") actions[id]?.invoke()'):
            self.assertIn(token, bridge)
        for token in ('Choreographer.FrameCallback', '.08f', '2_500_000_000L', 'onDetachedFromWindow', 'removeFrameCallback', 'setShadowLayer'):
            self.assertIn(token, botao)
        self.assertIn('https://t.me/Andredye',m)
        self.assertIn('https://wa.me/5581997573129',m)
        self.assertNotIn('Tasker/Projeto',html)

    def test_todo_texto_do_menu_tem_traducao(self):
        """Sem traducao o botao aparece VAZIO no menu.

        O app injeta um script que troca o texto dos elementos pelo valor do
        catalogo; quando a frase nao esta no catalogo, o elemento perde o texto.
        Foi assim que "Verificar atualizacoes" sumiu na 1.0.15.
        """
        import json
        html=(BASE/'assets/menu-wca.html').read_text(encoding='utf-8')
        textos = set(re.findall(r'class="title"[^>]*>([^<]+)<', html))
        textos |= set(re.findall(r'class="subtitle"[^>]*>([^<]+)<', html))
        textos |= {s.replace('&amp;','&') for s in re.findall(r'class="section">([^<]+)<', html)}
        textos |= set(re.findall(r'<h1>([^<]+)<', html))
        textos.add('FECHAR')
        for lang in ('pt','en','it','fr','ru'):
            dic=json.loads((BASE/f'assets/idiomas/{lang}.json').read_text(encoding='utf-8'))
            # chave presente e com valor: valor vazio apagaria o texto do mesmo jeito
            faltando=sorted(t for t in textos if not dic.get(t,'').strip())
            self.assertEqual(faltando,[],f'{lang}: {len(faltando)} text(s) do menu sem traducao: {faltando[:4]}')

    def test_item_de_atualizacao_fica_depois_de_verificar_premium(self):
        """O usuario pediu o item logo abaixo de "Verificar Premium"."""
        html=(BASE/'assets/menu-wca.html').read_text(encoding='utf-8')
        self.assertLess(html.index('data-action="verify"'), html.index('data-action="update"'))
        self.assertLess(html.index('data-action="update"'), html.index('data-action="review"'))

if __name__ == '__main__': unittest.main()
